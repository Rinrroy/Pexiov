package com.nexio.pixiv.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.nexio.pixiv.BuildConfig
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.Request

class UpdateFileProvider : FileProvider()

internal class InvalidUpdate : IOException()

internal object UpdateInstaller {
    private val lock = Mutex()
    private val client by lazy {
        AppHttp.base.newBuilder()
            .followRedirects(false)
            .callTimeout(3, TimeUnit.MINUTES)
            .build()
    }

    internal fun allowed(url: HttpUrl): Boolean = url.isHttps && url.port == 443 &&
        url.username.isEmpty() && url.password.isEmpty() && url.fragment == null &&
        url.host in
        setOf(
            "github.com",
            "release-assets.githubusercontent.com",
            "objects.githubusercontent.com",
            "github-releases.githubusercontent.com",
        )

    internal fun copyVerified(input: InputStream, output: OutputStream, asset: UpdateAsset, progress: (Long) -> Unit) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var received = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            received += count
            if (received > asset.size) throw InvalidUpdate()
            output.write(buffer, 0, count)
            digest.update(buffer, 0, count)
            progress(received)
        }
        if (received != asset.size) throw InvalidUpdate()
        if (asset.sha256 != null) {
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (actual != asset.sha256) throw InvalidUpdate()
        }
    }

    private suspend fun transfer(asset: UpdateAsset, temp: File, progress: (Int) -> Unit) {
        var request = Request.Builder().url(asset.url)
            .header("User-Agent", "Pexiov").header("Accept-Encoding", "identity").build()
        repeat(5) {
            currentCoroutineContext().ensureActive()
            if (!allowed(request.url)) throw InvalidUpdate()
            val call = client.newCall(request)
            val next = coroutineScope {
                val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        call.cancel()
                    }
                }
                try {
                    call.execute().use { response ->
                        if (response.isRedirect) {
                            val url = response.header("Location")?.let { request.url.resolve(it) } ?: throw InvalidUpdate()
                            return@use request.newBuilder().url(url).build()
                        }
                        if (response.code != 200) throw IOException("HTTP ${response.code}")
                        val body = response.body ?: throw InvalidUpdate()
                        if (body.contentLength() !in listOf(-1L, asset.size)) throw InvalidUpdate()
                        val context = currentCoroutineContext()
                        var last = -1
                        temp.outputStream().use { output ->
                            copyVerified(body.byteStream(), output, asset) { bytes ->
                                context.ensureActive()
                                val percent = (bytes * 100 / asset.size).toInt()
                                if (last != percent) {
                                    last = percent
                                    progress(percent)
                                }
                            }
                        }
                        null
                    }
                } finally {
                    watcher.cancel()
                }
            }
            request = next ?: return
        }
        throw InvalidUpdate()
    }

    private fun verifyPackage(context: Context, file: File, info: UpdateInfo) {
        val pm = context.packageManager
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val installed = pm.getPackageInfo(context.packageName, flags)
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: throw InvalidUpdate()
        val expected = installed.signingInfo?.apkContentsSigners?.toSet().orEmpty()
        val actual = archive.signingInfo?.apkContentsSigners?.toSet().orEmpty()
        if (archive.packageName != context.packageName || archive.versionName != info.version ||
            archive.longVersionCode <= installed.longVersionCode || expected.isEmpty() || actual != expected ||
            !UpdateChecker.isNewer(info.tag, BuildConfig.VERSION_NAME)
        ) throw InvalidUpdate()
    }

    /** 下载时不对外提供 URI。文件、版本及签名全部核验通过后才移入只读共享目录。 */
    suspend fun download(context: Context, info: UpdateInfo, progress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val asset = requireNotNull(info.asset)
        lock.withLock {
            val folder = File(context.cacheDir, "verified-updates")
            check(folder.isDirectory || folder.mkdirs())
            val target = File(folder, "Pexiov-${info.version}.apk")
            val temp = File(context.cacheDir, "pexiov-download.part.apk")
            try {
                transfer(asset, temp, progress)
                ensureActive()
                verifyPackage(context, temp, info)
                ensureActive()
                check(temp.renameTo(target))
                folder.listFiles()?.filter { it != target && it.name.endsWith(".apk") }?.forEach { it.delete() }
                target
            } finally {
                temp.delete()
            }
        }
    }

    fun intent(context: Context, file: File): Intent {
        check(file.isFile)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        // 国产魔改安卓（MIUI/ColorOS/EMUI 等）上，直接 startActivity 安装器可能被系统回收/立即退出。
        // 加 NEW_TASK 启动到独立任务栈并授予读权限，确保安装界面弹出且不被回收。
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
