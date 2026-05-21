package com.cosxai.legalcase.client.storage.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response containing PDF split information.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PdfSplitInfoResponse {

    /**
     * Original file name.
     */
    private String fileName;

    /**
     * Original file size in bytes.
     */
    private long originalSize;

    /**
     * Total number of pages in the PDF.
     */
    private int totalPages;

    /**
     * Total number of parts after splitting.
     */
    private int totalParts;

    /**
     * Maximum size per part in bytes.
     */
    private long maxSizeBytes;

    /**
     * List of part information.
     */
    private List<PdfPartInfo> parts;

}
