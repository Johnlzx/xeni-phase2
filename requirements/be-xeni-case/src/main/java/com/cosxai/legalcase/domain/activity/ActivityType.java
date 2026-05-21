package com.cosxai.legalcase.domain.activity;

import lombok.Getter;

@Getter
public enum ActivityType {

    START("START", "Workflow started"), PAUSE("PAUSE", "Workflow paused"), RESUME("RESUME", "Workflow resumed"),
    DOWNLOAD_PDF("DOWNLOAD_PDF", "PDF download");

    private final String value;

    private final String description;

    ActivityType(String value, String description) {
        this.value = value;
        this.description = description;
    }

}