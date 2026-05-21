package com.cosxai.legalcase.client.storage.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Response containing a pre-signed URL for file access
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PresignedUrlResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * The pre-signed URL for file access
     */
    private String url;

    /**
     * The expiration time of the URL in seconds
     */
    private Long expiresIn;

    /**
     * The file ID this URL is for
     */
    private String fileId;

}