package com.cosxai.legalcase.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Response DTO for case document synchronization status Used by desktop sync app to
 * determine if documents need to be synced
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Case document synchronization status")
public class CaseSyncStatusResponse {

    @Schema(description = "Case ID", example = "case-123-uuid")
    private String caseId;

    @Schema(description = "Document version number, increments when documents change", example = "15")
    private Long documentsVersion;

    @Schema(description = "Timestamp of last document modification", example = "2025-10-31T10:30:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime documentsLastModifiedAt;

    @Schema(description = "Total number of documents in the case", example = "8")
    private Integer totalDocuments;

    @Schema(description = "Case reference number", example = "CLIENT-2025-001")
    private String refNo;

}
