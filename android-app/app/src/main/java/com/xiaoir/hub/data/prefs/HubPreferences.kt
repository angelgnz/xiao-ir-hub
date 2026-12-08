package com.xiaoir.hub.data.prefs

import android.content.Context
import com.xiaoir.hub.data.model.DiscoveredHub
import org.json.JSONArray
import org.json.JSONObject

class HubPreferences(context: Context) {
  private val prefs = context.getSharedPreferences("xiao_ir_prefs", Context.MODE_PRIVATE)

  fun getActiveHubUrl(): String? = prefs.getString("active_hub_url", null)

  fun setActiveHubUrl(url: String?) {
    prefs.edit().putString("active_hub_url", url).apply()
  }

  fun getHubToken(baseUrl: String): String? =
    prefs.getString("hub_token_${baseUrl.trimEnd('/')}", null)

  fun setHubToken(baseUrl: String, token: String?) {
    val key = "hub_token_${baseUrl.trimEnd('/')}"
    if (token.isNullOrBlank()) {
      prefs.edit().remove(key).apply()
    } else {
      prefs.edit().putString(key, token).apply()
    }
  }

  fun getRecentHubs(): List<DiscoveredHub> {
    val raw = prefs.getString("recent_hubs", null) ?: return emptyList()
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          add(
            DiscoveredHub(
              name = o.optString("name", "XIAO IR Hub"),
              host = o.optString("host", ""),
              port = o.optInt("port", 80),
              deviceId = o.optString("deviceId", ""),
              wsPort = o.optInt("wsPort", 81)
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun saveRecentHub(hub: DiscoveredHub) {
    val current = getRecentHubs().filterNot { it.baseUrl == hub.baseUrl }
    val updated = (listOf(hub) + current).take(6)
    val arr = JSONArray().apply {
      updated.forEach {
        put(
          JSONObject().apply {
            put("name", it.name)
            put("host", it.host)
            put("port", it.port)
            put("deviceId", it.deviceId)
            put("wsPort", it.wsPort)
          }
        )
      }
    }
    prefs.edit().putString("recent_hubs", arr.toString()).apply()
  }
}
