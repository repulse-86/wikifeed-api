package com.example.wikifeed.shared.cache;

import lombok.experimental.UtilityClass;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@UtilityClass
public class CacheKeys {

    public static String poolKey(String lang, String tagKey) {
        return "wikipedia:pool:" + lang + ":" + tagKey;
    }

    public static String stalePoolKey(String lang, String tagKey) {
        return poolKey(lang, tagKey) + ":stale";
    }

    public static String extractKey(String lang, String title) {
        return "wikipedia:extract:" + lang + ":" + sha1(title);
    }

    public static String sessionKey(
        String lang,
        String tagKey,
        String sessionKey
    ) {
        return "wikifeed_" + lang + "_" + tagKey + "_" + sessionKey;
    }

    public static String tagKey(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return "all";
        }
        var sorted = new ArrayList<>(tags);
        Collections.sort(sorted);
        return md5(String.join(",", sorted));
    }

    private static String md5(String input) {
        return digest(input, "MD5");
    }

    private static String sha1(String input) {
        return digest(input, "SHA-1");
    }

    private static String digest(String input, String algorithm) {
        try {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algorithm " + algorithm + " not available", e);
        }
    }
}
