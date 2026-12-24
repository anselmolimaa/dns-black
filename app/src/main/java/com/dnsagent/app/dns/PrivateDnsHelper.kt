package com.dnsagent.app.dns

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Optional helper for Android system Private DNS (DNS-over-TLS).
 * Writing Settings.Global requires WRITE_SECURE_SETTINGS, which can only be granted via ADB.
 */
object PrivateDnsHelper {

    private const val KEY_MODE = "private_dns_mode"
    private const val KEY_SPECIFIER = "private_dns_specifier"

    const val ADB_GRANT_COMMAND =
        "adb shell pm grant com.dnsagent.app android.permission.WRITE_SECURE_SETTINGS"

    fun hasWriteSecureSettings(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

    fun getCurrentPrivateDns(context: Context): Pair<String, String?> {
        return try {
            val resolver = context.contentResolver
            val mode = Settings.Global.getString(resolver, KEY_MODE) ?: "opportunistic"
            val host = Settings.Global.getString(resolver, KEY_SPECIFIER)
            mode to host
        } catch (_: Throwable) {
            "unknown" to null
        }
    }

    fun applyPrivateDnsHostname(context: Context, hostname: String): Result<Unit> {
        if (!hasWriteSecureSettings(context)) {
            return Result.failure(
                SecurityException("Permissão WRITE_SECURE_SETTINGS não concedida via ADB.")
            )
        }
        return runCatching {
            val resolver = context.contentResolver
            Settings.Global.putString(resolver, KEY_SPECIFIER, hostname.trim())
            Settings.Global.putString(resolver, KEY_MODE, "hostname")
        }
    }

    fun resetPrivateDnsToAutomatic(context: Context): Result<Unit> {
        if (!hasWriteSecureSettings(context)) {
            return Result.failure(
                SecurityException("Permissão WRITE_SECURE_SETTINGS não concedida via ADB.")
            )
        }
        return runCatching {
            Settings.Global.putString(context.contentResolver, KEY_MODE, "opportunistic")
        }
    }
}
