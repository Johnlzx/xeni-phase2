package com.cosxai.legalcase.dto.extension;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ExtensionDetail extends ExtensionSummary {

    private Map<String, Object> metadata;

    @JsonProperty("versions")
    private List<ExtensionVersionResponse> versions = new ArrayList<>();

}
