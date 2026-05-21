package com.cosxai.legalcase.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Enum defining all valid conversation message types for streaming endpoints. Used for
 * type-safe message handling and complete Swagger documentation.
 */
@Schema(description = "Type of conversation message that determines the processing workflow")
public enum ConversationMessageType {

    @Schema(description = "General conversation message for Q&A interactions")
    GENERAL("general"),

    @Schema(description = "File processing request - triggers document upload and OCR workflow")
    FILE_PROCESSING("file_processing"),

    @Schema(description = "Email draft creation - generates professional email drafts")
    EMAIL_DRAFT("email_draft"),

    @Schema(description = "Documents summary request - generates summary of uploaded documents")
    DOCUMENTS_SUMMARY("documents_summary"),

    @Schema(description = "Auto-fill request - triggers automated form filling workflow")
    AUTO_FILL("auto_fill"),

    @Schema(description = "Case creation request - creates new legal case")
    CASE_CREATION("case_creation"),

    @Schema(description = "Pre-classification request - triggers document type classification")
    PRE_CLASSIFY("pre_classify"),

    @Schema(description = "Confirm and process - confirms classification and starts full processing")
    CONFIRM_AND_PROCESS("confirm_and_process"),

    @Schema(description = "Field correction request - corrects specific field values")
    FIELD_CORRECTION("field_correction"),

    @Schema(description = "Checklist generation - generates sections, matches documents, runs OCR")
    CHECKLIST("checklist"),

    @Schema(description = "Checklist reanalyze - re-processes documents for a specific section")
    CHECKLIST_REANALYZE("checklist_reanalyze");

    private final String value;

    ConversationMessageType(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    /**
     * Parse string value to enum, with fallback to GENERAL for unknown types. Used by
     * Jackson for JSON deserialization (e.g., "file_processing" -> FILE_PROCESSING).
     */
    @JsonCreator
    public static ConversationMessageType fromValue(String value) {
        if (value == null) {
            return GENERAL;
        }
        for (ConversationMessageType type : values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return type;
            }
        }
        return GENERAL;
    }

    @Override
    public String toString() {
        return value;
    }

}
