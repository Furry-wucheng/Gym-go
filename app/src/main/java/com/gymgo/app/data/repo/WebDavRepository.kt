package com.gymgo.app.data.repo

import com.gymgo.app.data.prefs.SettingsDataStore
import com.gymgo.app.data.prefs.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class WebDavRepository(
    private val exportBackupRepository: ExportBackupRepository,
    private val settingsDataStore: SettingsDataStore
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()

    companion object {
        const val LATEST_BACKUP_FILENAME = "gymgo_backup_latest.json"

        fun resolveDirUrl(rawUrl: String, directory: String): String {
            val trimmed = rawUrl.trim()
            require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                "WebDAV 地址需以 http:// 或 https:// 开头"
            }
            val base = trimmed.trimEnd('/') + "/"
            val cleanDir = directory.trim().trim('/').split('/')
                .filter { it.isNotBlank() && it != "." && it != ".." }
                .joinToString("/")
            if (cleanDir.isEmpty()) return base
            if (base.endsWith("/$cleanDir/", ignoreCase = true)) return base
            return "$base$cleanDir/"
        }

        fun previewBackupPath(rawUrl: String, directory: String): String? {
            return runCatching { "${resolveDirUrl(rawUrl, directory)}$LATEST_BACKUP_FILENAME" }.getOrNull()
        }
    }

    private fun ensureDirectories(baseUrl: String, directory: String, auth: String) {
        val base = baseUrl.trim().trimEnd('/') + "/"
        val cleanSegments = directory.trim().trim('/').split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
        val cleanDir = cleanSegments.joinToString("/")
        if (cleanDir.isEmpty() || base.endsWith("/$cleanDir/", ignoreCase = true)) {
            mkcolIgnoreExisting(base, auth)
            return
        }
        var current = base
        for (segment in cleanSegments) {
            current += "$segment/"
            mkcolIgnoreExisting(current, auth)
        }
    }

    private fun mkcolIgnoreExisting(url: String, auth: String) {
        val mkcolReq = Request.Builder()
            .url(url)
            .header("Authorization", auth)
            .method("MKCOL", ByteArray(0).toRequestBody(null))
            .build()
        runCatching { client.newCall(mkcolReq).execute().close() }
    }

    private fun authHeader(config: WebDavConfig): String =
        Credentials.basic(config.username.trim(), config.password)

    suspend fun testConnection(config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isConfigured) { "请先填写完整的 WebDAV 地址、用户名和密码" }
            val dirUrl = resolveDirUrl(config.url, config.directory)
            val propfindBody = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/></d:prop></d:propfind>"""
                .toRequestBody(xmlMediaType)
            val req = Request.Builder()
                .url(dirUrl)
                .header("Authorization", authHeader(config))
                .header("Depth", "0")
                .method("PROPFIND", propfindBody)
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200, 204, 207 -> "连接成功（目录已就绪）"
                    404 -> "认证通过，但目录不存在（上传时将自动尝试创建）"
                    401, 403 -> error("认证失败（HTTP ${resp.code}），请检查用户名或应用专用密码")
                    else -> error("服务器返回异常状态：HTTP ${resp.code}")
                }
            }
        }
    }

    suspend fun uploadBackup(config: WebDavConfig): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isConfigured) { "请先填写完整的 WebDAV 配置" }
            val dirUrl = resolveDirUrl(config.url, config.directory)
            val auth = authHeader(config)

            // Ensure target directory (and nested segments) exists
            ensureDirectories(config.url, config.directory, auth)

            val payload = exportBackupRepository.exportFullBackupJson()
            val fileUrl = "$dirUrl$LATEST_BACKUP_FILENAME"
            val putReq = Request.Builder()
                .url(fileUrl)
                .header("Authorization", auth)
                .put(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(putReq).execute().use { resp ->
                if (!resp.isSuccessful && resp.code !in listOf(200, 201, 204)) {
                    error("上传失败（HTTP ${resp.code}）")
                }
            }
            val now = System.currentTimeMillis()
            settingsDataStore.setLastWebDavSyncMillis(now)
            now
        }
    }

    suspend fun downloadAndRestoreLatest(config: WebDavConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isConfigured) { "请先填写完整的 WebDAV 配置" }
            val fileUrl = "${resolveDirUrl(config.url, config.directory)}$LATEST_BACKUP_FILENAME"
            val req = Request.Builder()
                .url(fileUrl)
                .header("Authorization", authHeader(config))
                .get()
                .build()
            val bodyStr = client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200 -> resp.body?.string() ?: error("云端备份文件为空")
                    404 -> error("云端未找到备份文件 ($LATEST_BACKUP_FILENAME)")
                    401, 403 -> error("认证失败（HTTP ${resp.code}）")
                    else -> error("下载失败（HTTP ${resp.code}）")
                }
            }
            exportBackupRepository.importFullBackupJson(bodyStr).getOrThrow()
            settingsDataStore.setLastWebDavSyncMillis(System.currentTimeMillis())
        }
    }
}
