package com.tulsigroups.aicompare;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** The API keys, encrypted with a key that never leaves the phone's keystore. */
final class Keys {
    private static final String ALIAS = "api-keys";

    private Keys() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("keys", Context.MODE_PRIVATE);
    }

    private static SecretKey secret() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey key = (SecretKey) store.getKey(ALIAS, null);
        if (key != null) return key;
        KeyGenerator maker = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        maker.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return maker.generateKey();
    }

    static boolean save(Context context, Ai ai, String key) {
        if (key.isEmpty()) {
            prefs(context).edit().remove(ai.name()).apply();
            return true;
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, secret());
            String saved = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":"
                    + Base64.encodeToString(cipher.doFinal(key.getBytes("UTF-8")), Base64.NO_WRAP);
            prefs(context).edit().putString(ai.name(), saved).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Null if there is none. */
    static String get(Context context, Ai ai) {
        String saved = prefs(context).getString(ai.name(), null);
        if (saved == null) return null;
        try {
            String[] parts = saved.split(":");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secret(), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    static String model(Context context, Ai ai) {
        return prefs(context).getString("model_" + ai.name(), ai.model);
    }

    static void saveModel(Context context, Ai ai, String model) {
        SharedPreferences.Editor edit = prefs(context).edit();
        if (model.isEmpty() || model.equals(ai.model)) edit.remove("model_" + ai.name());
        else edit.putString("model_" + ai.name(), model);
        edit.apply();
    }
}
