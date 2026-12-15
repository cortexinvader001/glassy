package com.glass.launcher.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ApiKey(val id: String, val label: String, val key: String, val enabled: Boolean = true)

/** AES-GCM encryption with a key that lives in the Android Keystore (never leaves secure hardware). */
class SecretStore(context: Context) {
    private val prefs = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun put(name: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit().putString(name, Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)).apply()
    }

    fun get(name: String): String? {
        val raw = prefs.getString(name, null) ?: return null
        return try {
            val bytes = Base64.decode(raw, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private companion object { const val ALIAS = "glass_launcher_secrets" }
}

/** A pool of API keys. The AI client rotates through the enabled ones and fails over automatically. */
class ApiKeyRepository(context: Context) {
    private val store = SecretStore(context)
    private val _keys = MutableStateFlow(load())
    val keys: StateFlow<List<ApiKey>> = _keys

    private fun load(): List<ApiKey> {
        val json = store.get(STORE_NAME) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ApiKey(o.getString("id"), o.getString("label"), o.getString("key"), o.optBoolean("enabled", true))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun persist(list: List<ApiKey>) {
        val arr = JSONArray()
        list.forEach { k ->
            arr.put(JSONObject().put("id", k.id).put("label", k.label).put("key", k.key).put("enabled", k.enabled))
        }
        store.put(STORE_NAME, arr.toString())
        _keys.value = list
    }

    fun add(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty() || _keys.value.any { it.key == trimmed }) return
        persist(_keys.value + ApiKey(UUID.randomUUID().toString(), "Key ${_keys.value.size + 1}", trimmed))
    }

    fun remove(id: String) = persist(_keys.value.filter { it.id != id })

    fun setEnabled(id: String, enabled: Boolean) =
        persist(_keys.value.map { if (it.id == id) it.copy(enabled = enabled) else it })

    private companion object { const val STORE_NAME = "api_keys" }
}
