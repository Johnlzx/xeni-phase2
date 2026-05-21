package com.cosxai.legalcase.enums;

/**
 * Resolution methods for issue resolution workflow Defines how validation issues can be
 * resolved
 */
public enum ResolutionMethod {

    /**
     * Field correction through chat interface Directly modifies document.metadata_json
     * field values
     */
    FIELD_CORRECTION("field_correction", "Chat-based field correction"),

    /**
     * File reprocessing by uploading new file Re-runs OCR and validation with type
     * consistency check
     */
    FILE_PROCESSING("file_processing", "File reprocessing"),

    /**
     * Manual resolution by marking as valid Administrative override of validation issues
     */
    MANUAL_RESOLUTION("manual_resolution", "Manual override"),

    /**
     * Issue ignored by user User acknowledges the issue but chooses to ignore it Issue is
     * marked as resolved to allow processing to continue
     */
    IGNORED("ignored", "User ignored the issue");

    private final String code;

    private final String description;

    ResolutionMethod(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    /**
     * Get resolution method by code
     */
    public static ResolutionMethod fromCode(String code) {
        for (ResolutionMethod method : values()) {
            if (method.code.equals(code)) {
                return method;
            }
        }
        throw new IllegalArgumentException("Unknown resolution method code: " + code);
    }

}