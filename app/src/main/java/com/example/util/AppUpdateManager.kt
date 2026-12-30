package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.model.ApkDownloadState
import com.example.model.RemoteUpdateConfig
import com.example.model.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Handles GitHub Latest Release checks, SHA-256 verification, APK download progress,
 * package/signature compatibility checks, and secure Android PackageInstaller confirmation.
 */
object AppUpdateManager {

    private const val APK_FILE_NAME = "LiveStudioPro.apk"
    private const val SHA256_ASSET_SUFFIX = ".sha256"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun checkForUpdates(
        currentVersionCode: Int,
        currentVersionName: String,
        remoteUpdateOverride: RemoteUpdateConfig? = null,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val githubResult = runCatching { fetchLatestGithubRelease() }.getOrNull()

        val candidate = when {
            remoteUpdateOverride != null && githubResult != null -> {
                if (remoteUpdateOverride.latestVersionCode >= githubResult.versionCode) {
                    CandidateRelease(
                        versionCode = remoteUpdateOverride.latestVersionCode,
                        versionName = remoteUpdateOverride.latestVersionName,
                        changelog = remoteUpdateOverride.changelog.ifBlank { githubResult.body },
                        apkUrl = remoteUpdateOverride.apkUrl.ifBlank { githubResult.apkUrl },
                        sha256 = remoteUpdateOverride.sha256.ifBlank { githubResult.sha256 },
                        forceUpdate = remoteUpdateOverride.forceUpdate || currentVersionCode < remoteUpdateOverride.minSupportedVersionCode,
                        releaseUrl = githubResult.htmlUrl,
                        source = "remote+github",
                    )
                } else {
                    CandidateRelease(
                        versionCode = githubResult.versionCode,
                        versionName = githubResult.versionName,
                        changelog = githubResult.body,
                        apkUrl = githubResult.apkUrl,
                        sha256 = githubResult.sha256,
                        forceUpdate = currentVersionCode < remoteUpdateOverride.minSupportedVersionCode,
                        releaseUrl = githubResult.htmlUrl,
                        source = "github",
                    )
                }
            }
            githubResult != null -> CandidateRelease(
                versionCode = githubResult.versionCode,
                versionName = githubResult.versionName,
                changelog = githubResult.body,
                apkUrl = githubResult.apkUrl,
                sha256 = githubResult.sha256,
                forceUpdate = false,
                releaseUrl = githubResult.htmlUrl,
                source = "github",
            )
            remoteUpdateOverride != null -> CandidateRelease(
                versionCode = remoteUpdateOverride.latestVersionCode,
                versionName = remoteUpdateOverride.latestVersionName,
                changelog = remoteUpdateOverride.changelog,
                apkUrl = remoteUpdateOverride.apkUrl,
                sha256 = remoteUpdateOverride.sha256,
                forceUpdate = remoteUpdateOverride.forceUpdate || currentVersionCode < remoteUpdateOverride.minSupportedVersionCode,
                releaseUrl = "",
                source = "remote",
            )
            else -> return@withContext UpdateCheckResult.Error("Could not reach GitHub Releases. Check your internet connection.")
        }

        val isNewer = candidate.versionCode > currentVersionCode ||
            compareVersionNames(candidate.versionName, currentVersionName) > 0

        if (!isNewer) {
            UpdateCheckResult.UpToDate(currentVersionName, currentVersionCode)
        } else {
            UpdateCheckResult.UpdateAvailable(
                currentVersionCode = currentVersionCode,
                currentVersionName = currentVersionName,
                latestVersionCode = candidate.versionCode,
                latestVersionName = candidate.versionName,
                changelog = candidate.changelog.ifBlank { "Performance, stability, and security improvements." },
                apkUrl = candidate.apkUrl.ifBlank { RemoteUpdateConfig.DEFAULT_PERMANENT_APK_URL },
                expectedSha256 = candidate.sha256,
                isMandatory = candidate.forceUpdate,
                releaseUrl = candidate.releaseUrl,
                source = candidate.source,
            )
        }
    }

    internal data class ParsedGithubRelease(
        val versionCode: Int,
        val versionName: String,
        val body: String,
        val apkUrl: String,
        val sha256: String,
        val htmlUrl: String,
    )

    private data class CandidateRelease(
        val versionCode: Int,
        val versionName: String,
        val changelog: String,
        val apkUrl: String,
        val sha256: String,
        val forceUpdate: Boolean,
        val releaseUrl: String,
        val source: String,
    )

    internal fun parseGithubReleaseJson(jsonText: String): ParsedGithubRelease? = runCatching {
        val obj = JSONObject(jsonText)
        val tagName = obj.optString("tag_name").removePrefix("v").removePrefix("V")
        val releaseName = obj.optString("name").removePrefix("v").removePrefix("V")
        val body = obj.optString("body")
        val htmlUrl = obj.optString("html_url")

        var apkUrl = ""
        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.equals(APK_FILE_NAME, ignoreCase = true) || name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = url
                }
            }
        }
        if (apkUrl.isBlank()) apkUrl = RemoteUpdateConfig.DEFAULT_PERMANENT_APK_URL

        val versionCode = extractVersionCode(body) ?: deriveVersionCodeFromName(tagName.ifBlank { releaseName })
        val versionName = extractVersionName(body)?.ifBlank { null }
            ?: tagName.takeIf { it.isNotBlank() && !it.equals("latest", ignoreCase = true) }
            ?: releaseName.takeIf { it.isNotBlank() && !it.equals("latest", ignoreCase = true) }
            ?: "3.0.0"
        val sha256 = extractSha256(body).orEmpty()

        ParsedGithubRelease(
            versionCode = versionCode,
            versionName = versionName,
            body = body,
            apkUrl = apkUrl,
            sha256 = sha256,
            htmlUrl = htmlUrl,
        )
    }.getOrNull()

    private fun fetchLatestGithubRelease(): ParsedGithubRelease? {
        val req = Request.Builder()
            .url(RemoteUpdateConfig.GITHUB_RELEASES_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "LiveStudioPro-Android-Updater")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bodyStr = resp.body?.string().orEmpty()
            val parsed = parseGithubReleaseJson(bodyStr) ?: return null
            // If release body lacks SHA-256, try fetching LiveStudioPro.apk.sha256 asset best-effort
            if (parsed.sha256.isBlank()) {
                val shaUrl = parseShaAssetUrl(bodyStr)
                if (!shaUrl.isNullOrBlank()) {
                    val fetchedHash = runCatching {
                        httpClient.newCall(Request.Builder().url(shaUrl).build()).execute().use { sr ->
                            if (sr.isSuccessful) extractSha256(sr.body?.string().orEmpty()).orEmpty() else ""
                        }
                    }.getOrDefault("")
                    if (fetchedHash.isNotBlank()) return parsed.copy(sha256 = fetchedHash)
                }
            }
            return parsed
        }
    }

    private fun parseShaAssetUrl(jsonText: String): String? = runCatching {
        val assets = JSONObject(jsonText).optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            if (name.endsWith(SHA256_ASSET_SUFFIX, ignoreCase = true)) {
                return a.optString("browser_download_url").takeIf { it.startsWith("https://") }
            }
        }
        null
    }.getOrNull()

    fun downloadAndVerifyApk(
        context: Context,
        apkUrl: String,
        expectedSha256: String,
    ): Flow<ApkDownloadState> = flow {
        if (!apkUrl.startsWith("https://")) {
            emit(ApkDownloadState.Failed("Update blocked: APK URL must use HTTPS."))
            return@flow
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetFile = File(updatesDir, APK_FILE_NAME)
        val tempFile = File(updatesDir, "$APK_FILE_NAME.part")
        if (tempFile.exists()) tempFile.delete()

        emit(ApkDownloadState.Downloading(0, 0L, -1L))

        try {
            val req = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "LiveStudioPro-Android-Updater")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    emit(ApkDownloadState.Failed("Download failed (HTTP ${resp.code})."))
                    return@flow
                }
                val body = resp.body ?: run {
                    emit(ApkDownloadState.Failed("Empty APK response."))
                    return@flow
                }
                val totalBytes = body.contentLength()
                var bytesRead = 0L
                var lastPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            bytesRead += read
                            if (totalBytes > 0L) {
                                val pct = ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    emit(ApkDownloadState.Downloading(pct, bytesRead, totalBytes))
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }

            emit(ApkDownloadState.Verifying)

            val actualHash = computeSha256(tempFile)
            val normalizedExpected = expectedSha256.trim().lowercase()
            if (normalizedExpected.isNotEmpty() && !actualHash.equals(normalizedExpected, ignoreCase = true)) {
                tempFile.delete()
                emit(ApkDownloadState.Failed("SHA-256 checksum mismatch. Downloaded APK was rejected for safety."))
                return@flow
            }

            // Verify package name matches installed app
            val pkgCheck = verifyApkMatchesInstalled(context, tempFile)
            if (pkgCheck != null) {
                tempFile.delete()
                emit(ApkDownloadState.Failed(pkgCheck))
                return@flow
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            emit(
                ApkDownloadState.ReadyToInstall(
                    filePath = targetFile.absolutePath,
                    sha256 = actualHash,
                    verifiedHash = normalizedExpected.isNotEmpty(),
                ),
            )
        } catch (t: Throwable) {
            tempFile.delete()
            emit(ApkDownloadState.Failed(t.localizedMessage ?: "APK download failed."))
        }
    }.flowOn(Dispatchers.IO)

    fun launchPackageInstaller(context: Context, apkFilePath: String): Result<Unit> = runCatching {
        val apkFile = File(apkFilePath)
        require(apkFile.exists() && apkFile.length() > 0L) { "Downloaded APK file missing." }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            error("Allow 'Install unknown apps' for Live Studio Pro, then tap Install Update again.")
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }

    internal fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun extractVersionCode(text: String): Int? {
        val regex = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
        return regex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    internal fun extractVersionName(text: String): String? {
        val regex = Regex("""versionName\s*[:=]\s*v?([0-9]+(?:\.[0-9]+){1,3})""", RegexOption.IGNORE_CASE)
        return regex.find(text)?.groupValues?.getOrNull(1)
    }

    internal fun extractSha256(text: String): String? {
        val regex = Regex("""\b([a-fA-F0-9]{64})\b""")
        return regex.find(text)?.groupValues?.getOrNull(1)?.lowercase()
    }

    internal fun compareVersionNames(a: String, b: String): Int {
        val pa = a.removePrefix("v").removePrefix("V").split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.removePrefix("v").removePrefix("V").split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    internal fun deriveVersionCodeFromName(name: String): Int {
        val parts = name.removePrefix("v").removePrefix("V").split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        if (parts.isEmpty() || parts.all { it == 0 }) return 1
        val major = parts.getOrElse(0) { 0 }
        val minor = parts.getOrElse(1) { 0 }
        val patch = parts.getOrElse(2) { 0 }
        return (major * 100) + (minor * 10) + patch
    }

    @Suppress("DEPRECATION")
    private fun verifyApkMatchesInstalled(context: Context, apkFile: File): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return "Downloaded file is not a valid Android APK."

        if (archiveInfo.packageName != context.packageName) {
            return "APK package mismatch (${archiveInfo.packageName} != ${context.packageName}). Update blocked."
        }

        val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(context.packageName, flags)
        }
        val apkSig = firstSignerHex(archiveInfo)
        val installedSig = firstSignerHex(installedInfo)
        if (apkSig.isNotEmpty() && installedSig.isNotEmpty() && !apkSig.equals(installedSig, ignoreCase = true)) {
            return "Signing certificate mismatch. Install the official release signed with the same key to preserve user data."
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun firstSignerHex(info: PackageInfo): String {
        val bytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val s = info.signingInfo ?: return ""
            val list = if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
            list?.firstOrNull()?.toByteArray() ?: return ""
        } else {
            info.signatures?.firstOrNull()?.toByteArray() ?: return ""
        }
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
