package com.cosxai.legalcase.service.workflow.impl;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.ProcessingResult;
import com.cosxai.legalcase.service.workflow.node.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GroupProcessingWorkflowTest {

    @Mock
    private GroupPreloadNode groupPreloadNode;

    @Mock
    private SchemaMatchingNode classificationNode;

    @Mock
    private TypedOcrProcessingNode typedOcrProcessingNode;

    @Mock
    private ValidationNode validationNode;

    @Mock
    private ProfileConsolidationNode profileConsolidationNode;

    @Mock
    private PostConsolidationCleanupNode postConsolidationCleanupNode;

    private GroupProcessingWorkflow workflow;

    private static final String CASE_ID = "test-case-id";

    private static final String GROUP_ID = "test-group-id";

    @BeforeEach
    void setUp() {
        // Clear ThreadLocal state before each test to ensure isolation
        DocumentContext.clearThreadLocal();

        workflow = new GroupProcessingWorkflow(groupPreloadNode, classificationNode, typedOcrProcessingNode,
                validationNode, profileConsolidationNode, postConsolidationCleanupNode);

        // Set up default order values
        when(groupPreloadNode.getOrder()).thenReturn(1);
        when(classificationNode.getOrder()).thenReturn(2);
        when(typedOcrProcessingNode.getOrder()).thenReturn(3);
        when(validationNode.getOrder()).thenReturn(4);
        when(profileConsolidationNode.getOrder()).thenReturn(5);
        when(postConsolidationCleanupNode.getOrder()).thenReturn(6);
    }

    @AfterEach
    void tearDown() {
        // Clean up ThreadLocal state after each test
        DocumentContext.clearThreadLocal();
    }

    @Test
    void process_shouldExecuteNodesInOrder() {
        // Given
        DocumentContext context = createContext();
        when(groupPreloadNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(classificationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(typedOcrProcessingNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(validationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(profileConsolidationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(postConsolidationCleanupNode.canHandle(any(DocumentContext.class))).thenReturn(true);

        // When
        ProcessingResult result = workflow.process(context);

        // Then
        assertThat(result.isSuccess()).isTrue();

        InOrder inOrder = inOrder(groupPreloadNode, classificationNode, typedOcrProcessingNode, validationNode,
                profileConsolidationNode, postConsolidationCleanupNode);
        inOrder.verify(groupPreloadNode).process(any(DocumentContext.class));
        inOrder.verify(classificationNode).process(any(DocumentContext.class));
        inOrder.verify(typedOcrProcessingNode).process(any(DocumentContext.class));
        inOrder.verify(validationNode).process(any(DocumentContext.class));
        inOrder.verify(profileConsolidationNode).process(any(DocumentContext.class));
        inOrder.verify(postConsolidationCleanupNode).process(any(DocumentContext.class));
    }

    @Test
    void process_shouldSkipNodesWhenCanHandleReturnsFalse() {
        // Given
        DocumentContext context = createContext();
        when(groupPreloadNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(classificationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(typedOcrProcessingNode.canHandle(any(DocumentContext.class))).thenReturn(false); // Cannot
                                                                                              // handle
        when(validationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(profileConsolidationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(postConsolidationCleanupNode.canHandle(any(DocumentContext.class))).thenReturn(true);

        // When
        ProcessingResult result = workflow.process(context);

        // Then
        assertThat(result.isSuccess()).isTrue();
        verify(typedOcrProcessingNode, never()).process(any(DocumentContext.class));
    }

    @Test
    void process_shouldReturnFailure_whenContextHasErrors() {
        // Given
        DocumentContext context = createContext();
        when(groupPreloadNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(classificationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(typedOcrProcessingNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(validationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(profileConsolidationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(postConsolidationCleanupNode.canHandle(any(DocumentContext.class))).thenReturn(true);

        // Simulate an error being added during processing
        doAnswer(invocation -> {
            DocumentContext ctx = invocation.getArgument(0);
            ctx.addError(new com.cosxai.legalcase.domain.ProcessingError("TEST_ERROR", "Test error message"));
            return null;
        }).when(typedOcrProcessingNode).process(any(DocumentContext.class));

        // When
        ProcessingResult result = workflow.process(context);

        // Then
        assertThat(result.isSuccess()).isFalse();
    }

    @Test
    void process_shouldContinueProcessing_evenAfterErrors() {
        // Given
        DocumentContext context = createContext();
        when(groupPreloadNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(classificationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(typedOcrProcessingNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(validationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(profileConsolidationNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(postConsolidationCleanupNode.canHandle(any(DocumentContext.class))).thenReturn(true);

        // Simulate an error being added during processing
        doAnswer(invocation -> {
            DocumentContext ctx = invocation.getArgument(0);
            ctx.addError(new com.cosxai.legalcase.domain.ProcessingError("TEST_ERROR", "Test error message"));
            return null;
        }).when(typedOcrProcessingNode).process(any(DocumentContext.class));

        // When
        workflow.process(context);

        // Then - should still continue with remaining nodes
        verify(validationNode).process(any(DocumentContext.class));
        verify(profileConsolidationNode).process(any(DocumentContext.class));
        verify(postConsolidationCleanupNode).process(any(DocumentContext.class));
    }

    @Test
    void process_shouldHandleExceptions_andAddError() {
        // Given
        DocumentContext context = createContext();
        when(groupPreloadNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(classificationNode.canHandle(any(DocumentContext.class))).thenReturn(true);

        // Simulate exception during processing
        doThrow(new RuntimeException("Test exception")).when(classificationNode).process(any(DocumentContext.class));

        // When
        ProcessingResult result = workflow.process(context);

        // Then
        assertThat(result.isSuccess()).isFalse();
        assertThat(context.hasErrors()).isTrue();
    }

    @Test
    void process_shouldReturnFailure_whenFatalExceptionOccurs() {
        // Given
        DocumentContext context = createContext();
        when(groupPreloadNode.canHandle(any(DocumentContext.class))).thenThrow(new RuntimeException("Fatal error"));

        // When
        ProcessingResult result = workflow.process(context);

        // Then
        assertThat(result.isSuccess()).isFalse();
        assertThat(context.hasErrors()).isTrue();
    }

    @Test
    void process_shouldUseGroupPreloadNode_notPreprocessingNode() {
        // Given
        DocumentContext context = createContext();
        when(groupPreloadNode.canHandle(any(DocumentContext.class))).thenReturn(true);
        when(classificationNode.canHandle(any(DocumentContext.class))).thenReturn(false);
        when(typedOcrProcessingNode.canHandle(any(DocumentContext.class))).thenReturn(false);
        when(validationNode.canHandle(any(DocumentContext.class))).thenReturn(false);
        when(profileConsolidationNode.canHandle(any(DocumentContext.class))).thenReturn(false);
        when(postConsolidationCleanupNode.canHandle(any(DocumentContext.class))).thenReturn(false);

        // When
        workflow.process(context);

        // Then - GroupPreloadNode is used (not PreprocessingNode)
        verify(groupPreloadNode).process(any(DocumentContext.class));
    }

    private DocumentContext createContext() {
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);
        return context;
    }

}
