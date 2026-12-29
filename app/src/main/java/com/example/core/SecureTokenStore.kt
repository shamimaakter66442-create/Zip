package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the user's GitHub Personal Access Token at rest using Android Keystore (AES-GCM).
 * The token never touches plaintext SharedPreferences or source code.
 */
object SecureTokenStore {

  private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
  private const val KEY_ALIAS = "zip2apk_github_token_key"
  private const val PREFS_NAME = "zip2apk_secure_prefs"
  private const val PREF_TOKEN_CT = "gh_token_ct"
  private const val PREF_TOKEN_IV = "gh_token_iv"
  private const val PREF_USERNAME = "gh_username"
  private const val PREF_PRIVATE_REPO = "gh_private_repo"
  private const val TRANSFORMATION = "AES/GCM/NoPadding"

  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
    val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
    if (existing != null) return existing.secretKey

    val keyGenerator =
      KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
    val spec =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  fun saveToken(context: Context, rawToken: String, username: String) {
    val cleaned = rawToken.trim()
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    if (cleaned.isEmpty()) {
      clearToken(context)
      return
    }
    runCatching {
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
      val iv = cipher.iv
      val ct = cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))
      prefs
        .edit()
        .putString(PREF_TOKEN_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
        .putString(PREF_TOKEN_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
        .putString(PREF_USERNAME, username)
        .apply()
    }
  }

  fun loadToken(context: Context): String {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val ctB64 = prefs.getString(PREF_TOKEN_CT, null) ?: return ""
    val ivB64 = prefs.getString(PREF_TOKEN_IV, null) ?: return ""
    return runCatching {
      val ct = Base64.decode(ctB64, Base64.NO_WRAP)
      val iv = Base64.decode(ivB64, Base64.NO_WRAP)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
      String(cipher.doFinal(ct), Charsets.UTF_8)
    }.getOrDefault("")
  }

  fun loadUsername(context: Context): String =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(PREF_USERNAME, "")
      .orEmpty()

  fun savePrivateRepoPreference(context: Context, isPrivate: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(PREF_PRIVATE_REPO, isPrivate)
      .apply()
  }

  fun loadPrivateRepoPreference(context: Context): Boolean =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(PREF_PRIVATE_REPO, true)

  fun clearToken(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .remove(PREF_TOKEN_CT)
      .remove(PREF_TOKEN_IV)
      .remove(PREF_USERNAME)
      .apply()
  }
}
