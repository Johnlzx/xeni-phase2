package com.cosxai.legalcase.enums;

/**
 * Display status for a checklist section. {@code ANALYZING} is persisted on the entity
 * while OCR processing is in progress; the other values are computed from field
 * completion data.
 */
public enum SectionStatus {

    NOT_STARTED, ANALYZING, IN_PROGRESS, COMPLETE

}
