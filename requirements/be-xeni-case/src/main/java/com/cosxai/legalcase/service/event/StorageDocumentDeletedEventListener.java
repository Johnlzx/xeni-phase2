package com.cosxai.legalcase.service.event;

import com.cosxai.core.common.constant.MessageQueue;
import com.cosxai.core.common.events.StorageDocumentDeletedEvent;
import com.cosxai.core.common.queue.QueueInterface;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.DocumentGroupService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.listener.MessageListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Message queue listener for processing storage document deletion events. Cleans up
 * CaseDocument and DocumentPage records when files are deleted from storage.
 *
 * Listens to: storage_document_deleted_queue (via Redisson MQ) Published by:
 * be-core-storage service
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StorageDocumentDeletedEventListener implements MessageListener<StorageDocumentDeletedEvent> {

    private final QueueInterface queueInterface;

    private final CaseDocumentRepository caseDocumentRepository;

    private final DocumentPageRepository documentPageRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final DocumentGroupService documentGroupService;

    private final TransactionTemplate transactionTemplate;

    /**
     * Register this listener with the message queue on application startup.
     */
    @PostConstruct
    public void registerListener() {
        queueInterface.subscribe(MessageQueue.STORAGE_DOCUMENT_DELETED_QUEUE, this);
        log.info("StorageDocumentDeletedEventListener registered for queue: {}",
                MessageQueue.STORAGE_DOCUMENT_DELETED_QUEUE);
    }

    /**
     * Cleanup on application shutdown.
     */
    @PreDestroy
    public void unregisterListener() {
        log.info("StorageDocumentDeletedEventListener shutting down");
    }

    /**
     * Handle incoming StorageDocumentDeletedEvent messages from the queue. This method is
     * called automatically when a message is published to the topic.
     */
    @Override
    public void onMessage(CharSequence channel, StorageDocumentDeletedEvent event) {
        log.debug("Received StorageDocumentDeletedEvent from channel: {}, msgId: {}", channel, event.getMsgId());

        try {
            handleDocumentDeleted(event);
        }
        catch (Exception e) {
            log.error("Failed to process StorageDocumentDeletedEvent: msgId={}, storageIds={}", event.getMsgId(),
                    event.getStorageIds(), e);
        }
    }

    /**
     * Handle StorageDocumentDeletedEvent and cleanup related records. Uses
     * TransactionTemplate for programmatic transaction management because this method is
     * called from Redisson MQ callback (Netty thread) where Spring's @Transactional proxy
     * doesn't work for internal method calls.
     */
    public void handleDocumentDeleted(StorageDocumentDeletedEvent event) {
        log.info("Processing StorageDocumentDeletedEvent: msgId={}, storageIds={}, pageStorageIds={}", event.getMsgId(),
                event.getStorageIds() != null ? event.getStorageIds().size() : 0,
                event.getPageStorageIds() != null ? event.getPageStorageIds().size() : 0);

        // Use TransactionTemplate since we're called from Redisson callback thread
        // Collect affected group IDs for cleanup after page deletion
        Set<String> affectedGroupIds = new HashSet<>();

        transactionTemplate.executeWithoutResult(status -> {
            int documentsDeleted = 0;
            int pagesDeleted = 0;

            // Cleanup CaseDocument and associated DocumentPages by storage ID
            // Flow: Find CaseDocument by storageId -> Collect group IDs -> Delete
            // DocumentPages -> Delete CaseDocument
            List<String> storageIds = event.getStorageIds();
            if (storageIds != null && !storageIds.isEmpty()) {
                for (String storageId : storageIds) {
                    try {
                        // Find CaseDocuments with this storage ID
                        List<CaseDocument> documents = caseDocumentRepository.findByStorageId(storageId);
                        for (CaseDocument document : documents) {
                            // Collect group IDs and delete PageGroupMappings before
                            // deleting pages
                            List<DocumentPage> pages = documentPageRepository.findBySourceDocumentId(document.getId());
                            for (DocumentPage page : pages) {
                                String groupId = page.getEffectiveGroupId();
                                if (groupId != null) {
                                    affectedGroupIds.add(groupId);
                                }
                                // Delete logical layer (PageGroupMapping) for this page
                                pageGroupMappingRepository.deleteByPage_Id(page.getId());
                            }

                            // Delete all DocumentPages that reference this CaseDocument
                            int pageCount = documentPageRepository.deleteBySourceDocumentId(document.getId());
                            pagesDeleted += pageCount;

                            // Delete the CaseDocument itself
                            caseDocumentRepository.delete(document);
                            documentsDeleted++;

                            log.debug("Deleted CaseDocument and {} DocumentPage(s) for storageId: {}, documentId: {}",
                                    pageCount, storageId, document.getId());
                        }
                    }
                    catch (Exception e) {
                        log.error("Failed to delete records for storageId: {}", storageId, e);
                    }
                }
            }

            // Cleanup DocumentPage records by page storage ID (extracted page images and
            // thumbnails)
            // These are the sub-page files from storage, matched by
            // DocumentPage.storageId or thumbnailStorageId
            List<String> pageStorageIds = event.getPageStorageIds();
            if (pageStorageIds != null && !pageStorageIds.isEmpty()) {
                for (String pageStorageId : pageStorageIds) {
                    try {
                        // Find pages first to delete their mappings (logical layer)
                        List<DocumentPage> matchedPages = documentPageRepository
                            .findByStorageIdOrThumbnailStorageId(pageStorageId);
                        for (DocumentPage page : matchedPages) {
                            String groupId = page.getEffectiveGroupId();
                            if (groupId != null) {
                                affectedGroupIds.add(groupId);
                            }
                            pageGroupMappingRepository.deleteByPage_Id(page.getId());
                        }

                        // Delete pages where storageId or thumbnailStorageId matches
                        int byStorageId = documentPageRepository.deleteByStorageId(pageStorageId);
                        int byThumbnailId = documentPageRepository.deleteByThumbnailStorageId(pageStorageId);
                        pagesDeleted += byStorageId + byThumbnailId;

                        if (byStorageId > 0 || byThumbnailId > 0) {
                            log.debug("Deleted {} page(s) by storageId and {} by thumbnailId for pageStorageId: {}",
                                    byStorageId, byThumbnailId, pageStorageId);
                        }
                    }
                    catch (Exception e) {
                        log.error("Failed to delete pages for pageStorageId: {}", pageStorageId, e);
                    }
                }
            }

            log.info("Storage deletion cleanup completed: {} documents deleted, {} pages deleted", documentsDeleted,
                    pagesDeleted);
        });

        // Cleanup empty groups after page deletion (in separate transactions)
        if (!affectedGroupIds.isEmpty()) {
            int groupsDeleted = 0;
            for (String groupId : affectedGroupIds) {
                try {
                    if (documentGroupService.deleteGroupIfEmpty(groupId)) {
                        groupsDeleted++;
                    }
                }
                catch (Exception e) {
                    log.warn("Failed to cleanup empty group {}: {}", groupId, e.getMessage());
                }
            }
            if (groupsDeleted > 0) {
                log.info("Cleaned up {} empty group(s) after storage deletion", groupsDeleted);
            }
        }
    }

}
