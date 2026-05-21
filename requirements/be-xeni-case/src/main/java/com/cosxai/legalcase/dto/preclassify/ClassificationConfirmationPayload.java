package com.cosxai.legalcase.dto.preclassify;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Payload for confirming document classifications and triggering processing. Sent with
 * type: "confirm_and_process" stream requests.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Payload for confirming document classifications")
public class ClassificationConfirmationPayload {

    /**
     * List of group confirmations with user decisions
     */
    @Schema(description = "User confirmations for each document group")
    private List<GroupConfirmation> groups;

}
