package com.cosxai.legalcase.service.ai.util;

import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * Utility class for extracting typed values from model configuration maps. Provides safe
 * type conversion with fallback to default values.
 *
 * @author COSX AI Team
 * @since 2.0.0
 */
@Slf4j
public class ConfigUtils {

    private ConfigUtils() {
        // Utility class
    }

    /**
     * Extract integer value from config with fallback
     * @param config Config map
     * @param key Config key
     * @param defaultValue Default value if key not found or invalid
     * @return Integer value
     */
    public static int getInt(Map<String, Object> config, String key, int defaultValue) {
        if (config == null || !config.containsKey(key)) {
            return defaultValue;
        }

        Object value = config.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }

        try {
            return Integer.parseInt(value.toString());
        }
        catch (NumberFormatException e) {
            log.warn("Invalid integer value for {}: {}, using default: {}", key, value, defaultValue);
            return defaultValue;
        }
    }

    /**
     * Extract double value from config with fallback
     * @param config Config map
     * @param key Config key
     * @param defaultValue Default value if key not found or invalid
     * @return Double value
     */
    public static double getDouble(Map<String, Object> config, String key, double defaultValue) {
        if (config == null || !config.containsKey(key)) {
            return defaultValue;
        }

        Object value = config.get(key);
        if (value instanceof Number number) {
            return number.doubleValue();
        }

        try {
            return Double.parseDouble(value.toString());
        }
        catch (NumberFormatException e) {
            log.warn("Invalid double value for {}: {}, using default: {}", key, value, defaultValue);
            return defaultValue;
        }
    }

    /**
     * Extract string value from config with fallback
     * @param config Config map
     * @param key Config key
     * @param defaultValue Default value if key not found or null
     * @return String value
     */
    public static String getString(Map<String, Object> config, String key, String defaultValue) {
        if (config == null || !config.containsKey(key)) {
            return defaultValue;
        }

        Object value = config.get(key);
        if (value == null) {
            return defaultValue;
        }

        return value.toString();
    }

    /**
     * Extract boolean value from config with fallback
     * @param config Config map
     * @param key Config key
     * @param defaultValue Default value if key not found
     * @return Boolean value
     */
    public static boolean getBoolean(Map<String, Object> config, String key, boolean defaultValue) {
        if (config == null || !config.containsKey(key)) {
            return defaultValue;
        }

        Object value = config.get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }

        return Boolean.parseBoolean(value.toString());
    }

}
