package com.ainews.crawler.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
public class GoogleNewsUrlDecoder {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.0.0 Safari/537.36";
    private static final int TIMEOUT_MS = 15_000;
    private static final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Decodes a Google News URL to its original source URL.
     * If decoding fails, returns the original URL.
     */
    public static String decodeUrl(String sourceUrl) {
        if (sourceUrl == null || !sourceUrl.contains("news.google.com")) {
            return sourceUrl;
        }

        try {
            String base64Str = getBase64Str(sourceUrl);
            if (base64Str == null || base64Str.isBlank()) {
                return sourceUrl;
            }

            DecodingParams params = getDecodingParams(base64Str);
            if (params == null) {
                return sourceUrl;
            }

            String decoded = performDecode(params.signature, params.timestamp, params.base64Str);
            if (decoded != null && !decoded.isBlank()) {
                return decoded;
            }
        } catch (Exception e) {
            log.warn("Failed to decode Google News URL: {}, error: {}", sourceUrl, e.getMessage());
        }

        return sourceUrl;
    }

    private static String getBase64Str(String sourceUrl) {
        try {
            URI uri = new URI(sourceUrl);
            String host = uri.getHost();
            if (host != null && host.equals("news.google.com")) {
                String path = uri.getPath();
                if (path != null) {
                    String[] segments = path.split("/");
                    if (segments.length >= 2) {
                        String secondToLast = segments[segments.length - 2];
                        if ("articles".equals(secondToLast) || "read".equals(secondToLast)) {
                            return segments[segments.length - 1];
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Error parsing URL base64 segment: {}", e.getMessage());
        }
        return null;
    }

    private static class DecodingParams {
        String signature;
        String timestamp;
        String base64Str;

        DecodingParams(String signature, String timestamp, String base64Str) {
            this.signature = signature;
            this.timestamp = timestamp;
            this.base64Str = base64Str;
        }
    }

    private static DecodingParams getDecodingParams(String base64Str) {
        // Try the first URL format
        try {
            String url = "https://news.google.com/articles/" + base64Str;
            Document doc = Jsoup.connect(url)
                    .userAgent(USER_AGENT)
                    .timeout(TIMEOUT_MS)
                    .get();

            Element dataElement = doc.selectFirst("c-wiz > div[jscontroller]");
            if (dataElement != null) {
                String signature = dataElement.attr("data-n-a-sg");
                String timestamp = dataElement.attr("data-n-a-ts");
                if (signature != null && !signature.isBlank() && timestamp != null && !timestamp.isBlank()) {
                    return new DecodingParams(signature, timestamp, base64Str);
                }
            }
        } catch (Exception e) {
            log.debug("Failed to get decoding params from articles endpoint, trying RSS fallback: {}", e.getMessage());
        }

        // Fallback to RSS URL format
        try {
            String url = "https://news.google.com/rss/articles/" + base64Str;
            Document doc = Jsoup.connect(url)
                    .userAgent(USER_AGENT)
                    .timeout(TIMEOUT_MS)
                    .get();

            Element dataElement = doc.selectFirst("c-wiz > div[jscontroller]");
            if (dataElement != null) {
                String signature = dataElement.attr("data-n-a-sg");
                String timestamp = dataElement.attr("data-n-a-ts");
                if (signature != null && !signature.isBlank() && timestamp != null && !timestamp.isBlank()) {
                    return new DecodingParams(signature, timestamp, base64Str);
                }
            }
        } catch (Exception e) {
            log.warn("Failed to get decoding params from both Google News endpoints for {}: {}", base64Str, e.getMessage());
        }

        return null;
    }

    private static String performDecode(String signature, String timestamp, String base64Str) {
        try {
            String apiUrl = "https://news.google.com/_/DotsSplashUi/data/batchexecute";
            String innerPayload = "[\"garturlreq\",[[\"X\",\"X\",[\"X\",\"X\"],null,null,1,1,\"US:en\",null,1,null,null,null,null,null,0,1],\"X\",\"X\",1,[1,1,1],1,1,null,0,0,null,0],\""
                    + base64Str + "\"," + timestamp + ",\"" + signature + "\"]";
            String payloadJson = "[[[\"Fbv4je\",\"" + innerPayload.replace("\"", "\\\"") + "\"]]]";

            Connection.Response response = Jsoup.connect(apiUrl)
                    .method(Connection.Method.POST)
                    .header("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
                    .userAgent(USER_AGENT)
                    .timeout(TIMEOUT_MS)
                    .requestBody("f.req=" + URLEncoder.encode(payloadJson, StandardCharsets.UTF_8))
                    .ignoreContentType(true)
                    .execute();

            String responseText = response.body();
            String[] parts = responseText.split("\n\n");
            if (parts.length >= 2) {
                JsonNode rootNode = objectMapper.readTree(parts[1]);
                if (rootNode.isArray() && rootNode.size() > 0) {
                    JsonNode firstElement = rootNode.get(0);
                    if (firstElement.isArray() && firstElement.size() >= 3) {
                        String innerJsonStr = firstElement.get(2).asText();
                        JsonNode innerNode = objectMapper.readTree(innerJsonStr);
                        if (innerNode.isArray() && innerNode.size() >= 2) {
                            return innerNode.get(1).asText();
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Error during batchexecute call: {}", e.getMessage());
        }
        return null;
    }
}
