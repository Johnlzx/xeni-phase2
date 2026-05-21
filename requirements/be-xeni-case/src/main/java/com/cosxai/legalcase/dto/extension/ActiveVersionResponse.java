package com.cosxai.legalcase.dto.extension;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ActiveVersionResponse {

    @JsonProperty("extension_id")
    private String extensionId;

    @JsonProperty("extension_name")
    private String extensionName;

    private ExtensionVersionResponse version;

}
