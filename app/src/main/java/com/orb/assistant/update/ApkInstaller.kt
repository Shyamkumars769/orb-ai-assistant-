package com.orb.assistant.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/** Hands a verified APK to the system installer. The user still has to confirm the install. */
object ApkInstaller {

    sealed class Result {
        data object Launched : Result()
        data object NeedsPermission : Result()
        data class Refused(val reason: String) : Result()
    }

    fun install(context: Context, apkPath: String): Result {
        val file = File(apkPath)
        if (!file.isFile) return Result.Refused("Update file is missing")

        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return Result.NeedsPermission
        }

        signatureProblem(context, apkPath)?.let { return Result.Refused(it) }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return Result.Launched
    }

    /** Pre-flight so the user gets a clear message instead of a cryptic installer error. */
    private fun signatureProblem(context: Context, apkPath: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null // the OS enforces it anyway
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = pm.getPackageArchiveInfo(apkPath, flags) ?: return "File is not a valid APK"
        if (archive.packageName != context.packageName) {
            return "This APK is for ${archive.packageName}, but you are running ${context.packageName}. " +
                "Install the release build to receive release updates."
        }
        val installed = pm.getPackageInfo(context.packageName, flags)
        val a = archive.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
        val b = installed.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
        return if (a.isNotEmpty() && a == b) null
        else "The update is signed with a different key than the installed app, so Android would reject it."
    }
}
