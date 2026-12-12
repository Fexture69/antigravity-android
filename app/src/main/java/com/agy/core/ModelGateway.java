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
import java.util.UUID;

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

    /** Extra request headers, stored encrypted because they often carry tokens. */
    public String headers() {
        if (!prefs.contains("headers")) return "";
        try {
            return decrypt("headers", url());
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            Log.w("ModelGateway", "Cannot read saved gateway headers.");
            return "";
        }
    }

    /**
     * A stable per-install identifier used for OpenCode's session header so its
     * routing and prompt cache can recognise this client across restarts.
     */
    public String session() {
        String existing = prefs.getString("session", "");
        if (existing != null && !existing.isEmpty()) return existing;
        String generated = UUID.randomUUID().toString();
        prefs.edit().putString("session", generated).apply();
        return generated;
    }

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

    private String decrypt(String valueKey, String aad) throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128,
                Base64.decode(prefs.getString(valueKey + "_iv", ""), Base64.NO_WRAP)));
        cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
        return new String(cipher.doFinal(Base64.decode(prefs.getString(valueKey, ""), Base64.NO_WRAP)),
                StandardCharsets.UTF_8);
    }

    private static void encrypt(SharedPreferences.Editor edit, String valueKey, String value, String aad)
            throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
        byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        edit.putString(valueKey + "_iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                .putString(valueKey, Base64.encodeToString(encrypted, Base64.NO_WRAP));
    }

    public void save(GatewayConfig config, String apiKey, String headers) throws GeneralSecurityException, IOException {
        SharedPreferences.Editor edit = prefs.edit();
        if (apiKey.isEmpty()) {
            if (!configured() || !url().equals(config.url)) {
                throw new IllegalArgumentException("Enter an API key for this base URL.");
            }
            decrypt("key", config.url); // Verify that the saved credential is still usable.
        } else {
            if (!apiKey.matches("[!-~]+")) throw new IllegalArgumentException("Invalid API key.");
            encrypt(edit, "key", apiKey, config.url);
        }
        String trimmed = headers == null ? "" : headers.trim();
        if (trimmed.isEmpty()) {
            edit.remove("headers").remove("headers_iv");
        } else {
            encrypt(edit, "headers", trimmed, config.url);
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
            GatewayConfig config = new GatewayConfig(url(), models(), headers());
            config.apply(env, decrypt("key", config.url), session());
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            Log.w("ModelGateway", "Cannot open gateway settings. Re-enter the API key in Models.");
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(app,
                    "Custom models unavailable. Using built-in models. Re-enter your API key in Settings → Models.",
                    Toast.LENGTH_LONG).show());
        }
    }
}
