package com.cosxai.legalcase.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProcessingError {

    private String code;

    private String message;

    private String details;

    public ProcessingError(String code) {
        this.code = code;
    }

    public ProcessingError(String code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * Get error code for API compatibility
     * @return the error code
     */
    public String getErrorCode() {
        return this.code;
    }

}