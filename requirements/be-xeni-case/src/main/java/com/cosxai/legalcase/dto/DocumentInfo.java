package com.cosxai.legalcase.dto;

import lombok.Getter;

/**
 * Document information for display
 */
@Getter
public class DocumentInfo {

    private final String documentId;

    private final String storageId;

    private final String fileName;

    private final String fileType;

    private final String filePath;

    private final Long fileSize;

    public DocumentInfo(String documentId, String storageId, String fileName, String fileType, String filePath,
            Long fileSize) {
        this.documentId = documentId;
        this.storageId = storageId;
        this.fileName = fileName;
        this.fileType = fileType;
        this.filePath = filePath;
        this.fileSize = fileSize;
    }

}