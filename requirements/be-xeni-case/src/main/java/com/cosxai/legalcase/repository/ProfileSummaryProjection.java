package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.Profile.ProfileStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Lightweight projection for Profile entity that excludes large JSONB fields
 * (profile_data, profile_dummy_data) to avoid out-of-memory errors when querying profiles
 * with large data.
 */
public interface ProfileSummaryProjection {

    String getId();

    String getProfileName();

    ProfileStatus getStatus();

    Integer getCompletionPercentage();

    String getSchemaVersion();

    String getLastUpdatedFromDocument();

    LocalDateTime getLastConsolidationAt();

    BigDecimal getDataQualityScore();

    Integer getTotalValidationIssues();

    Integer getCriticalValidationIssues();

    Integer getFieldsPopulated();

    Integer getFieldsRemainingEmpty();

    String getWorkspaceId();

    LocalDateTime getCreatedAt();

    LocalDateTime getUpdatedAt();

}
