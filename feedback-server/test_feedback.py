"""Feedback integration tests using isolated SQLite, storage and loopback ports."""
import json
import sqlite3
import tempfile
import threading
import unittest
from concurrent.futures import ThreadPoolExecutor
from http.client import HTTPConnection
from http.server import ThreadingHTTPServer
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch

import admin
import admin_server
import feedback_attachments
import server


DEVICE = "49349bad-e385-4755-be17-52d19e13d678"
OTHER = "another-device"
EMAIL = "shared@example.org"
FILE = {"name": "log.txt", "mime": "text/plain", "data": "YWJj"}
API = "/api/feedback"


class FeedbackTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.files = Path(tmp.name, "attachments")
        for module in (server, admin_server):
            self.override(module, DB_PATH=str(Path(tmp.name, "db")), ATTACH_DIR=str(self.files))
            self.override(module.Handler, log_message=lambda *args: None)
        self.override(admin_server, read_token=lambda: "test-only")
        self.override(server, _rate={}, MIN_FREE_BYTES=0)
        server.init_db()
        self.public = self.listen(server.Handler)

    def override(self, obj, **kwargs):
        changes = patch.multiple(obj, **kwargs)
        changes.start()
        self.addCleanup(changes.stop)

    def listen(self, handler):
        http = ThreadingHTTPServer(("127.0.0.1", 0), handler)
        thread = threading.Thread(target=http.serve_forever, args=(0.01,))
        thread.start()
        self.addCleanup(http.server_close)
        self.addCleanup(thread.join)
        self.addCleanup(http.shutdown)
        return http.server_address

    def request(self, path, data=None, headers=None, address=None):
        conn = HTTPConnection(*(address or self.public), timeout=10)
        try:
            body = None if data is None else json.dumps(data)
            conn.request("GET" if data is None else "POST", path, body=body, headers=headers or {})
            res = conn.getresponse()
            raw = res.read()
            return res.status, json.loads(raw) if res.headers.get_content_type() == "application/json" else raw, res.headers
        finally:
            conn.close()

    def submit(self, device=DEVICE, ip="192.0.2.1", files=None):
        return self.request(API, {"device_id": device, "content": "hello world", "email": EMAIL,
                                  "attachments": files}, {"X-Real-IP": ip})

    def assert_empty(self):
        self.assertEqual(list(self.files.iterdir()), [])
        self.assertEqual(server._rate, {})
        with server.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM feedback").fetchone()[0], 0)
            self.assertEqual(db.execute("SELECT COUNT(*) FROM attachment_usage").fetchone()[0], 0)

    def test_device_isolation(self):
        status, row, _ = self.submit()
        self.assertEqual(status, 201)
        self.assertEqual(self.submit(OTHER)[0], 201)
        status, data, _ = self.request(f"{API}/mine?device_id={DEVICE}&email={EMAIL}")
        self.assertEqual(status, 200)
        self.assertEqual([r["id"] for r in data["records"]], [row["id"]])
        self.assertEqual(self.request(f"{API}/mine?email={EMAIL}")[0], 400)
        self.assertEqual(self.request(API + "/delete", {"device_id": OTHER, "id": row["id"]})[0], 404)
        for invalid in ("short", "a" * 65, "abc...def", 123456789):
            self.assertEqual(self.submit(invalid)[0], 400)

    def test_delete_only_removes_pending_feedback_once(self):
        _, row, _ = self.submit(files=[FILE])
        data = {"device_id": DEVICE, "id": row["id"]}
        with server.connect() as db:
            db.execute("UPDATE feedback SET status = 'reviewing'")
        self.assertEqual(self.request(API + "/delete", data)[0], 409)
        self.assertTrue((self.files / row["id"]).is_dir())
        with server.connect() as db:
            db.execute("UPDATE feedback SET status = 'pending'")
        with ThreadPoolExecutor(2) as pool:
            results = list(pool.map(lambda _: self.request(API + "/delete", data)[0], range(2)))
        self.assertEqual(sorted(results), [200, 404])
        self.assertFalse((self.files / row["id"]).exists())

    def test_cli_delete_cleans_up_attachments(self):
        self.override(admin, DB_PATH=server.DB_PATH, ATTACH_DIR=str(self.files))
        _, row, _ = self.submit(files=[FILE])
        self.assertTrue((self.files / row["id"]).is_dir())
        admin.cmd_delete(SimpleNamespace(id=row["id"]))
        self.assertFalse((self.files / row["id"]).exists())

    def test_cli_cleanup_failure_keeps_delete_successful(self):
        self.override(admin, DB_PATH=server.DB_PATH, ATTACH_DIR=str(self.files))
        _, row, _ = self.submit(files=[FILE])
        with patch.object(feedback_attachments.shutil, "rmtree", side_effect=PermissionError("read-only")):
            with self.assertLogs("feedback_attachments", level="ERROR") as logs:
                admin.cmd_delete(SimpleNamespace(id=row["id"]))
        self.assertIn(row["id"], logs.output[0])
        with server.connect() as db:
            self.assertIsNone(db.execute("SELECT id FROM feedback WHERE id = ?", (row["id"],)).fetchone())

    def test_cleanup_rejects_invalid_ids_and_linked_directories(self):
        other = self.files.parent / "other"
        other.mkdir()
        (self.files / "PX-12345678").symlink_to(other, target_is_directory=True)
        for row_id in ("..", "../other", "PX-12345678"):
            with self.assertLogs("feedback_attachments", level="ERROR"):
                feedback_attachments.cleanup_attachments(str(self.files), row_id)
            self.assertTrue(other.is_dir())
        self.assertTrue((self.files / "PX-12345678").is_symlink())

    def test_concurrent_admin_updates_keep_every_timeline_entry(self):
        self.override(admin, DB_PATH=server.DB_PATH)
        _, row, _ = self.submit()
        notes = [f"note-{i}" for i in range(6)]
        with ThreadPoolExecutor(3) as pool:
            list(pool.map(admin.cmd_set, [
                SimpleNamespace(id=row["id"], status="reviewing", note=note, version=None) for note in notes
            ]))
        with server.connect() as db:
            timeline = db.execute("SELECT timeline FROM feedback WHERE id = ?", (row["id"],)).fetchone()[0]
        self.assertCountEqual([entry["note"] for entry in json.loads(timeline)], notes)

    def test_roadmap_page_order_breaks_timestamp_ties(self):
        with server.connect() as db:
            db.executemany(
                "INSERT INTO roadmap (id, title, created_at, updated_at) VALUES (?, 'test', 'same', 'same')",
                [("RM-1",), ("RM-3",), ("RM-2",)],
            )
        pages = [self.request(f"{API}/roadmap?limit=2&offset={offset}")[1] for offset in (0, 2)]
        self.assertEqual([item["id"] for page in pages for item in page["records"]], ["RM-3", "RM-2", "RM-1"])

    def test_rate_checks_both_buckets_atomically(self):
        self.override(server, RATE_SHORT_LIMIT=1, IP_RATE_SHORT_LIMIT=1)
        self.assertEqual(self.submit()[0], 201)
        self.assertEqual(self.submit(OTHER)[0], 429)
        self.assertEqual(self.submit(ip="192.0.2.2")[0], 429)
        self.assertEqual(self.submit(OTHER, ip="192.0.2.2")[0], 201)

    def test_daily_rate_after_short_window_and_expiry(self):
        self.override(server, RATE_DAY_LIMIT=1, IP_RATE_DAY_LIMIT=1, _last_rate_prune=0)
        with patch.object(server, "time") as clock:
            clock.monotonic.return_value = 100
            self.assertEqual(self.submit()[0], 201)
            clock.monotonic.return_value += server.RATE_SHORT_WINDOW
            self.assertEqual(self.submit(OTHER)[0], 429)
            self.assertEqual(self.submit(ip="192.0.2.2")[0], 429)
            clock.monotonic.return_value += server.RATE_DAY_WINDOW
            self.assertEqual(self.submit(OTHER)[0], 201)
            self.assertNotIn(DEVICE, server._rate)

    def test_only_local_proxy_can_supply_real_ip(self):
        peer = SimpleNamespace(client_address=("192.0.2.9", 1), headers={"X-Real-IP": "192.0.2.8"})
        self.assertEqual(server.Handler.client_ip(peer), "192.0.2.9")
        peer.client_address = ("127.0.0.1", 1)
        peer.headers = {"X-Real-IP": "invalid", "X-Forwarded-For": "192.0.2.8"}
        self.assertEqual(server.Handler.client_ip(peer), "127.0.0.1")

    def test_invalid_mime(self):
        for mime in ("text/plain\r\nX-Test: 1", "bad", "a/" + "b" * 99):
            self.assertEqual(self.submit(files=[dict(FILE, mime=mime)])[0], 400)
        self.assert_empty()

    def test_concurrent_daily_quota_survives_delete_and_restart(self):
        self.override(server, MAX_DAILY_ATTACHMENT_BYTES=3)
        with ThreadPoolExecutor(max_workers=2) as pool:
            results = list(pool.map(lambda device: self.submit(device, files=[FILE]), [DEVICE, OTHER]))
        self.assertEqual(sorted(r[0] for r in results), [201, 429])
        self.assertEqual(len(list(self.files.iterdir())), 1)
        self.assertEqual(len(server._rate["ip:192.0.2.1"]), 1)
        for device, (status, data, _) in zip([DEVICE, OTHER], results):
            if status == 201:
                self.assertEqual(self.request(API + "/delete", {"device_id": device, "id": data["id"]})[0], 200)
        server._rate.clear()
        server.init_db()
        self.assertEqual(self.submit(files=[FILE])[0], 429)
        self.assertEqual(self.submit()[0], 201)
        self.assertEqual(list(self.files.iterdir()), [])

    def test_disk_reserve(self):
        self.override(server, MIN_FREE_BYTES=10)
        with patch.object(server.shutil, "disk_usage", return_value=SimpleNamespace(free=12)):
            self.assertEqual(self.submit(files=[FILE])[0], 507)
        self.assert_empty()

    def test_storage_failures_release_rate_quota_and_files(self):
        self.override(server, RATE_SHORT_LIMIT=1, IP_RATE_SHORT_LIMIT=1, MAX_DAILY_ATTACHMENT_BYTES=3)
        with patch("server.open", side_effect=OSError("write failed")):
            self.assertEqual(self.submit(files=[FILE])[0], 500)
        self.assert_empty()
        with patch.object(server.os, "rename", side_effect=OSError("rename failed")):
            self.assertEqual(self.submit(files=[FILE])[0], 500)
        self.assert_empty()
        # Reject the commit after the folder has already been renamed.
        original = server.ClosingConnection.__exit__

        def reject_commit(conn, *args):
            self.assertTrue(any(self.files.glob("PX-*")))
            error = sqlite3.OperationalError("commit failed")
            original(conn, type(error), error, None)
            raise error

        with patch.object(server.ClosingConnection, "__exit__", reject_commit):
            self.assertEqual(self.submit(files=[FILE])[0], 500)
        self.assert_empty()
        self.assertEqual(self.submit(files=[FILE])[0], 201)

    def test_download_new_and_legacy(self):
        admin = self.listen(admin_server.Handler)
        status, data, _ = self.submit(files=[FILE])
        self.assertEqual(status, 201)
        url = f"{API}/attachment?id={data['id']}&index=0"
        for legacy in (False, True):
            if legacy:
                with server.connect() as db:
                    items = json.loads(db.execute("SELECT attachments FROM feedback").fetchone()[0])
                    items[0]["mime"] = "text/html\r\nX-Test: 1"
                    db.execute("UPDATE feedback SET attachments = ?", (json.dumps(items),))
            status, body, headers = self.request(url, headers={"X-Admin-Token": "test-only"}, address=admin)
            self.assertEqual((status, body), (200, b"abc"))
            self.assertEqual(headers["Content-Type"], "application/octet-stream")
            self.assertEqual(headers["X-Content-Type-Options"], "nosniff")
            self.assertTrue(headers["Content-Disposition"].startswith("attachment;"))
            self.assertNotIn("X-Test", headers)


if __name__ == "__main__":
    unittest.main()
