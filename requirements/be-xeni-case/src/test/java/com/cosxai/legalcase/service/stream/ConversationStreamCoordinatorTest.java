package com.cosxai.legalcase.service.stream;

import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ConversationStreamCoordinator Tests")
class ConversationStreamCoordinatorTest {

    @Mock
    private FluxSink<String> sink;

    @Mock
    private ConversationStreamHandler handler1;

    @Mock
    private ConversationStreamHandler handler2;

    private ConversationStreamCoordinator coordinator;

    @BeforeEach
    void setUp() {
        coordinator = new ConversationStreamCoordinator(new ArrayList<>(List.of(handler1, handler2)));
    }

    @Nested
    @DisplayName("Handler Routing")
    class HandlerRouting {

        @Test
        @DisplayName("Should route to correct handler when first does not support type")
        void shouldRouteToCorrectHandler() {
            // Given
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.FILE_PROCESSING)
                .build();
            when(handler1.supports("file_processing")).thenReturn(false);
            when(handler2.supports("file_processing")).thenReturn(true);

            // When
            coordinator.handle(sink, "case-1", request);

            // Then
            verify(handler1, never()).handle(any(), anyString(), any());
            verify(handler2).handle(sink, "case-1", request);
        }

        @Test
        @DisplayName("Should throw for unsupported type when no handler matches")
        void shouldThrowForUnsupportedType() {
            // Given
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.FILE_PROCESSING)
                .build();
            when(handler1.supports("file_processing")).thenReturn(false);
            when(handler2.supports("file_processing")).thenReturn(false);

            // When / Then
            assertThatThrownBy(() -> coordinator.handle(sink, "case-1", request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported conversation stream type");
        }

        @Test
        @DisplayName("Should handle null request type by resolving to empty string")
        void shouldHandleNullRequestType() {
            // Given
            StreamConversationRequest request = StreamConversationRequest.builder().type(null).build();
            when(handler1.supports("")).thenReturn(false);
            when(handler2.supports("")).thenReturn(false);

            // When / Then
            assertThatThrownBy(() -> coordinator.handle(sink, "case-1", request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported conversation stream type");
        }

        @Test
        @DisplayName("Should delegate to first matching handler when multiple support type")
        void shouldDelegateToFirstMatchingHandler() {
            // Given
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.GENERAL)
                .build();
            when(handler1.supports("general")).thenReturn(true);

            // When
            coordinator.handle(sink, "case-1", request);

            // Then
            verify(handler1).handle(sink, "case-1", request);
            verify(handler2, never()).handle(any(), anyString(), any());
        }

    }

}
