package com.vizzy.usagereminder.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.security.MessageDigest

/** Package identity and signer digests read from the installed app or from an APK file. */
internal object ApkIdentity {
    data class Info(
        val packageName: String,
        val versionCode: Long,
        val signerDigests: Set<String>,
    )

    fun readInstalled(context: Context, packageName: String): Info? {
        val info = try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, signatureFlags())
        } catch (_: Exception) {
            null
        } ?: return null
        return info.toIdentity()
    }

    fun readArchive(context: Context, apkFile: File): Info? {
        val info = try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, signatureFlags())
        } catch (_: Exception) {
            null
        } ?: return null
        return info.toIdentity()
    }

    private fun signatureFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    @Suppress("DEPRECATION")
    private fun PackageInfo.toIdentity(): Info {
        val version = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            longVersionCode
        } else {
            versionCode.toLong()
        }
        val signers: List<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            signingInfo?.apkContentsSigners?.toList().orEmpty()
        } else {
            signatures?.toList().orEmpty()
        }
        val digests = signers.mapTo(LinkedHashSet()) { it.sha256() }
        return Info(packageName = packageName, versionCode = version, signerDigests = digests)
    }

    private fun Signature.sha256(): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

/** Checks that a downloaded APK is the published update for this exact app and signer. */
internal object ApkVerifier {
    fun verify(context: Context, file: File, expected: UpdateInfo) {
        fun fail(message: String, retryDownload: Boolean = false): Nothing {
            file.delete()
            throw UpdateException(message, retryDownload = retryDownload)
        }

        if (!file.isFile || file.length() == 0L) {
            fail("The downloaded update file is missing. Please try again.", retryDownload = true)
        }
        val archive = ApkIdentity.readArchive(context, file)
            ?: fail("The downloaded file isn't a valid APK. Please try again.", retryDownload = true)
        val installed = ApkIdentity.readInstalled(context, context.packageName)
        when {
            archive.packageName != context.packageName ->
                fail("The downloaded APK is for a different app.", retryDownload = true)

            archive.signerDigests.isEmpty() || installed == null || installed.signerDigests.isEmpty() ->
                fail("Couldn't verify the update's signature. Please try again.", retryDownload = true)

            archive.signerDigests != installed.signerDigests ->
                fail(
                    "This update is signed with a different key than the installed app. " +
                        "Install the release APK manually once from GitHub; in-place updates will work after that.",
                )

            archive.versionCode != expected.versionCode ->
                fail("The downloaded APK doesn't match the published build. Please try again.", retryDownload = true)

            archive.versionCode <= installed.versionCode ->
                fail("The downloaded build isn't newer than the installed app. Check for updates again.")
        }
    }
}

sealed interface InstallResult {
    data object Started : InstallResult
    data object NeedsPermission : InstallResult
    data object Failed : InstallResult
}

/** Opens Android's package installer for a downloaded update APK via FileProvider. */
object ApkInstaller {
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun install(context: Context, apkFile: File): InstallResult {
        if (!apkFile.isFile) return InstallResult.Failed
        if (!canInstallPackages(context)) return InstallResult.NeedsPermission
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apkFile)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            InstallResult.Started
        } catch (_: Exception) {
            InstallResult.Failed
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        val packageUri = "package:${context.packageName}".toUri()
        try {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Exception) {
            }
        }
    }
}
