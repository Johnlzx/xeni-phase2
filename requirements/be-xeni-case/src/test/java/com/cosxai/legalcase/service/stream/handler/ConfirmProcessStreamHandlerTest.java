package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.stream.confirmprocess.ConfirmProcessWorkflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ConfirmProcessStreamHandlerTest {

    @Mock
    private ConfirmProcessWorkflow workflow;

    @Mock
    private FluxSink<String> sink;

    private ConfirmProcessStreamHandler handler;

    @BeforeEach
    void setUp() {
        handler = new ConfirmProcessStreamHandler(workflow);
    }

    @Test
    @DisplayName("should support CONFIRM_AND_PROCESS message type")
    void shouldSupportConfirmAndProcessMessageType() {
        assertThat(handler.supports(ConversationMessageType.CONFIRM_AND_PROCESS.getValue())).isTrue();
        assertThat(handler.supports("confirm_and_process")).isTrue();
        assertThat(handler.supports("CONFIRM_AND_PROCESS")).isTrue();
        assertThat(handler.supports("other")).isFalse();
    }

    @Test
    @DisplayName("should delegate to workflow handler")
    void shouldDelegateToWorkflowHandler() {
        StreamConversationRequest request = new StreamConversationRequest();
        handler.handle(sink, "case-123", request);
        verify(workflow).handle(sink, "case-123", request);
    }

}
