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
 * Request DTO for renaming a document group's display name.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to rename the display name of a document group")
public class RenameGroupDisplayNameRequest {

    @Schema(description = "New display name for the group. Must end with .pdf (case-insensitive), "
            + "use letters, numbers, underscores, hyphens, and spaces. Does not affect classification or grouping logic.",
            example = "Personal Bank Statements.pdf", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "Display name is required")
    @Size(max = FilenameConstants.MAX_FILENAME_LENGTH, message = "Display name must not exceed 255 characters")
    @Pattern(regexp = FilenameConstants.MERGED_FILENAME_REGEX, message = FilenameConstants.MERGED_FILENAME_MESSAGE)
    private String displayName;

}
