package com.cosxai.legalcase.service.ai.exception;

import lombok.Getter;

/**
 * Exception thrown when JSON validation fails but we want to preserve the raw response.
 *
 * @author COSX AI Team
 * @since 2.1.0
 */
@Getter
public class JsonValidationException extends RuntimeException {

    private final String rawResponse;

    public JsonValidationException(String message, String rawResponse) {
        super(message);
        this.rawResponse = rawResponse;
    }

    public JsonValidationException(String message, String rawResponse, Throwable cause) {
        super(message, cause);
        this.rawResponse = rawResponse;
    }

}
