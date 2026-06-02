package com.chatnow.service;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Mirrors the /api/translate handler from server.js.
 * Uses MyMemory free translation API (same as Node.js version).
 */
@Service
public class TranslationService {

    private final RestTemplate restTemplate = new RestTemplate();

    public String translate(String text, String from, String to) {
        if (text == null || text.isBlank() || to == null) return text;
        if (to.equals(from)) return text;

        try {
            String truncated = text.length() > 500 ? text.substring(0, 500) : text;
            String encoded = URLEncoder.encode(truncated, StandardCharsets.UTF_8);
            String langPair = (from != null && !from.isBlank() ? from : "autodetect") + "|" + to;
            String url = "https://api.mymemory.translated.net/get?q=" + encoded + "&langpair=" + langPair;

            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.getForObject(url, Map.class);
            if (response != null && response.containsKey("responseData")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> data = (Map<String, Object>) response.get("responseData");
                Object translated = data.get("translatedText");
                if (translated != null) return translated.toString();
            }
        } catch (Exception e) {
            // fallback: return original text (same as Node.js catch block)
        }
        return text;
    }
}
