package com.revanthmukka.bambuflow.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Finds the Mac bridge. It advertises itself over Bonjour as `_bambuflow._tcp`; the Android emulator reaches
 * the Mac at 10.0.2.2. A URL typed in Settings always wins.
 */
object BridgeDiscovery {
    private const val PREFS = "bridge"
    private const val KEY_URL = "url"
    private const val KEY_LAST = "last_good"
    private const val KEY_TAILSCALE = "tailscale"
    const val EMULATOR_URL = "http://10.0.2.2:8770"

    fun savedUrl(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_URL, null)

    fun saveUrl(context: Context, url: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (url.isNullOrBlank()) remove(KEY_URL) else putString(KEY_URL, normalize(url))
        }.apply()
    }

    /** Addresses to try, best first: typed in Settings, last one that worked, the Mac's Tailscale address, the emulator host. */
    fun candidates(context: Context): List<String> {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return listOfNotNull(
            p.getString(KEY_URL, null),
            p.getString(KEY_LAST, null),
            p.getString(KEY_TAILSCALE, null),
            EMULATOR_URL.takeIf { isEmulator },
        ).distinct()
    }

    /** Remembers a working address and the Mac's Tailscale IP so the Mac is found again away from home. */
    fun remember(context: Context, url: String, tailscaleIp: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            putString(KEY_LAST, normalize(url))
            if (!tailscaleIp.isNullOrBlank()) putString(KEY_TAILSCALE, normalize(tailscaleIp))
        }.apply()
    }

    fun normalize(raw: String): String {
        var u = raw.trim().trimEnd('/')
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "http://$u"
        if (Regex(":\\d+$").find(u.substringAfter("://")) == null) u = "$u:8770"
        return u
    }

    val isEmulator: Boolean
        get() = Build.FINGERPRINT.contains("generic") || Build.MODEL.contains("sdk_gphone") ||
            Build.PRODUCT.contains("sdk") || Build.HARDWARE.contains("ranchu")

    /** Resolves the bridge on the local network via Bonjour, or null within [timeoutMs]. */
    suspend fun findOnNetwork(context: Context, timeoutMs: Long = 4000): String? = withTimeoutOrNull(timeoutMs) {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        suspendCancellableCoroutine { cont ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onServiceFound(info: NsdServiceInfo) {
                    @Suppress("DEPRECATION")
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(s: NsdServiceInfo, code: Int) {}
                        override fun onServiceResolved(s: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host = s.host?.hostAddress ?: return
                            if (cont.isActive) cont.resume("http://$host:${s.port}")
                        }
                    })
                }
                override fun onStartDiscoveryFailed(t: String, code: Int) { if (cont.isActive) cont.resume(null) }
                override fun onStopDiscoveryFailed(t: String, code: Int) {}
                override fun onDiscoveryStarted(t: String) {}
                override fun onDiscoveryStopped(t: String) {}
                override fun onServiceLost(info: NsdServiceInfo) {}
            }
            nsd.discoverServices("_bambuflow._tcp", NsdManager.PROTOCOL_DNS_SD, listener)
            cont.invokeOnCancellation { runCatching { nsd.stopServiceDiscovery(listener) } }
        }
    }
}
