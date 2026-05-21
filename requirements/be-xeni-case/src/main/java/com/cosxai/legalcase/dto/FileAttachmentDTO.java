package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO for file attachment information
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FileAttachmentDTO {

    private String id;

    private String name;

    private String type;

    private Long size;

    private LocalDateTime uploadedAt;

    private String status;

    private String contentBase64; // For storing file content if needed

    private String extractedText; // Extracted text content from documents

    private String url; // For file access URL if stored externally

    /**
     * Zero-based page index within the source document. For multi-page PDFs, each page
     * becomes a separate attachment with its index. For single-page documents or
     * non-paginated files, this is 0. Used for segment-aware classification and chunking.
     */
    private Integer pageIndex;

    // File type categories
    public enum FileType {

        PDF("application/pdf"), WORD_DOC("application/msword"),
        WORD_DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
        EXCEL_XLS("application/vnd.ms-excel"),
        EXCEL_XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"), CSV("text/csv"),
        PNG("image/png"), JPEG("image/jpeg"), JPG("image/jpg"), GIF("image/gif");

        private final String mimeType;

        FileType(String mimeType) {
            this.mimeType = mimeType;
        }

        public String getMimeType() {
            return mimeType;
        }

        public static FileType fromMimeType(String mimeType) {
            for (FileType type : values()) {
                if (type.mimeType.equals(mimeType)) {
                    return type;
                }
            }
            return null;
        }

    }

    // File status
    public enum FileStatus {

        UPLOADING, UPLOADED, PROCESSING, PROCESSED, ERROR

    }

    /**
     * Check if file type is supported
     */
    public boolean isSupported() {
        return FileType.fromMimeType(this.type) != null;
    }

    /**
     * Get file extension from name
     */
    public String getFileExtension() {
        if (name == null || !name.contains(".")) {
            return "";
        }
        return name.substring(name.lastIndexOf(".") + 1).toLowerCase();
    }

    /**
     * Format file size to human readable format
     */
    public String getFormattedSize() {
        if (size == null)
            return "0 Bytes";

        long bytes = size;
        if (bytes == 0)
            return "0 Bytes";

        final String[] units = { "Bytes", "KB", "MB", "GB" };
        int unitIndex = (int) (Math.log(bytes) / Math.log(1024));
        double value = bytes / Math.pow(1024, unitIndex);

        return String.format("%.2f %s", value, units[unitIndex]);
    }

}