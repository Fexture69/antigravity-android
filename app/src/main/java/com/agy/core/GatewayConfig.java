package com.agy.core;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Non-secret settings for the language server's OpenAI Chat Completions gateway. */
public final class GatewayConfig {
    public final String url;
    public final String models;

    public GatewayConfig(String baseUrl, String modelIds) {
        String base = baseUrl.trim().replaceFirst("/+$", "");
        URI uri;
        try {
            uri = new URI(base);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Enter a valid API base URL.");
        }
        String host = uri.getHost();
        boolean local = "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
                || "[::1]".equals(host) || "::1".equals(host);
        if (host == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                || uri.getRawFragment() != null || uri.getPort() > 65535 || uri.getPort() == 0
                || !("https".equals(uri.getScheme()) || (local && "http".equals(uri.getScheme())))) {
            throw new IllegalArgumentException("Use an HTTPS base URL without credentials, query or fragment. HTTP is allowed on localhost.");
        }
        if (base.endsWith("/chat/completions") || base.endsWith("/models")) {
            throw new IllegalArgumentException("Enter the API base URL, for example https://api.openai.com/v1.");
        }
        url = base;
        Set<String> ids = new LinkedHashSet<>();
        for (String item : modelIds.split("[,\r\n]")) {
            String id = item.trim();
            if (id.isEmpty()) continue;
            if (id.matches(".*[\\s\\p{Cntrl}].*")) {
                throw new IllegalArgumentException("Separate model IDs with commas or new lines.");
            }
            ids.add(id);
        }
        StringBuilder list = new StringBuilder();
        for (String id : ids) {
            if (list.length() > 0) list.append(',');
            list.append(id);
        }
        models = list.toString();
    }

    void apply(Map<String, String> env, String apiKey) {
        env.put("AGY_LLM_GATEWAY_URL", url);
        env.put("AGY_LLM_GATEWAY_WIRE_PROTOCOL", "openai");
        env.put("AGY_LLM_GATEWAY_API_KEY", apiKey);
        if (models.isEmpty()) env.remove("AGY_LLM_GATEWAY_MODELS");
        else env.put("AGY_LLM_GATEWAY_MODELS", models);
    }
}
