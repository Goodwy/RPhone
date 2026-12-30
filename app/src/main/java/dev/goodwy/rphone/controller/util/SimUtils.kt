package dev.goodwy.rphone.controller.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import dev.goodwy.core.controller.util.PreferenceManager

/** Returns true if the device currently has 2 or more call-capable SIMs (dual/multi-SIM). */
fun hasDualSim(context: Context): Boolean {
    return try {
        val hasPhoneState = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return false
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
        telecomManager.callCapablePhoneAccounts.size >= 2
    } catch (_: Exception) {
        false
    }
}

fun isAirplaneModeOn(context: Context): Boolean {
    return try {
        android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) != 0
    } catch (e: Exception) {
        false
    }
}

@RequiresPermission(Manifest.permission.ACCESS_NETWORK_STATE)
fun isWifiConnected(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    } catch (e: Exception) {
        false
    }
}

fun isVoicemailNumber(context: Context, number: String?): Boolean {
    if (number.isNullOrBlank()) return false
    val clean = number.trim()
    if (clean.equals("voicemail", ignoreCase = true) || clean.startsWith("voicemail:", ignoreCase = true)) {
        return true
    }
    val prefs = PreferenceManager(context)
    val configuredVm = prefs.getString(PreferenceManager.KEY_VOICEMAIL_NUMBER, null)
    if (!configuredVm.isNullOrBlank() && areNumbersEqual(clean, configuredVm)) {
        return true
    }
    val systemVmNumbers = getSystemVoicemailNumbers(context)
    if (systemVmNumbers.any { areNumbersEqual(clean, it) }) {
        return true
    }
    return try {
        @Suppress("DEPRECATION")
        PhoneNumberUtils.isVoiceMailNumber(clean)
    } catch (_: Exception) {
        false
    }
}

fun getSystemVoicemailNumbers(context: Context): Set<String> {
    val result = mutableSetOf<String>()

    val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
        try {
            val accounts = telecomManager.callCapablePhoneAccounts

            for (handle in accounts) {
                try {
                    val num = telecomManager.getVoiceMailNumber(handle)
                    if (!num.isNullOrBlank()) result.add(num.trim())
                } catch (_: SecurityException) {
                } catch (_: Exception) {
                }
            }
        } catch (e: SecurityException) {
        } catch (e: Exception) {}

        if (result.isEmpty()) try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            val num = tm.voiceMailNumber
            if (!num.isNullOrEmpty()) result.add(num.trim())
        } catch (e: SecurityException) {
        } catch (e: Exception) {}
    }
    return result
}

data class DeviceImeiInfo(
    val imei1: String? = null,
    val imei2: String? = null,
    val meid: String? = null,
    val serial: String? = null
)

@SuppressLint("HardwareIds")
@RequiresPermission("android.permission.READ_PRIVILEGED_PHONE_STATE")
fun getDeviceImeiInfo(context: Context): DeviceImeiInfo {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    var imei1: String? = null
    var imei2: String? = null
    var meid: String? = null

    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
        try {
            imei1 = try { tm.getImei(0) } catch (e: Exception) { null }
            imei2 = try { tm.getImei(1) } catch (e: Exception) { null }
            meid = try { tm.getMeid() } catch (e: Exception) { null }
            if (imei1.isNullOrEmpty()) {
                @Suppress("DEPRECATION")
                imei1 = try { tm.deviceId } catch (e: Exception) { null }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    return DeviceImeiInfo(imei1 = imei1, imei2 = imei2, meid = meid, serial = null)
}