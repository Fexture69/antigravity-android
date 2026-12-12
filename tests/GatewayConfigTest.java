package com.agy.core;

import java.util.HashMap;
import java.util.Map;

/** Host-side contract checks. Run with java -ea. */
public final class GatewayConfigTest {
    private static void reject(String url, String ids) {
        reject(url, ids, "");
    }

    private static void reject(String url, String ids, String headers) {
        try {
            new GatewayConfig(url, ids, headers);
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
        assert !env.containsKey("AGY_LLM_GATEWAY_HEADERS");

        new GatewayConfig("http://127.0.0.1:11434/v1", "").apply(env, "local");
        assert !env.containsKey("AGY_LLM_GATEWAY_MODELS");
        assert "local".equals(env.get("AGY_LLM_GATEWAY_API_KEY"));

        // Custom headers reach the core in its documented "Name: value" format.
        Map<String, String> withHeaders = new HashMap<>();
        new GatewayConfig("https://example.org/v1", "", "X-Cost-Center: Core-Engineering,\nX-Trace: on")
                .apply(withHeaders, "k", "session-1");
        assert "X-Cost-Center: Core-Engineering\nX-Trace: on".equals(withHeaders.get("AGY_LLM_GATEWAY_HEADERS"));
        assert !withHeaders.get("AGY_LLM_GATEWAY_HEADERS").contains("x-opencode-session");

        // OpenCode hosts get a stable session header; other hosts do not.
        Map<String, String> openCode = new HashMap<>();
        new GatewayConfig("https://opencode.ai/zen/v1", "", "").apply(openCode, "k", "session-1");
        assert "x-opencode-session: session-1".equals(openCode.get("AGY_LLM_GATEWAY_HEADERS"));

        Map<String, String> openCodeSub = new HashMap<>();
        new GatewayConfig("https://api.opencode.ai/v1", "", "").apply(openCodeSub, "k", "session-2");
        assert openCodeSub.get("AGY_LLM_GATEWAY_HEADERS").contains("x-opencode-session: session-2");

        // A user-supplied session header wins over the generated one.
        Map<String, String> explicit = new HashMap<>();
        new GatewayConfig("https://opencode.ai/v1", "", "x-opencode-session: mine").apply(explicit, "k", "generated");
        assert "x-opencode-session: mine".equals(explicit.get("AGY_LLM_GATEWAY_HEADERS"));

        // Clearing the settings must clear previously exported headers.
        withHeaders.put("AGY_LLM_GATEWAY_HEADERS", "stale");
        new GatewayConfig("https://example.org/v1", "").apply(withHeaders, "k");
        assert !withHeaders.containsKey("AGY_LLM_GATEWAY_HEADERS");

        reject("https://example.org/v1", "", "no-colon-here");
        reject("https://example.org/v1", "", "Bad Name: value");
        reject("https://example.org/v1", "", ": empty-name");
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
