package com.cosxai.legalcase.dto.documentpage;

import com.cosxai.legalcase.util.FilenameConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for renaming a document group's merged document filename.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to rename the merged document filename for a group")
public class RenameGroupRequest {

    @Schema(description = "New filename for the merged document. Must end with .pdf (case-insensitive), "
            + "use letters, numbers, underscores, hyphens, and spaces, and be at most 255 characters.",
            example = "Bank Statements Jan 2025.pdf", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "Filename is required")
    @Size(max = FilenameConstants.MAX_FILENAME_LENGTH, message = "Filename must not exceed 255 characters")
    @Pattern(regexp = FilenameConstants.MERGED_FILENAME_REGEX, message = FilenameConstants.MERGED_FILENAME_MESSAGE)
    private String filename;

}
