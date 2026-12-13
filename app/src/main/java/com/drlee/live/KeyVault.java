package com.drlee.live;
import android.content.Context;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
final class KeyVault {
 static javax.crypto.SecretKey key() throws Exception {KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);String alias="drlee_live_gemini";if(!ks.containsAlias(alias)){KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());gen.generateKey();}return (javax.crypto.SecretKey)ks.getKey(alias,null);}
 static void write(Context c,String value)throws Exception{android.content.SharedPreferences p=c.getSharedPreferences("vault",0);if(value.isEmpty()){p.edit().clear().apply();return;}Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());p.edit().putString("iv",Base64.encodeToString(cipher.getIV(),2)).putString("data",Base64.encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)),2)).apply();}
 static String read(Context c){try{android.content.SharedPreferences p=c.getSharedPreferences("vault",0);String data=p.getString("data",null);if(data==null)return "";Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(p.getString("iv",""),2)));return new String(cipher.doFinal(Base64.decode(data,2)),StandardCharsets.UTF_8);}catch(Exception e){return "";}}
}
