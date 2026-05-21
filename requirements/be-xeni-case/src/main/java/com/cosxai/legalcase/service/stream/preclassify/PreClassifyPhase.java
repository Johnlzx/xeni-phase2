package com.cosxai.legalcase.service.stream.preclassify;

import lombok.Getter;

@Getter
public enum PreClassifyPhase {

    INIT("Initializing", 0), EXTRACTION("Extracting pages", 20), CLASSIFICATION("Classifying pages", 60),
    GROUPING("Grouping pages", 90), FINALIZE("Completing", 100);

    private final String displayName;

    private final int progressWeight;

    PreClassifyPhase(String displayName, int progressWeight) {
        this.displayName = displayName;
        this.progressWeight = progressWeight;
    }

}
