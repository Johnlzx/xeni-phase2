package com.cosxai.legalcase.dto.preclassify;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response DTO for pre-classification results. Sent as SSE event data after
 * classification completes.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Pre-classification response with document groups and unclassified documents")
public class PreClassifyResponse {

    /**
     * Classified document groups with suggestions
     */
    @Schema(description = "Document groups with classification suggestions")
    private List<DocumentGroupResponse> groups;

    /**
     * Documents that could not be classified
     */
    @Schema(description = "Documents that could not be classified")
    private List<UnclassifiedDocumentResponse> unclassified;

    /**
     * Total number of documents analyzed
     */
    @Schema(description = "Total documents analyzed", example = "13")
    private int totalDocuments;

    /**
     * Number of documents successfully classified
     */
    @Schema(description = "Number of classified documents", example = "12")
    private int classifiedCount;

    /**
     * Number of unclassified documents
     */
    @Schema(description = "Number of unclassified documents", example = "1")
    private int unclassifiedCount;

}
