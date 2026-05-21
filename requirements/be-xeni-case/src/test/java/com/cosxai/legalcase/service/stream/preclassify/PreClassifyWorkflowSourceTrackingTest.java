package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.config.PreClassifyConfig;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.core.common.concurrent.ParallelExecutor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for source tracking logic in PreClassifyWorkflow. Tests the private
 * stampGroupSource() and mapSourceService() methods via reflection to ensure correct
 * mapping and null-safety behavior.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("PreClassifyWorkflow Source Tracking Tests")
class PreClassifyWorkflowSourceTrackingTest {

    @Mock
    private ParallelExecutor parallelExecutor;

    @Mock
    private PreClassifyConfig config;

    @Mock
    private PreClassifyInitPhase initPhase;

    @Mock
    private PreClassifyChunkProcessor chunkProcessor;

    @Mock
    private PreClassifyClassificationPhase classificationPhase;

    @Mock
    private PreClassifyGroupingPhase groupingPhase;

    @Mock
    private PreClassifyFinalizePhase finalizePhase;

    @Mock
    private PreClassifyConversationService conversationService;

    @Mock
    private ConversationStreamSupport support;

    @Mock
    private PreClassifyTaskTracker taskTracker;

    @Mock
    private DocumentGroupService documentGroupService;

    @InjectMocks
    private PreClassifyWorkflow workflow;

    // === Reflection helpers for testing private methods ===

    private boolean invokeStampGroupSource(List<DocumentGroup> groups, StreamConversationRequest request)
            throws Exception {
        Method method = PreClassifyWorkflow.class.getDeclaredMethod("stampGroupSource", List.class,
                StreamConversationRequest.class);
        method.setAccessible(true);
        return (boolean) method.invoke(workflow, groups, request);
    }

    private String invokeMapSourceService(String sourceService) throws Exception {
        Method method = PreClassifyWorkflow.class.getDeclaredMethod("mapSourceService", String.class);
        method.setAccessible(true);
        return (String) method.invoke(workflow, sourceService);
    }

    // === mapSourceService tests ===

    @Nested
    @DisplayName("mapSourceService")
    class MapSourceServiceTests {

        @Test
        @DisplayName("should map be-core-messaging to EMAIL")
        void shouldMapMessagingToEmail() throws Exception {
            assertThat(invokeMapSourceService("be-core-messaging")).isEqualTo("EMAIL");
        }

        @Test
        @DisplayName("should map be-core-storage to UPLOAD")
        void shouldMapStorageToUpload() throws Exception {
            assertThat(invokeMapSourceService("be-core-storage")).isEqualTo("UPLOAD");
        }

        @Test
        @DisplayName("should return null for unknown service")
        void shouldReturnNullForUnknownService() throws Exception {
            assertThat(invokeMapSourceService("unknown-service")).isNull();
        }

        @Test
        @DisplayName("should return null for empty string")
        void shouldReturnNullForEmptyString() throws Exception {
            assertThat(invokeMapSourceService("")).isNull();
        }

    }

    // === stampGroupSource tests ===

    @Nested
    @DisplayName("stampGroupSource")
    class StampGroupSourceTests {

        @Test
        @DisplayName("should stamp EMAIL on groups when sourceService is be-core-messaging")
        void shouldStampEmailSource() throws Exception {
            var group1 = DocumentGroup.builder().build();
            var group2 = DocumentGroup.builder().build();
            var request = StreamConversationRequest.builder().sourceService("be-core-messaging").build();

            boolean modified = invokeStampGroupSource(List.of(group1, group2), request);

            assertThat(modified).isTrue();
            assertThat(group1.getSource()).isEqualTo("EMAIL");
            assertThat(group2.getSource()).isEqualTo("EMAIL");
        }

        @Test
        @DisplayName("should stamp UPLOAD on groups when sourceService is be-core-storage")
        void shouldStampUploadSource() throws Exception {
            var group = DocumentGroup.builder().build();
            var request = StreamConversationRequest.builder().sourceService("be-core-storage").build();

            boolean modified = invokeStampGroupSource(List.of(group), request);

            assertThat(modified).isTrue();
            assertThat(group.getSource()).isEqualTo("UPLOAD");
        }

        @Test
        @DisplayName("should not overwrite existing source on group")
        void shouldNotOverwriteExistingSource() throws Exception {
            var group = DocumentGroup.builder().source("MANUAL").build();
            var request = StreamConversationRequest.builder().sourceService("be-core-messaging").build();

            boolean modified = invokeStampGroupSource(List.of(group), request);

            assertThat(modified).isFalse();
            assertThat(group.getSource()).isEqualTo("MANUAL");
        }

        @Test
        @DisplayName("should stamp only groups without source, preserving existing")
        void shouldStampOnlyNullSourceGroups() throws Exception {
            var groupWithSource = DocumentGroup.builder().source("EXISTING").build();
            var groupWithoutSource = DocumentGroup.builder().build();
            var request = StreamConversationRequest.builder().sourceService("be-core-messaging").build();

            boolean modified = invokeStampGroupSource(List.of(groupWithSource, groupWithoutSource), request);

            assertThat(modified).isTrue();
            assertThat(groupWithSource.getSource()).isEqualTo("EXISTING");
            assertThat(groupWithoutSource.getSource()).isEqualTo("EMAIL");
        }

        @Test
        @DisplayName("should return false when request is null")
        void shouldReturnFalseWhenRequestNull() throws Exception {
            var group = DocumentGroup.builder().build();

            boolean modified = invokeStampGroupSource(List.of(group), null);

            assertThat(modified).isFalse();
            assertThat(group.getSource()).isNull();
        }

        @Test
        @DisplayName("should return false when sourceService is null")
        void shouldReturnFalseWhenSourceServiceNull() throws Exception {
            var group = DocumentGroup.builder().build();
            var request = StreamConversationRequest.builder().build();

            boolean modified = invokeStampGroupSource(List.of(group), request);

            assertThat(modified).isFalse();
            assertThat(group.getSource()).isNull();
        }

        @Test
        @DisplayName("should return false when groups list is null")
        void shouldReturnFalseWhenGroupsNull() throws Exception {
            var request = StreamConversationRequest.builder().sourceService("be-core-messaging").build();

            boolean modified = invokeStampGroupSource(null, request);

            assertThat(modified).isFalse();
        }

        @Test
        @DisplayName("should return false when groups list is empty")
        void shouldReturnFalseWhenGroupsEmpty() throws Exception {
            var request = StreamConversationRequest.builder().sourceService("be-core-messaging").build();

            boolean modified = invokeStampGroupSource(new ArrayList<>(), request);

            assertThat(modified).isFalse();
        }

        @Test
        @DisplayName("should return false for unknown sourceService without modifying groups")
        void shouldReturnFalseForUnknownSourceService() throws Exception {
            var group = DocumentGroup.builder().build();
            var request = StreamConversationRequest.builder().sourceService("unknown-service").build();

            boolean modified = invokeStampGroupSource(List.of(group), request);

            assertThat(modified).isFalse();
            assertThat(group.getSource()).isNull();
        }

    }

}
