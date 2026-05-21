package com.cosxai.legalcase.dto.extension;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ExtensionUpdateRequest {

    private String name;

    @JsonProperty("extension_type")
    private String extensionType;

    private String description;

    private Map<String, Object> metadata;

    @JsonProperty("is_active")
    private Boolean active;

}
