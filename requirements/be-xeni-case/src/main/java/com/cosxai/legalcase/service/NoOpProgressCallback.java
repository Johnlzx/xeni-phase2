package com.cosxai.legalcase.service;

import java.util.Map;

/**
 * No-operation implementation of ProgressCallback for safe usage without null checks This
 * eliminates the need for hasProgressCallback() checks throughout the codebase
 */
public class NoOpProgressCallback implements ProgressCallback {

    public static final NoOpProgressCallback INSTANCE = new NoOpProgressCallback();

    private NoOpProgressCallback() {
        // Singleton pattern - prevent external instantiation
    }

    @Override
    public void onProgress(String progressType, String documentId, String caseId, String message,
            Map<String, Object> data) {
        // No-op: do nothing
    }

    @Override
    public void onStarted(String documentId, String caseId, String message) {
        // No-op: do nothing
    }

    @Override
    public void onCompleted(String documentId, String caseId, String message, Map<String, Object> data) {
        // No-op: do nothing
    }

    @Override
    public void onError(String documentId, String caseId, String message, String error) {
        // No-op: do nothing
    }

    @Override
    public void onStepProgress(String documentId, String stepName, String status, String message,
            Map<String, Object> data) {
        // No-op: do nothing
    }

    @Override
    public void onEventProgress(String eventName, Map<String, Object> eventData) {
        // No-op: do nothing
    }

}