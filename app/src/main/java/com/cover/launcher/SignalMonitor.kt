package com.cover.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import java.util.concurrent.Executor

/**
 * Theo dõi sóng từng SIM (cần quyền READ_PHONE_STATE) + loại mạng (5G/4G/3G).
 * Callback luôn chạy trên main thread.
 */
class SignalMonitor(
    private val ctx: Context,
    private val onChange: (List<SimState>) -> Unit
) {
    data class SimState(
        val slot: Int,
        val subId: Int,
        val level: Int,
        val label: String,
        val inService: Boolean
    )

    private val subs = ctx.getSystemService(SubscriptionManager::class.java)
    private val telephony = ctx.getSystemService(TelephonyManager::class.java)
    private val executor: Executor = ContextCompat.getMainExecutor(ctx)

    private val registered = LinkedHashMap<Int, Pair<TelephonyManager, SimCallback>>()
    private val states = HashMap<Int, SimState>()
    private var running = false

    private val subListener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
        override fun onSubscriptionsChanged() {
            rebuild()
        }
    }

    fun start() {
        if (running) return
        running = true
        try {
            subs.addOnSubscriptionsChangedListener(executor, subListener)
        } catch (_: SecurityException) {
        }
        rebuild()
    }

    fun stop() {
        running = false
        try {
            subs.removeOnSubscriptionsChangedListener(subListener)
        } catch (_: Exception) {
        }
        clear()
    }

    fun restart() {
        stop()
        start()
    }

    private fun hasPermission() =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    private fun clear() {
        for ((_, pair) in registered) {
            try {
                pair.first.unregisterTelephonyCallback(pair.second)
            } catch (_: Exception) {
            }
        }
        registered.clear()
        states.clear()
    }

    private fun rebuild() {
        if (!running) return
        clear()
        if (!hasPermission()) {
            publish()
            return
        }
        val list = try {
            subs.activeSubscriptionInfoList
        } catch (e: SecurityException) {
            null
        } ?: emptyList()

        for (info in list) {
            val subId = info.subscriptionId
            states[subId] = SimState(info.simSlotIndex, subId, 0, "", true)
            val tm = telephony.createForSubscriptionId(subId)
            val cb = SimCallback(subId)
            try {
                tm.registerTelephonyCallback(executor, cb)
                registered[subId] = tm to cb
            } catch (_: SecurityException) {
            }
        }
        publish()
    }

    private fun update(subId: Int, f: (SimState) -> SimState) {
        val cur = states[subId] ?: return
        states[subId] = f(cur)
        publish()
    }

    private fun publish() {
        onChange(states.values.sortedBy { it.slot })
    }

    private inner class SimCallback(val subId: Int) :
        TelephonyCallback(),
        TelephonyCallback.SignalStrengthsListener,
        TelephonyCallback.DisplayInfoListener,
        TelephonyCallback.ServiceStateListener {

        override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
            update(subId) { it.copy(level = signalStrength.level) }
        }

        override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
            update(subId) { it.copy(label = labelOf(telephonyDisplayInfo)) }
        }

        override fun onServiceStateChanged(serviceState: ServiceState) {
            update(subId) { it.copy(inService = serviceState.state == ServiceState.STATE_IN_SERVICE) }
        }
    }

    private fun labelOf(i: TelephonyDisplayInfo): String {
        val o = i.overrideNetworkType
        if (o == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA ||
            o == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED
        ) return "5G"

        return when (i.networkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G"
            TelephonyManager.NETWORK_TYPE_UMTS,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A,
            TelephonyManager.NETWORK_TYPE_EVDO_B -> "3G"
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_CDMA,
            TelephonyManager.NETWORK_TYPE_1xRTT -> "2G"
            else -> ""
        }
    }
}

/** Theo dõi wifi: có kết nối không + mức sóng 0..4 */
class WifiMonitor(
    ctx: Context,
    private val onChange: (connected: Boolean, level: Int) -> Unit
) {
    private val cm = ctx.getSystemService(ConnectivityManager::class.java)
    private val wm = ctx.applicationContext.getSystemService(WifiManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val info = caps.transportInfo as? WifiInfo
            val level = if (info != null) wm.calculateSignalLevel(info.rssi) else 0
            onChange(true, level.coerceIn(0, 4))
        }

        override fun onLost(network: Network) {
            onChange(false, 0)
        }
    }

    fun start() {
        onChange(false, 0)
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        cm.registerNetworkCallback(req, callback, handler)
    }

    fun stop() {
        try {
            cm.unregisterNetworkCallback(callback)
        } catch (_: Exception) {
        }
    }
}
