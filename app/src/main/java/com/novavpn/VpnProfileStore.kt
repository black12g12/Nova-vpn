package com.novavpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Stores non-secret connection metadata only. */
class VpnProfileStore(context: Context) {
    private val preferences = context.getSharedPreferences("nova_vpn_profiles", Context.MODE_PRIVATE)

    fun loadProfiles(): List<VpnProfile> {
        val raw = preferences.getString(KEY_PROFILES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val protocol = runCatching { VpnProtocol.valueOf(item.optString("protocol")) }.getOrNull() ?: continue
                    val port = item.optInt("serverPort", -1)
                    val transport = item.optString("transport", "UDP")
                    val profile = VpnProfile(item.optString("name"), item.optString("serverHost"), port, protocol, transport)
                    if (profile.name.isNotBlank() && profile.serverHost.isNotBlank() &&
                        port in 1..65535 && transport in setOf("UDP", "TCP") &&
                        (protocol != VpnProtocol.WIREGUARD || transport == "UDP")
                    ) add(profile)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveProfile(profile: VpnProfile) {
        writeProfiles(loadProfiles().filterNot { it.name.equals(profile.name, ignoreCase = true) } + profile)
    }

    fun deleteProfile(profile: VpnProfile) {
        writeProfiles(loadProfiles().filterNot { it == profile })
    }

    private fun writeProfiles(profiles: List<VpnProfile>) {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(JSONObject()
                .put("name", profile.name)
                .put("serverHost", profile.serverHost)
                .put("serverPort", profile.serverPort)
                .put("protocol", profile.protocol.name)
                .put("transport", profile.transport))
        }
        preferences.edit().putString(KEY_PROFILES, array.toString()).apply()
    }

    private companion object {
        const val KEY_PROFILES = "profiles"
    }
}
