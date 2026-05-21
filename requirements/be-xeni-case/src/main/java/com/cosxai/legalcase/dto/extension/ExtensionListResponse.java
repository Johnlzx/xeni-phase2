package com.cosxai.legalcase.dto.extension;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
public class ExtensionListResponse {

    private Integer total;

    private Integer page;

    @JsonProperty("page_size")
    private Integer pageSize;

    private List<ExtensionSummary> items = new ArrayList<>();

}
