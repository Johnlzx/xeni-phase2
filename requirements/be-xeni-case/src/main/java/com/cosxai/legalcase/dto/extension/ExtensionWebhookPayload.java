package com.cosxai.legalcase.dto.extension;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ExtensionWebhookPayload {

    @JsonProperty("extension_type")
    private String extensionType;

    @JsonProperty("extension_name")
    private String extensionName;

    private String description;

    private String version;

    @JsonProperty("release_notes")
    private String releaseNotes;

    private Map<String, Object> metadata;

    @JsonProperty("published_at")
    private Timestamp publishedAt;

    @JsonProperty("auto_activate")
    private Boolean autoActivate;

    @JsonProperty("raw_payload")
    private Map<String, Object> rawPayload;

    @JsonProperty("commit_sha")
    private String commitSha;

}
