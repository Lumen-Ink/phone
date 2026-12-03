package app.lumen.phone.calls

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager

enum class DialResult {
    /** An Android übergeben; als Standard-App erscheint der Anruf in [Calls.state]. */
    OK,
    EMPTY,
    /** CALL_PHONE fehlt: anfragen oder [Dialer.openSystemDialer] anbieten. */
    NEEDS_PERMISSION,
    FAILED,
}

/**
 * Wählen. Immer über TelecomManager.placeCall, damit Android die Herkunft prüft und Sonderfälle selbst
 * behandelt. Nummern werden nie geprüft, gefiltert oder umgeschrieben. Braucht weder Kontakte noch Anrufliste.
 */
object Dialer {
    fun call(context: Context, number: String): DialResult {
        if (number.isBlank()) return DialResult.EMPTY
        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            return DialResult.NEEDS_PERMISSION
        }
        return try {
            context.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", number, null), Bundle())
            DialResult.OK
        } catch (e: SecurityException) {
            DialResult.NEEDS_PERMISSION
        } catch (e: Exception) {
            DialResult.FAILED
        }
    }

    /** Rückweg: die Nummer in der vorinstallierten Telefon-App öffnen. */
    fun openSystemDialer(context: Context, number: String): Boolean = runCatching {
        val telecom = context.getSystemService(TelecomManager::class.java)
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        telecom.systemDialerPackage?.takeIf { it != context.packageName }?.let(intent::setPackage)
        context.startActivity(intent)
    }.isSuccess

    fun isDefaultDialer(context: Context): Boolean =
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == context.packageName

    /** Androids Dialog "Standard-Telefon-App". Nur nach einem ausdrücklichen Tipp starten. null = nicht möglich. */
    fun defaultDialerRequest(context: Context): Intent? {
        val roles = context.getSystemService(RoleManager::class.java) ?: return null
        if (!roles.isRoleAvailable(RoleManager.ROLE_DIALER) || roles.isRoleHeld(RoleManager.ROLE_DIALER)) return null
        return roles.createRequestRoleIntent(RoleManager.ROLE_DIALER)
    }
}
