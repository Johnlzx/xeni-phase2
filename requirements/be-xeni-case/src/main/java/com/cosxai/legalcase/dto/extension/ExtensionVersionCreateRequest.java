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
public class ExtensionVersionCreateRequest {

    private String version;

    @JsonProperty("release_notes")
    private String releaseNotes;

    @JsonProperty("commit_sha")
    private String commitSha;

    private ExtensionVersionStatus status;

    private Map<String, Object> metadata;

    @JsonProperty("published_at")
    private Timestamp publishedAt;

}
