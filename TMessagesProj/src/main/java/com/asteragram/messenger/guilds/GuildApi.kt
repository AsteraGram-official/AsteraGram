package com.asteragram.messenger.guilds

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.UserConfig
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Service URL is fixed; bearer tokens are never forwarded to redirects. */
object GuildApi {
    const val HOST = "guilds.asteragram-admin.workers.dev"
    private const val URL_ROOT = "https://$HOST/api/v1/guilds"
    private const val MAX_RESPONSE = 512 * 1024
    private const val ALIAS = "asteragram.guild.session.v1"
    private val executor = ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS, ArrayBlockingQueue(32))
    private val memory = mutableMapOf<String, String>()
    private val loaded = mutableSetOf<String>()
    private val guid = Regex("[A-Fa-f0-9-]{36}")
    private val tokenChars = Regex("[a-zA-Z0-9._~-]{24,512}")
    private val safeId = Regex("[a-zA-Z0-9_-]{1,128}")

    data class Guild(val id: String, val name: String, val tag: String, val emblem: Int,
                     val description: String, val access: String, val memberCount: Int,
                     val groupUsername: String, val announcement: String, val rules: String) {
        companion object {
            fun read(json: JSONObject?): Guild? {
                json ?: return null
                val id = json.optString("id")
                val tag = json.optString("tag")
                val name = json.optString("name")
                if (!guid.matches(id) || !Regex("[A-Z0-9]{3,5}").matches(tag) || name.isBlank()) return null
                return Guild(id, name.take(80), tag, json.optInt("emblem").coerceIn(0, 9),
                    string(json, "description").take(2000), json.optString("access"),
                    json.optInt("memberCount").coerceAtLeast(0),
                    string(json, "groupUsername"), string(json, "announcement").take(2000),
                    string(json, "rules").take(2000))
            }
        }
    }

    data class Profile(val id: String, val tag: String, val name: String, val emblem: Int, val role: String?)
    fun interface ProfileCallback { fun onResult(profile: Profile?) }

    data class Reply(val status: Int, val data: JSONObject) {
        val ok: Boolean get() = status in 200..299
        val error: String get() = data.optString("error")
    }

    @JvmStatic
    fun getProfile(account: Int, userId: Long, callback: ProfileCallback) {
        if (userId <= 0) return callback.onResult(null)
        call(account, "/profile/" + userId, authenticated = false) { reply ->
            val guild = if (reply.ok) Guild.read(reply.data.optJSONObject("guild")) else null
            callback.onResult(guild?.let {
                Profile(it.id, it.tag, it.name, it.emblem, string(reply.data, "role").ifEmpty { null })
            })
        }
    }

    fun validGuildId(value: String) = guid.matches(value)
    fun validInviteCode(value: String) = safeId.matches(value)

    fun call(account: Int, path: String, method: String = "GET", body: JSONObject? = null,
             authenticated: Boolean = true, callback: (Reply) -> Unit) {
        val accountId = accountKey(account)
        try {
            executor.execute {
                val reply = runCatching { request(method, path, body, if (authenticated) token(accountId) else null) }
                    .getOrElse { Reply(0, JSONObject()) }
                if (reply.ok && path == "/auth/start") {
                    val received = reply.data.optString("token")
                    if (accountKey(account) == accountId && accountId != null && tokenChars.matches(received)) {
                        save(accountId, received)
                    }
                }
                AndroidUtilities.runOnUIThread {
                    if (accountKey(account) == accountId) callback(reply)
                    else callback(Reply(0, JSONObject()))
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            AndroidUtilities.runOnUIThread { callback(Reply(0, JSONObject())) }
        }
    }

    fun clearSession(account: Int) {
        val key = accountKey(account) ?: return
        synchronized(this) {
            memory.remove(key)
            loaded.add(key)
            prefs().edit().remove(key).apply()
        }
    }

    @Synchronized
    private fun token(key: String?): String? {
        key ?: return null
        if (loaded.add(key)) {
            runCatching {
                val encrypted = Base64.decode(prefs().getString(key, null) ?: return@runCatching, Base64.NO_WRAP)
                if (encrypted.size <= 28) return@runCatching
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, encrypted.copyOfRange(0, 12)))
                cipher.updateAAD(key.toByteArray())
                val value = cipher.doFinal(encrypted.copyOfRange(12, encrypted.size)).decodeToString()
                if (tokenChars.matches(value)) memory[key] = value
            }
        }
        return memory[key]
    }

    @Synchronized
    private fun save(key: String, value: String) {
        loaded.add(key)
        memory[key] = value
        prefs().edit().remove(key).apply()
        runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secret())
            cipher.updateAAD(key.toByteArray())
            if (cipher.iv.size != 12) return@runCatching
            val data = cipher.iv + cipher.doFinal(value.toByteArray())
            prefs().edit().putString(key, Base64.encodeToString(data, Base64.NO_WRAP)).apply()
        }
    }

    private fun secret(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return ks.getKey(ALIAS, null) as? SecretKey ?: KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        ).run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private fun prefs() = ApplicationLoader.applicationContext.getSharedPreferences("astera_guild_auth", Context.MODE_PRIVATE)
    private fun accountKey(account: Int): String? = UserConfig.getInstance(account).clientUserId
        .takeIf { it > 0 }?.let { account.toString() + ":" + it }

    private fun request(method: String, path: String, body: JSONObject?, token: String?): Reply {
        require(path.startsWith("/") || path.isEmpty() || path.startsWith("?"))
        val connection = URL(URL_ROOT + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 7000
            connection.readTimeout = 9000
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            if (token != null) connection.setRequestProperty("Authorization", "Bearer " + token)
            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                require(bytes.size <= 16000)
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_RESPONSE) throw IllegalArgumentException()
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            }
            val json = runCatching { JSONObject(text?.takeIf { it.isNotBlank() } ?: "{}") }.getOrElse {
                return Reply(if (code in 200..299) 0 else code, JSONObject())
            }
            return Reply(code, json)
        } finally {
            connection.disconnect()
        }
    }

    private fun string(json: JSONObject, key: String) = if (json.isNull(key)) "" else json.optString(key)
}
