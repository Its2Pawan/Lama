// Lama by Its2Pawan - clean-room Microsoft sign-in (device-code flow).
// Logic follows the public Microsoft identity platform + Xbox Live +
// Minecraft services documentation. No code copied from any launcher.
// The user supplies their own Azure app (public client) id; Lama never
// sees or stores the Microsoft password, and no client secret is used.
package com.itspawan.lama.core

import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object MicrosoftAuth {
    data class DeviceCode(val userCode: String, val deviceCode: String,
                          val verificationUri: String, val intervalSec: Int)
    data class Profile(val name: String, val uuid: String)

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")

    private fun postForm(url: String, form: Map<String, String>): Pair<Int, JSONObject> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"; conn.doOutput = true
        conn.connectTimeout = 15000; conn.readTimeout = 15000
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        OutputStreamWriter(conn.outputStream).use { w ->
            w.write(form.entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) })
        }
        return readJson(conn)
    }

    private fun postJson(url: String, body: JSONObject, bearer: String? = null): Pair<Int, JSONObject> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"; conn.doOutput = true
        conn.connectTimeout = 15000; conn.readTimeout = 15000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        if (bearer != null) conn.setRequestProperty("Authorization", "Bearer $bearer")
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        return readJson(conn)
    }

    private fun getJson(url: String, bearer: String): Pair<Int, JSONObject> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 15000
        conn.setRequestProperty("Authorization", "Bearer $bearer")
        conn.setRequestProperty("Accept", "application/json")
        return readJson(conn)
    }

    private fun readJson(conn: HttpURLConnection): Pair<Int, JSONObject> {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.readText().orEmpty()
        return code to runCatching { JSONObject(text) }.getOrDefault(JSONObject())
    }

    // Step 1: ask Microsoft for a device code the user types at the link.
    fun requestDeviceCode(clientId: String): DeviceCode {
        val (code, json) = postForm(
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode",
            mapOf("client_id" to clientId, "scope" to "XboxLive.signin offline_access"))
        if (code !in 200..299 || !json.has("device_code"))
            throw IllegalStateException(json.optString("error_description")
                .ifEmpty { "Microsoft device-code request failed (HTTP $code). Check the Azure app id." })
        return DeviceCode(json.optString("user_code"), json.optString("device_code"),
            json.optString("verification_uri", "https://microsoft.com/link"),
            json.optInt("interval", 5).coerceAtLeast(1))
    }

    // Step 2: poll until the user finishes sign-in in the browser.
    // Returns the Microsoft access token (kept in memory only).
    fun pollForToken(clientId: String, device: DeviceCode,
                     isCancelled: () -> Boolean = { false }): String {
        var waitSec = device.intervalSec
        val deadline = System.currentTimeMillis() + 15 * 60 * 1000L
        while (System.currentTimeMillis() < deadline) {
            if (isCancelled()) throw IllegalStateException("Sign-in cancelled.")
            Thread.sleep(waitSec * 1000L)
            val (code, json) = postForm(
                "https://login.microsoftonline.com/consumers/oauth2/v2.0/token",
                mapOf("client_id" to clientId,
                    "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                    "device_code" to device.deviceCode))
            if (code in 200..299 && json.has("access_token"))
                return json.getString("access_token")
            when (json.optString("error")) {
                "authorization_pending" -> { } // keep polling
                "slow_down" -> waitSec += 5
                "authorization_declined" -> throw IllegalStateException("Sign-in was declined.")
                "expired_token" -> throw IllegalStateException("The code expired. Start sign-in again.")
                else -> throw IllegalStateException(json.optString("error_description")
                    .ifEmpty { "Microsoft token request failed (HTTP $code)." })
            }
        }
        throw IllegalStateException("Sign-in timed out. Start again.")
    }

    // Steps 3-6: Microsoft token -> Xbox Live -> XSTS -> Minecraft -> profile.
    fun fetchMinecraftProfile(msAccessToken: String): Profile {
        val (xblCode, xbl) = postJson("https://user.auth.xboxlive.com/user/authenticate",
            JSONObject().apply {
                put("Properties", JSONObject().apply {
                    put("AuthMethod", "RPS"); put("SiteName", "user.auth.xboxlive.com")
                    put("RpsTicket", "d=$msAccessToken")
                })
                put("RelyingParty", "http://auth.xboxlive.com"); put("TokenType", "JWT")
            })
        if (xblCode !in 200..299) throw IllegalStateException("Xbox Live sign-in failed (HTTP $xblCode).")
        val xblToken = xbl.getString("Token")
        val userHash = xbl.getJSONObject("DisplayClaims").getJSONArray("xui")
            .getJSONObject(0).getString("uhs")

        val (xstsCode, xsts) = postJson("https://xsts.auth.xboxlive.com/xsts/authorize",
            JSONObject().apply {
                put("Properties", JSONObject().apply {
                    put("SandboxId", "RETAIL")
                    put("UserTokens", org.json.JSONArray(listOf(xblToken)))
                })
                put("RelyingParty", "rp://api.minecraftservices.com/"); put("TokenType", "JWT")
            })
        if (xstsCode !in 200..299) {
            val err = xsts.optLong("XErr")
            throw IllegalStateException(when (err) {
                2148916233L -> "This Microsoft account has no Xbox profile. Create one at xbox.com first."
                2148916238L -> "This is a child account; an adult must add it to a family first."
                else -> "Xbox XSTS authorization failed (HTTP $xstsCode)."
            })
        }
        val xstsToken = xsts.getString("Token")

        val (mcCode, mc) = postJson(
            "https://api.minecraftservices.com/authentication/login_with_xbox",
            JSONObject().put("identityToken", "XBL3.0 x=$userHash;$xstsToken"))
        if (mcCode !in 200..299) throw IllegalStateException("Minecraft sign-in failed (HTTP $mcCode).")
        val mcToken = mc.getString("access_token")

        val (profCode, prof) = getJson("https://api.minecraftservices.com/minecraft/profile", mcToken)
        if (profCode == 404) throw IllegalStateException(
            "This Microsoft account does not own Minecraft Java Edition.")
        if (profCode !in 200..299) throw IllegalStateException("Could not read Minecraft profile (HTTP $profCode).")
        return Profile(prof.optString("name"), prof.optString("id"))
    }
}
