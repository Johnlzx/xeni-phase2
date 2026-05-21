package com.cosxai.legalcase.dto.extension;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Mirror of the Python ExtensionVersionStatusEnum so JSON values stay consistent.
 */
public enum ExtensionVersionStatus {

    DRAFT("draft"), TESTING("testing"), RELEASED("released"), DEPRECATED("deprecated");

    private final String value;

    ExtensionVersionStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static ExtensionVersionStatus fromValue(String value) {
        for (ExtensionVersionStatus status : values()) {
            if (status.value.equalsIgnoreCase(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown extension version status: " + value);
    }

}
