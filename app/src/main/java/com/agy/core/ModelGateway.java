package com.agy.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Log;
import android.widget.Toast;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Keeps credentials out of the WebView, workspace and command line. */
public final class ModelGateway {
    private static final String ALIAS = "com.agy.modelGateway";
    private final Context app;
    private final SharedPreferences prefs;

    public ModelGateway(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("model_gateway", Context.MODE_PRIVATE);
    }

    public String url() { return prefs.getString("url", ""); }
    public String models() { return prefs.getString("models", ""); }
    public boolean configured() { return prefs.contains("key"); }

    private static SecretKey key() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(ALIAS, null);
        if (existing != null) return existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    private String readKey(String url) throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128,
                Base64.decode(prefs.getString("iv", ""), Base64.NO_WRAP)));
        cipher.updateAAD(url.getBytes(StandardCharsets.UTF_8));
        return new String(cipher.doFinal(Base64.decode(prefs.getString("key", ""), Base64.NO_WRAP)),
                StandardCharsets.UTF_8);
    }

    public void save(GatewayConfig config, String apiKey) throws GeneralSecurityException, IOException {
        SharedPreferences.Editor edit = prefs.edit();
        if (apiKey.isEmpty()) {
            if (!configured() || !url().equals(config.url)) {
                throw new IllegalArgumentException("Enter an API key for this base URL.");
            }
            readKey(config.url); // Verify that the saved credential is still usable.
        } else {
            if (!apiKey.matches("[!-~]+")) throw new IllegalArgumentException("Invalid API key.");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            cipher.updateAAD(config.url.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(apiKey.getBytes(StandardCharsets.UTF_8));
            edit.putString("iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                    .putString("key", Base64.encodeToString(encrypted, Base64.NO_WRAP));
        }
        if (!edit.putString("url", config.url).putString("models", config.models).commit()) {
            throw new IOException("Could not save gateway settings");
        }
    }

    public void clear() throws IOException {
        if (!prefs.edit().clear().commit()) throw new IOException("Could not clear gateway settings");
    }

    void apply(Map<String, String> env) {
        if (!configured()) return;
        try {
            GatewayConfig config = new GatewayConfig(url(), models());
            config.apply(env, readKey(config.url));
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            Log.w("ModelGateway", "Cannot open gateway settings. Re-enter the API key in Models.");
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(app,
                    "Custom models unavailable. Using built-in models. Re-enter your API key in Settings → Models.",
                    Toast.LENGTH_LONG).show());
        }
    }
}
