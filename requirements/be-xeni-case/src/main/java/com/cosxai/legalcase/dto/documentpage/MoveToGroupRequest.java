package com.cosxai.legalcase.dto.documentpage;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for moving a document to a different group.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MoveToGroupRequest {

    /**
     * Target group ID to move the document to
     */
    @NotBlank(message = "Target group ID is required")
    private String targetGroupId;

}
