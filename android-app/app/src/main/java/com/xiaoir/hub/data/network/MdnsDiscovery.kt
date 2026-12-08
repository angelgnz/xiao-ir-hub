package com.xiaoir.hub.data.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.xiaoir.hub.data.model.DiscoveredHub
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.nio.charset.StandardCharsets

class MdnsDiscovery(private val context: Context) {
  companion object {
    private const val SERVICE_TYPE = "_xiao-ir._tcp."
  }

  fun discoverHubs(): Flow<List<DiscoveredHub>> = callbackFlow {
    val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    val multicastLock = wifiManager?.createMulticastLock("XiaoIrMdnsLock")?.apply {
      setReferenceCounted(true)
      acquire()
    }

    val found = linkedMapOf<String, DiscoveredHub>()

    val discoveryListener = object : NsdManager.DiscoveryListener {
      override fun onDiscoveryStarted(regType: String) {}

      override fun onServiceFound(service: NsdServiceInfo) {
        if (!service.serviceType.contains("_xiao-ir")) return
        nsdManager.resolveService(service, object : NsdManager.ResolveListener {
          override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}

          override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
            val hostAddr = serviceInfo.host?.hostAddress ?: return
            val attrs = serviceInfo.attributes
            val mac = attrs["mac"]?.toString(StandardCharsets.UTF_8).orEmpty()
            val wsPort = attrs["ws_port"]?.toString(StandardCharsets.UTF_8)?.toIntOrNull() ?: 81
            val hub = DiscoveredHub(
              name = serviceInfo.serviceName,
              host = hostAddr,
              port = serviceInfo.port.takeIf { it > 0 } ?: 80,
              deviceId = mac,
              wsPort = wsPort
            )
            synchronized(found) {
              found[hub.baseUrl] = hub
              trySend(found.values.toList())
            }
          }
        })
      }

      override fun onServiceLost(service: NsdServiceInfo) {
        synchronized(found) {
          val keysToRemove = found.filterValues { it.name == service.serviceName }.keys.toList()
          keysToRemove.forEach { found.remove(it) }
          trySend(found.values.toList())
        }
      }

      override fun onDiscoveryStopped(serviceType: String) {}
      override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
      override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
    }

    try {
      nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
    } catch (_: Exception) {
    }

    awaitClose {
      try {
        nsdManager.stopServiceDiscovery(discoveryListener)
      } catch (_: Exception) {
      }
      try {
        if (multicastLock?.isHeld == true) multicastLock.release()
      } catch (_: Exception) {
      }
    }
  }
}
