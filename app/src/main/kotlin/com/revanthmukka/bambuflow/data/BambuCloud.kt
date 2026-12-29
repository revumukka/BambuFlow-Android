package com.revanthmukka.bambuflow.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Direct Bambu Lab account access from the phone (the same cloud API Bambu Studio and Handy use), so the printer,
 * AMS, print history and MakerWorld work without the Mac. Slicing and AI generation still need the Mac bridge.
 */
class BambuCloud(private val store: SecureStore) {
    data class Session(val token: String, val refreshToken: String, val email: String, val uid: String, val name: String, val region: String)

    sealed interface LoginStep {
        data class SignedIn(val session: Session) : LoginStep
        data class NeedsEmailCode(val email: String, val message: String) : LoginStep
        data class NeedsTfa(val email: String, val tfaKey: String) : LoginStep
    }

    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    private val jsonType = "application/json".toMediaType()

    @Volatile var session: Session? = load()
        private set

    private fun base(region: String) = if (region == "cn") "https://api.bambulab.cn" else "https://api.bambulab.com"
    fun mqttHost(region: String) = if (region == "cn") "cn.mqtt.bambulab.com" else "us.mqtt.bambulab.com"

    private fun load(): Session? = store.get("cloud_session")?.let { s ->
        runCatching {
            val j = JSONObject(s)
            Session(j.getString("token"), j.optString("refresh"), j.optString("email"), j.getString("uid"), j.optString("name"), j.optString("region", "global"))
        }.getOrNull()
    }

    private fun save(s: Session?) {
        session = s
        store.put("cloud_session", s?.let {
            JSONObject().put("token", it.token).put("refresh", it.refreshToken).put("email", it.email)
                .put("uid", it.uid).put("name", it.name).put("region", it.region).toString()
        })
    }

    fun signOut() = save(null)

    private suspend fun call(method: String, url: String, body: JSONObject? = null, token: String? = session?.token): Pair<Int, JSONObject> =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url)
                .header("X-BBL-Client-Name", "BambuStudio")
                .header("X-BBL-Client-Type", "slicer")
                .header("X-BBL-Client-Version", "02.09.02.65")
                .header("X-BBL-Language", "en-US")
                .header("Accept", "application/json")
            if (!token.isNullOrBlank()) b.header("Authorization", "Bearer $token")
            if (method == "POST") b.post((body ?: JSONObject()).toString().toRequestBody(jsonType)) else b.get()
            http.newCall(b.build()).execute().use { r ->
                val text = r.body.string()
                r.code to (runCatching { JSONObject(text) }.getOrElse { JSONObject().put("message", text.take(200)) })
            }
        }

    private fun message(j: JSONObject, fallback: String) =
        j.optString("message").ifBlank { j.optString("error") }.ifBlank { fallback }

    suspend fun login(email: String, password: String, region: String): LoginStep {
        val (code, res) = call("POST", "${base(region)}/v1/user-service/user/login", JSONObject().put("account", email.trim()).put("password", password), token = "")
        if (code != 200) throw IllegalStateException(message(res, "Bambu Lab sign-in failed ($code)."))
        res.optString("accessToken").takeIf { it.isNotBlank() }?.let { return LoginStep.SignedIn(finish(it, res.optString("refreshToken"), email.trim(), region)) }
        val tfaKey = res.optString("tfaKey")
        return when {
            res.optString("loginType") == "verifyCode" -> { sendEmailCode(email, region); LoginStep.NeedsEmailCode(email.trim(), "Bambu Lab emailed a 6-digit code to ${email.trim()}.") }
            res.optString("loginType") == "tfa" || tfaKey.isNotBlank() -> LoginStep.NeedsTfa(email.trim(), tfaKey)
            else -> throw IllegalStateException(message(res, "Unexpected answer from Bambu Lab."))
        }
    }

    /** Passwordless: works for Google, Apple and email accounts alike. */
    suspend fun sendEmailCode(email: String, region: String): LoginStep.NeedsEmailCode {
        val (code, res) = call("POST", "${base(region)}/v1/user-service/user/sendemail/code", JSONObject().put("email", email.trim()).put("type", "codeLogin"), token = "")
        if (code != 200) throw IllegalStateException(message(res, "Couldn't send the code ($code)."))
        return LoginStep.NeedsEmailCode(email.trim(), "Bambu Lab emailed a 6-digit code to ${email.trim()}. Check Spam too.")
    }

    suspend fun verifyEmailCode(email: String, codeText: String, region: String): Session {
        val (code, res) = call("POST", "${base(region)}/v1/user-service/user/login", JSONObject().put("account", email.trim()).put("code", codeText.trim()), token = "")
        val tok = res.optString("accessToken")
        if (code != 200 || tok.isBlank()) throw IllegalStateException(message(res, "That code didn't work."))
        return finish(tok, res.optString("refreshToken"), email.trim(), region)
    }

    suspend fun verifyTfa(email: String, tfaKey: String, codeText: String, region: String): Session {
        val url = if (region == "cn") "https://bambulab.cn/api/sign-in/tfa" else "https://bambulab.com/api/sign-in/tfa"
        val (code, res) = call("POST", url, JSONObject().put("tfaKey", tfaKey).put("tfaCode", codeText.trim()), token = "")
        val tok = res.optString("accessToken").ifBlank { res.optString("token") }
        if (code != 200 || tok.isBlank()) throw IllegalStateException(message(res, "That code didn't work."))
        return finish(tok, res.optString("refreshToken"), email, region)
    }

    private suspend fun finish(token: String, refresh: String, email: String, region: String): Session {
        var uid = ""
        var name = email.substringBefore('@')
        val (c1, pref) = call("GET", "${base(region)}/v1/design-user-service/my/preference", token = token)
        if (c1 == 200) {
            uid = pref.optString("uid").ifBlank { pref.optJSONObject("data")?.optString("uid").orEmpty() }
            name = pref.optString("name").ifBlank { pref.optString("handle") }.ifBlank { name }
        }
        if (uid.isBlank()) {
            val (c2, prof) = call("GET", "${base(region)}/v1/user-service/my/profile", token = token)
            if (c2 == 200) { uid = prof.optString("uid"); name = prof.optString("name").ifBlank { name } }
        }
        if (uid.isBlank()) uid = uidFromJwt(token)
        if (uid.isBlank()) throw IllegalStateException("Signed in, but Bambu Lab didn't return an account ID.")
        return Session(token, refresh, email, uid, name, region).also(::save)
    }

    private fun uidFromJwt(token: String): String = runCatching {
        val seg = token.split('.')[1]
        val claims = JSONObject(String(Base64.decode(seg, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)))
        claims.optString("uid").ifBlank { claims.optString("sub") }.removePrefix("u_")
    }.getOrDefault("")

    private fun requireSession() = session ?: throw IllegalStateException("Sign in to your Bambu Lab account first.")

    private suspend fun authed(url: String): JSONObject {
        val s = requireSession()
        val (code, res) = call("GET", "${base(s.region)}$url")
        if (code == 401) { signOut(); throw IllegalStateException("Your Bambu Lab sign-in expired. Sign in again.") }
        if (code != 200) throw IllegalStateException(message(res, "Bambu Lab answered $code."))
        return res
    }

    suspend fun devices(): List<Device> = authed("/v1/iot-service/api/user/bind").optJSONArray("devices").objects().map { d ->
        Device(
            dev_id = d.optString("dev_id"),
            name = d.optString("name").ifBlank { d.optString("dev_product_name", "Bambu printer") },
            model = d.optString("dev_product_name").ifBlank { d.optString("dev_model_name") },
            online = d.optBoolean("online"),
            print_status = d.optString("print_status", "IDLE"),
            nozzle_diameter = d.optDouble("nozzle_diameter", 0.4),
        )
    }

    suspend fun tasks(): List<LibraryTask> = authed("/v1/user-service/my/tasks?limit=25").optJSONArray("hits").objects().map { t ->
        LibraryTask(
            id = t.optString("id"),
            title = t.optString("title", "Cloud print"),
            cover = t.optString("cover"),
            design_id = t.optString("designId"),
            instance_id = t.optString("instanceId"),
            weight_g = t.optDouble("weight", 0.0),
            cost_time_sec = t.optInt("costTime"),
            status = t.optInt("status"),
        )
    }

    suspend fun lookupDesign(query: String): DesignLookup {
        val id = Regex("(\\d{4,10})").find(query)?.value ?: throw IllegalArgumentException("Paste a MakerWorld link or model number.")
        val d = authed("/v1/design-service/design/$id")
        return DesignLookup(
            ok = true,
            id = id,
            title = d.optString("title"),
            cover = d.optString("coverUrl").ifBlank { d.optString("cover") },
            creator = d.optJSONObject("designCreator")?.optString("name").orEmpty(),
            instances = d.optJSONArray("instances").objects().map { i ->
                DesignInstance(
                    id = i.optString("id"),
                    profile_id = i.optString("profileId"),
                    title = i.optString("title", "Print profile"),
                    cover = i.optString("cover"),
                    weight_g = i.optDouble("weight", 0.0),
                    prediction_sec = i.optInt("prediction"),
                    plates = i.optJSONArray("plates")?.length()?.coerceAtLeast(1) ?: 1,
                )
            },
        )
    }
}

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
