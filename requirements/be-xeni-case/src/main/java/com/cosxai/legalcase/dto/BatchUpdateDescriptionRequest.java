package com.cosxai.legalcase.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request DTO for batch updating document descriptions
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchUpdateDescriptionRequest {

    /**
     * Map of document ID to new description
     */
    @NotNull(message = "Documents map cannot be null")
    @NotEmpty(message = "Documents map cannot be empty")
    private Map<String, String> documents;

    /**
     * Reason for updating descriptions
     */
    @Size(max = 500, message = "Update reason cannot exceed 500 characters")
    private String updateReason;

    /**
     * User who initiated the update
     */
    @Size(max = 100, message = "Updated by cannot exceed 100 characters")
    private String updatedBy;

}