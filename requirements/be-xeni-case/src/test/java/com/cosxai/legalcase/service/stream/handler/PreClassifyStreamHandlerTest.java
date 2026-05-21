package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyWorkflow;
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
class PreClassifyStreamHandlerTest {

    @Mock
    private PreClassifyWorkflow workflow;

    @Mock
    private FluxSink<String> sink;

    private PreClassifyStreamHandler handler;

    @BeforeEach
    void setUp() {
        handler = new PreClassifyStreamHandler(workflow);
    }

    @Test
    @DisplayName("should support PRE_CLASSIFY message type")
    void shouldSupportPreClassifyMessageType() {
        assertThat(handler.supports(ConversationMessageType.PRE_CLASSIFY.getValue())).isTrue();
        assertThat(handler.supports("pre_classify")).isTrue();
        assertThat(handler.supports("PRE_CLASSIFY")).isTrue();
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
