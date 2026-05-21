package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class PreClassifyChunkProcessor {

    private final PreClassifyInitPhase initPhase;

    private final PreClassifyExtractionPhase extractionPhase;

    private final PreClassifyClassificationPhase classificationPhase;

    /**
     * Process a chunk of already-created documents. This method handles page extraction
     * and classification only, as documents are created beforehand to enable early
     * "processing" status emission.
     * @param ctx Workflow context
     * @param documents Already-created documents to process
     * @param cloudFilesByStorageId Cloud file responses keyed by storage ID
     * @return ChunkResult containing documents and their classified pages
     */
    public ChunkResult processDocumentChunk(PreClassifyWorkflowContext ctx, List<CaseDocument> documents,
            Map<String, CloudFileResponse> cloudFilesByStorageId) {
        if (documents.isEmpty()) {
            return new ChunkResult(List.of(), List.of());
        }

        ctx.enterPhase(PreClassifyPhase.EXTRACTION);
        DocumentGroup initialGroup = ctx.getInitialGroup();
        Map<String, List<DocumentPage>> pagesMap = extractionPhase.extractPages(ctx, documents, cloudFilesByStorageId,
                initialGroup);

        List<DocumentPage> chunkPages = pagesMap.values()
            .stream()
            .filter(Objects::nonNull)
            .flatMap(List::stream)
            .toList();

        if (chunkPages.isEmpty()) {
            return new ChunkResult(documents, List.of());
        }

        ctx.enterPhase(PreClassifyPhase.CLASSIFICATION);
        classificationPhase.classifyPages(ctx, chunkPages, ctx.getVisaType());

        return new ChunkResult(documents, chunkPages);
    }

    public record ChunkResult(List<CaseDocument> documents, List<DocumentPage> pages) {
    }

}
