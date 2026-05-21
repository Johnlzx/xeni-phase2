package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.dto.preclassify.GroupConfirmation;
import reactor.core.publisher.FluxSink;

import java.util.ArrayList;
import java.util.List;

public class ConfirmProcessWorkflowContext {

    private final FluxSink<String> sink;

    private final String caseId;

    private final StreamConversationRequest request;

    private LegalCase caseSnapshot;

    private CaseDocumentationStatus originalStatus;

    private boolean statusLocked;

    private boolean statusFinalized;

    private List<GroupConfirmation> groupConfirmations = List.of();

    private List<String> groupIds = List.of();

    private List<String> groupsToProcess = new ArrayList<>();

    public ConfirmProcessWorkflowContext(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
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

    public LegalCase getCaseSnapshot() {
        return caseSnapshot;
    }

    public void setCaseSnapshot(LegalCase caseSnapshot) {
        this.caseSnapshot = caseSnapshot;
    }

    public CaseDocumentationStatus getOriginalStatus() {
        return originalStatus;
    }

    public void setOriginalStatus(CaseDocumentationStatus originalStatus) {
        this.originalStatus = originalStatus;
    }

    public boolean isStatusLocked() {
        return statusLocked;
    }

    public void setStatusLocked(boolean statusLocked) {
        this.statusLocked = statusLocked;
    }

    public boolean isStatusFinalized() {
        return statusFinalized;
    }

    public void setStatusFinalized(boolean statusFinalized) {
        this.statusFinalized = statusFinalized;
    }

    public List<GroupConfirmation> getGroupConfirmations() {
        return groupConfirmations;
    }

    public void setGroupConfirmations(List<GroupConfirmation> groupConfirmations) {
        this.groupConfirmations = groupConfirmations;
    }

    public List<String> getGroupIds() {
        return groupIds;
    }

    public void setGroupIds(List<String> groupIds) {
        this.groupIds = groupIds;
    }

    public List<String> getGroupsToProcess() {
        return groupsToProcess;
    }

    public void setGroupsToProcess(List<String> groupsToProcess) {
        this.groupsToProcess = new ArrayList<>(groupsToProcess);
    }

}
