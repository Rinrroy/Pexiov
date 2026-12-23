#!/usr/bin/env python3
"""检查 DetailPageBackdrop 的采样子树（content 块）里有没有放 NexioUI 玻璃控件。

content 会被 layerBackdrop 录进采样层，玻璃控件若也在这一层里就会采到自己，
RenderThread 的 prepareTreeImpl 会无限递归到栈溢出（SIGSEGV, SEGV_ACCERR）。
小说页的复制按钮踩过这个坑，所以留一条护栏。

豁免：玻璃控件的 `liquidGlassBackdrop` 指向**独立 band**（例如只录纯色的 menuBand）
而不是 content 那个 backdrop 时，它采不到自己，不会递归，放行。

只报告，不修复。有命中时退出码 1。
"""

from __future__ import annotations

import pathlib
import re
import sys

ROOT = pathlib.Path("app/src/main/java/com/nexio/pixiv/ui/screens")
CONTENT_BLOCK = re.compile(
    r"content = \{ scrollBehavior.*?\n        \},\n(?:\s*//[^\n]*\n)*\s*(?:headerOverlay|headerBlur|overlay) = \{",
    re.S,
)
GLASS = re.compile(
    r"(?<![A-Za-z])(IconButton|MorphDropdownMenu|OptionDropdownMenu|SegmentedControl|GlassBackdrop)\("
    r"|IconButtonDefaults"
)
# 独立 band：liquidGlassBackdrop / backdrop 不是 content 自己的 backdrop（如 menuBand、tabsBackdrop）
OWN_BAND = re.compile(
    r"liquidGlassBackdrop\s*=\s*(?!backdrop\b)([A-Za-z0-9_.]+)"
    r"|(?<![A-Za-z])backdrop\s*=\s*(?!backdrop\b)([A-Za-z0-9_.]+)"
)


def main() -> int:
    hits: list[str] = []
    for path in sorted(ROOT.glob("*.kt")):
        text = path.read_text(encoding="utf-8")
        if "DetailPageBackdrop(" not in text:
            continue
        match = CONTENT_BLOCK.search(text)
        if not match:
            continue
        block = match.group(0)
        for found in GLASS.finditer(block):
            # 看这次调用后面 1200 字符内有没有用独立 band
            window = block[found.start(): found.start() + 4000]
            if OWN_BAND.search(window):
                continue
            line = text[: match.start() + found.start()].count("\n") + 1
            hits.append(f"{path}:{line}: {found.group(0)}")
    for hit in hits:
        print(hit)
    return 1 if hits else 0


if __name__ == "__main__":
    sys.exit(main())
