package com.cosxai.legalcase.dto.documentpage;

import com.cosxai.legalcase.domain.DocumentType.DocumentCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for merging document pages into a consolidated PDF.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to merge document pages in a group into a consolidated PDF")
public class MergeGroupRequest {

    @Schema(description = "Override document category for the merged PDF filename. "
            + "If not provided, uses the group's effective category.", example = "FINANCIAL")
    private DocumentCategory confirmedCategory;

    @Schema(description = "Whether to mark the group as evidence-only after merge. "
            + "Evidence groups skip OCR/validation processing.", example = "false")
    private Boolean isEvidence;

}