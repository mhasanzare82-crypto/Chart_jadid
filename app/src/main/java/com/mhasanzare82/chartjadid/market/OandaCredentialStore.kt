package com.mhasanzare82.chartjadid.market

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class OandaCredentialStore(context:Context) {
    private val prefs=context.getSharedPreferences("secure_oanda",Context.MODE_PRIVATE)
    private val alias="chartjadid_oanda_v1"
    private fun key():SecretKey {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (ks.getKey(alias,null) as? SecretKey)?.let{return it}
        val gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
    fun save(token:String,accountId:String,environment:OandaEnvironment) {
        val clear=JSONObject().put("token",token.trim()).put("account",accountId.trim()).put("environment",environment.name).toString().toByteArray(Charsets.UTF_8)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key())
        val encrypted=cipher.doFinal(clear)
        prefs.edit().putString("iv",Base64.encodeToString(cipher.iv,Base64.NO_WRAP)).putString("data",Base64.encodeToString(encrypted,Base64.NO_WRAP)).apply()
    }
    fun load():OandaCredentials?=runCatching{
        val iv=Base64.decode(prefs.getString("iv",null),Base64.NO_WRAP)
        val data=Base64.decode(prefs.getString("data",null),Base64.NO_WRAP)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,iv))
        val j=JSONObject(String(cipher.doFinal(data),Charsets.UTF_8))
        OandaCredentials(j.getString("token"),j.getString("account"),OandaEnvironment.valueOf(j.getString("environment")))
    }.getOrNull()
    fun clear(){prefs.edit().clear().apply()}
}
