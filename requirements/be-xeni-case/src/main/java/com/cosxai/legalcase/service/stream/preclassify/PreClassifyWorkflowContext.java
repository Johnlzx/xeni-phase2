package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.core.common.concurrent.TaskFailure;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.FluxSink;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
public class PreClassifyWorkflowContext {

    private final FluxSink<String> sink;

    private final String caseId;

    private final StreamConversationRequest request;

    private final Map<PreClassifyPhase, List<TaskFailure>> phaseFailures = new EnumMap<>(PreClassifyPhase.class);

    private final ConcurrentLinkedQueue<CaseDocument> documents = new ConcurrentLinkedQueue<>();

    private final ConcurrentLinkedQueue<DocumentPage> pages = new ConcurrentLinkedQueue<>();

    private final Map<String, CaseDocument> documentMap = new ConcurrentHashMap<>();

    private final ConcurrentLinkedQueue<CompletableFuture<Void>> pendingPersistence = new ConcurrentLinkedQueue<>();

    private final AtomicReference<PreClassifyPhase> currentPhaseRef = new AtomicReference<>();

    @Setter
    private VisaType visaType;

    @Setter
    private DocumentGroup targetGroup;

    @Setter
    private DocumentGroup initialGroup;

    @Setter
    private String currentMessageId;

    public PreClassifyWorkflowContext(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        this.sink = sink;
        this.caseId = caseId;
        this.request = request;
    }

    public FluxSink<String> getSink() {
        return sink;
    }

    public String getCaseId() {
        return caseId;
    }

    public StreamConversationRequest getRequest() {
        return request;
    }

    public VisaType getVisaType() {
        return visaType;
    }

    public DocumentGroup getTargetGroup() {
        return targetGroup;
    }

    public DocumentGroup getInitialGroup() {
        return initialGroup;
    }

    public String getCurrentMessageId() {
        return currentMessageId;
    }

    public Map<PreClassifyPhase, List<TaskFailure>> getPhaseFailures() {
        return phaseFailures;
    }

    public ConcurrentLinkedQueue<CompletableFuture<Void>> getPendingPersistence() {
        return pendingPersistence;
    }

    public PreClassifyPhase getCurrentPhase() {
        return currentPhaseRef.get();
    }

    public void enterPhase(PreClassifyPhase phase) {
        currentPhaseRef.set(phase);
        log.debug("Case {}: Entering phase {} ({})", caseId, phase.name(), phase.getDisplayName());
    }

    public void recordFailures(PreClassifyPhase phase, List<TaskFailure> failures) {
        phaseFailures.put(phase, failures);
        log.warn("Case {}: {} failures in phase {}", caseId, failures.size(), phase.getDisplayName());
    }

    public void addDocuments(List<CaseDocument> docs) {
        documents.addAll(docs);
    }

    public void addPages(List<DocumentPage> pageList) {
        pages.addAll(pageList);
    }

    public void indexDocuments(List<CaseDocument> docs) {
        docs.forEach(doc -> documentMap.put(doc.getId(), doc));
    }

    public List<CaseDocument> documentList() {
        return List.copyOf(documents);
    }

    public List<DocumentPage> pageList() {
        return List.copyOf(pages);
    }

    public Map<String, CaseDocument> documentMapSnapshot() {
        return Map.copyOf(documentMap);
    }

    public void addPendingPersistence(CompletableFuture<Void> future) {
        pendingPersistence.add(future);
    }

}
