package com.cosxai.legalcase.service.ai.exception;

/**
 * Exception thrown when AI execution fails.
 *
 * @author COSX AI Team
 * @since 2.1.0
 */
public class AIExecutionException extends RuntimeException {

    public AIExecutionException(String message) {
        super(message);
    }

    public AIExecutionException(String message, Throwable cause) {
        super(message, cause);
    }

}
