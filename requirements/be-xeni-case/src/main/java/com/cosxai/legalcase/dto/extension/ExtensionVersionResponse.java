package com.cosxai.legalcase.dto.extension;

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
public class ExtensionVersionResponse {

    @JsonProperty("version_id")
    private String versionId;

    @JsonProperty("extension_id")
    private String extensionId;

    private String version;

    @JsonProperty("release_notes")
    private String releaseNotes;

    private ExtensionVersionStatus status;

    @JsonProperty("commit_sha")
    private String commitSha;

    private Map<String, Object> metadata;

    @JsonProperty("created_at")
    private Timestamp createdAt;

    @JsonProperty("published_at")
    private Timestamp publishedAt;

}
