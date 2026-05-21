package com.cosxai.legalcase.client.storage.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Information about a single part of a split PDF.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PdfPartInfo {

    /**
     * Part number (1-indexed).
     */
    private int partNumber;

    /**
     * Start page of this part (1-indexed, inclusive).
     */
    private int startPage;

    /**
     * End page of this part (1-indexed, inclusive).
     */
    private int endPage;

    /**
     * Estimated size of this part in bytes.
     */
    private long estimatedSize;

}
