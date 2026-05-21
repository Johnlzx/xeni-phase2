package com.cosxai.legalcase.dto.documentpage;

import com.cosxai.legalcase.util.FilenameConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request DTO for multi-select combine operation. Creates a NEW document group containing
 * pages from multiple source groups. Original source groups remain unchanged.
 *
 * <p>
 * Note: "Combine" is used to distinguish from "Merge" which refers to merging pages
 * within a single group into a consolidated PDF.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to combine pages from multiple groups into a new group")
public class MultiSelectCombineRequest {

    @NotEmpty(message = "Source group IDs cannot be empty")
    @Schema(description = "List of source group IDs to combine pages from",
            example = "[\"group-uuid-1\", \"group-uuid-2\"]", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> sourceGroupIds;

    @Schema(description = "Optional custom name for the combined group. "
            + "If not provided, a name will be generated from the source groups. "
            + "Must end with .pdf (case-insensitive), use letters, numbers, underscores, hyphens, and spaces.",
            example = "Combined Financial Documents.pdf")
    @Size(max = FilenameConstants.MAX_FILENAME_LENGTH, message = "Name must not exceed 255 characters")
    @Pattern(regexp = FilenameConstants.MERGED_FILENAME_REGEX, message = FilenameConstants.MERGED_FILENAME_MESSAGE)
    private String name;

}
