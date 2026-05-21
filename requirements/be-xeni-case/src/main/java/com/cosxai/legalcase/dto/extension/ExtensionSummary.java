package com.cosxai.legalcase.dto.extension;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.sql.Timestamp;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExtensionSummary {

    @JsonProperty("extension_id")
    private String extensionId;

    private String name;

    @JsonProperty("extension_type")
    private String extensionType;

    private String description;

    @JsonProperty("is_active")
    private Boolean active;

    @JsonProperty("created_at")
    private Timestamp createdAt;

    @JsonProperty("updated_at")
    private Timestamp updatedAt;

    @JsonProperty("current_version")
    private String currentVersion;

}
