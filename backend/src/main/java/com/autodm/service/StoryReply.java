package com.autodm.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

// Namespace non-numeric message IDs in the existing account/comment uniqueness keys.
final class StoryReply {
    private StoryReply() {}

    static String key(String mid) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(mid.getBytes(StandardCharsets.UTF_8));
            return "story:" + HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static boolean isStory(String key) {
        return key != null && key.matches("story:[0-9a-f]{64}");
    }
}
