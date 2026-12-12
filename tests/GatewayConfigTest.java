package com.agy.core;

import java.util.HashMap;
import java.util.Map;

/** Host-side contract checks. Run with java -ea. */
public final class GatewayConfigTest {
    private static void reject(String url, String ids) {
        try {
            new GatewayConfig(url, ids);
            throw new AssertionError("Unexpectedly accepted " + url + " with models " + ids);
        } catch (IllegalArgumentException expected) {
            // Invalid user input.
        }
    }

    public static void main(String[] args) {
        Map<String, String> env = new HashMap<>();
        GatewayConfig gateway = new GatewayConfig(" https://example.org/api/v1/ ",
                " vendor/a, vendor/b:free\r\nvendor/a\n, ");
        gateway.apply(env, "test-key");
        assert "https://example.org/api/v1".equals(env.get("AGY_LLM_GATEWAY_URL"));
        assert "openai".equals(env.get("AGY_LLM_GATEWAY_WIRE_PROTOCOL"));
        assert "test-key".equals(env.get("AGY_LLM_GATEWAY_API_KEY"));
        assert "vendor/a,vendor/b:free".equals(env.get("AGY_LLM_GATEWAY_MODELS"));

        new GatewayConfig("http://127.0.0.1:11434/v1", "").apply(env, "local");
        assert !env.containsKey("AGY_LLM_GATEWAY_MODELS");
        assert "local".equals(env.get("AGY_LLM_GATEWAY_API_KEY"));
        reject("http://localhost.example.org/v1", "");
        reject("http://127.0.0.1@other.example/v1", "");
        reject("https://user:password@example.org/v1", "");
        reject("https://example.org/v1?token=secret", "");
        reject("https://example.org/v1#section", "");
        reject("https://example.org:99999/v1", "");
        reject("https://example.org/v1/chat/completions/", "");
        reject("https://example.org/v1/models", "");
        reject("https://example.org/v1", "first second");
        reject("file:///local", "");
        reject("", "");
    }
}
