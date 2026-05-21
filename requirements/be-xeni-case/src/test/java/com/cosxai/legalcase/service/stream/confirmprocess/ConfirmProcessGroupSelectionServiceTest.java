package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.dto.preclassify.ClassificationConfirmationPayload;
import com.cosxai.legalcase.dto.preclassify.GroupConfirmation;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfirmProcessGroupSelectionServiceTest {

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    private ConfirmProcessGroupSelectionService service;

    @BeforeEach
    void setUp() {
        service = new ConfirmProcessGroupSelectionService(documentGroupRepository);
    }

    @Test
    @DisplayName("should return payload groups when provided")
    void shouldReturnPayloadGroupsWhenProvided() {
        GroupConfirmation confirmation = GroupConfirmation.builder().groupId("group-1").isEvidence(false).build();
        ClassificationConfirmationPayload payload = ClassificationConfirmationPayload.builder()
            .groups(List.of(confirmation))
            .build();

        List<GroupConfirmation> result = service.resolveGroupConfirmations("case-1", payload);

        assertThat(result).containsExactly(confirmation);
        verify(documentGroupRepository, never()).findByCaseIdAndStatus("case-1", DocumentGroup.GroupStatus.MERGED);
    }

    @Test
    @DisplayName("should build confirmations from merged groups when payload is empty")
    void shouldBuildConfirmationsFromMergedGroupsWhenPayloadIsEmpty() {
        DocumentGroup group = new DocumentGroup();
        group.setId("group-1");

        when(documentGroupRepository.findByCaseIdAndStatus("case-1", DocumentGroup.GroupStatus.MERGED))
            .thenReturn(List.of(group));

        List<GroupConfirmation> result = service.resolveGroupConfirmations("case-1", null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getGroupId()).isEqualTo("group-1");
        assertThat(result.get(0).isEvidence()).isFalse();
    }

    @Test
    @DisplayName("should return empty list when no merged groups found")
    void shouldReturnEmptyListWhenNoMergedGroupsFound() {
        when(documentGroupRepository.findByCaseIdAndStatus("case-1", DocumentGroup.GroupStatus.MERGED))
            .thenReturn(List.of());

        List<GroupConfirmation> result = service.resolveGroupConfirmations("case-1", null);

        assertThat(result).isEmpty();
    }

}
