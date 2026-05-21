package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.ConversationStreamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/cases/{caseId}/conversation")
@RequiredArgsConstructor
@Tag(name = "Conversation", description = "Streaming endpoints for conversation interactions")
public class ConversationStreamController {

    private final ConversationStreamService conversationStreamService;

    @PostMapping(value = "/messages/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE + "; charset=utf-8")
    @Operation(summary = "Stream conversation response",
            description = "Provides real-time streaming AI conversation with typing effect using POST for message data")
    @ApiResponses({ @ApiResponse(responseCode = "200", description = "Stream established successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request parameters"),
            @ApiResponse(responseCode = "404", description = "Case not found") })
    public Flux<String> streamConversationResponse(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Streaming conversation request",
                    required = true) @RequestBody @Valid StreamConversationRequest request) {
        return conversationStreamService.streamConversationResponse(caseId, request);
    }

}
