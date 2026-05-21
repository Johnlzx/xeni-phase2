package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;

/**
 * Hash utility class for generating content hashes Provides centralized hash generation
 * methods to avoid code duplication
 */
@Slf4j
public class HashUtils {

    private HashUtils() {
        // Utility class - prevent instantiation
    }

    /**
     * Generate MD5 hash for content to enable cache matching and file identification
     * @param content The content to hash (can be null or empty)
     * @return MD5 hash as hex string, empty string if content is null/empty, or hashCode
     * as fallback if MD5 fails
     */
    public static String generateContentHash(String content) {
        if (content == null || content.isEmpty()) {
            return "";
        }

        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] hash = md.digest(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));

            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        }
        catch (Exception e) {
            log.warn("Error generating content hash: {}", e.getMessage());
            return String.valueOf(content.hashCode());
        }
    }

    /**
     * Generate SHA-256 hash for enhanced security (optional alternative)
     * @param content The content to hash
     * @return SHA-256 hash as hex string
     */
    public static String generateSha256Hash(String content) {
        if (content == null || content.isEmpty()) {
            return "";
        }

        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));

            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        }
        catch (Exception e) {
            log.warn("Error generating SHA-256 hash: {}", e.getMessage());
            return String.valueOf(content.hashCode());
        }
    }

}