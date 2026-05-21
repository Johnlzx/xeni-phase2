package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.DocumentType.DocumentCategory;
import com.cosxai.legalcase.dto.preclassify.PageSegment;
import com.cosxai.legalcase.dto.preclassify.PersonIdentity;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.grouping.GroupingRule;
import com.cosxai.legalcase.service.grouping.GroupingRuleRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service for grouping classified pages into DocumentGroups. Groups pages by their
 * detected DocumentType (not Category).
 *
 * Simplified flow: 1. Pages are already classified with detectedDocumentType 2. Group
 * pages by DocumentType (fine-grained) 3. Apply GroupingRule for each type (may further
 * split by person/account/etc.) 4. Create or find existing group for each grouping key 5.
 * Naming pattern: Who_DocumentType_MostRecentDate
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PageGroupingService {

    private final DocumentGroupService documentGroupService;

    private final DocumentGroupRepository documentGroupRepository;

    private final DocumentPageService documentPageService;

    private final DocumentPageRepository documentPageRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final GroupingRuleRegistry groupingRuleRegistry;

    private static final int MAX_PAGES_PER_GROUP = 100;

    // ========== Simplified Page Grouping (Preferred) ==========

    /**
     * Group classified pages using fine-grained rules based on document type. Each
     * document type may have specific grouping criteria (e.g., bank statements group by
     * account, payslips by employer, passports by source file).
     * @param caseId Legal case ID
     * @param allPages All pages with detectedDocumentType already set
     * @return List of created/updated groups
     */
    @Transactional
    public List<DocumentGroup> groupClassifiedPages(String caseId, List<DocumentPage> allPages) {
        if (allPages == null || allPages.isEmpty()) {
            log.warn("No pages to group for case {}", caseId);
            return List.of();
        }

        log.info("Grouping {} classified pages for case {} using fine-grained rules", allPages.size(), caseId);

        // IMPORTANT: Reload pages from database to get latest classificationMetadata
        // (including 'who' field)
        // The pages passed in may be stale objects from before persistResults() was
        // called
        List<String> pageIds = allPages.stream().map(DocumentPage::getId).toList();
        List<DocumentPage> freshPages = documentPageRepository.findAllById(pageIds);
        if (freshPages.size() != allPages.size()) {
            log.warn("Some pages not found in database: expected {}, found {}", allPages.size(), freshPages.size());
        }
        allPages = freshPages;

        // Load existing groups by DocumentType (supports multiple groups per type)
        Map<DocumentType, List<DocumentGroup>> groupsByType = loadExistingGroupsByTypeMultiple(caseId);

        // Track pages added to each group during this operation
        Map<String, Integer> pagesAddedToGroup = new HashMap<>();

        // Track group -> grouping key mapping for finding existing groups
        Map<String, String> groupKeyMap = new HashMap<>();

        // Track all known group names (DB + created in this operation) to ensure unique
        // naming.
        // This avoids relying on DB flush timing within the same transaction.
        Set<String> knownGroupNames = documentGroupRepository.findByCaseId(caseId)
            .stream()
            .map(DocumentGroup::getGroupName)
            .filter(Objects::nonNull)
            .collect(Collectors.toCollection(java.util.HashSet::new));

        List<DocumentGroup> affectedGroups = new ArrayList<>();

        // Group pages by their detected document type first
        Map<DocumentType, List<DocumentPage>> pagesByType = allPages.stream()
            .filter(p -> p.getDetectedDocumentType() != null)
            .collect(Collectors.groupingBy(DocumentPage::getDetectedDocumentType));

        // Handle pages without detected type (UNCLASSIFIED)
        List<DocumentPage> unclassifiedPages = allPages.stream()
            .filter(p -> p.getDetectedDocumentType() == null || p.getDetectedDocumentType() == DocumentType.UNCLASSIFIED
                    || p.getDetectedDocumentType() == DocumentType.ADDITIONAL_DOCUMENT)
            .toList();

        // Process each document type with its specific rule
        for (Map.Entry<DocumentType, List<DocumentPage>> entry : pagesByType.entrySet()) {
            DocumentType docType = entry.getKey();
            List<DocumentPage> typePages = entry.getValue();

            if (docType == DocumentType.UNCLASSIFIED || docType == DocumentType.ADDITIONAL_DOCUMENT) {
                continue; // Handle with unclassified pages
            }

            GroupingRule rule = groupingRuleRegistry.getRuleForType(docType);

            List<DocumentGroup> groupsForType = assignPagesWithRule(caseId, docType, typePages, rule, groupsByType,
                    pagesAddedToGroup, groupKeyMap, knownGroupNames);
            affectedGroups.addAll(groupsForType);
        }

        // Handle unclassified pages
        if (!unclassifiedPages.isEmpty()) {
            DocumentGroup unclassifiedGroup = documentGroupService.findOrCreateUnclassifiedGroup(caseId);
            documentPageService.assignPagesToGroup(unclassifiedPages, unclassifiedGroup);
            affectedGroups.add(unclassifiedGroup);
            log.info("Assigned {} unclassified pages to Unclassified group", unclassifiedPages.size());
        }

        log.info("Grouped pages into {} groups for case {}", affectedGroups.stream().distinct().count(), caseId);
        return affectedGroups.stream().distinct().toList();
    }

    /**
     * Assign pages to groups using the specified grouping rule. Pages are partitioned by
     * their grouping key, then assigned to appropriate groups.
     */
    private List<DocumentGroup> assignPagesWithRule(String caseId, DocumentType documentType, List<DocumentPage> pages,
            GroupingRule rule, Map<DocumentType, List<DocumentGroup>> groupsByType,
            Map<String, Integer> pagesAddedToGroup, Map<String, String> groupKeyMap, Set<String> knownGroupNames) {

        List<DocumentGroup> affectedGroups = new ArrayList<>();
        List<DocumentGroup> typeGroups = groupsByType.computeIfAbsent(documentType, k -> new ArrayList<>());

        // Partition pages by their grouping key
        // IMPORTANT: Prepend 'who' (role) to ensure pages from different roles never
        // merge
        Map<String, List<DocumentPage>> pagesByKey = new HashMap<>();
        List<DocumentPage> fallbackPages = new ArrayList<>();

        for (DocumentPage page : pages) {
            String baseKey = rule.computeGroupingKey(page);
            if (baseKey != null) {
                // Prepend 'who' only if available, otherwise use base key alone
                String who = page.getWho();
                // Case notes are always applicant-only
                if (documentType == DocumentType.CASE_NOTE) {
                    who = "applicant";
                }
                String fullKey = (who != null && !who.isBlank())
                        ? "WHO:" + GroupingRule.normalizeForGrouping(who) + "|" + baseKey : baseKey;
                pagesByKey.computeIfAbsent(fullKey, k -> new ArrayList<>()).add(page);
            }
            else {
                // Rule returned null - use DocumentType-based fallback
                fallbackPages.add(page);
            }
        }

        // Assign pages for each unique key
        for (Map.Entry<String, List<DocumentPage>> keyEntry : pagesByKey.entrySet()) {
            String groupingKey = keyEntry.getKey();
            List<DocumentPage> keyPages = keyEntry.getValue();

            // Sort pages using rule's comparator
            keyPages.sort(rule.getOrderingComparator());

            // Find or create group for this key
            DocumentGroup group = findOrCreateGroupForKey(caseId, documentType, groupingKey, keyPages, rule, typeGroups,
                    pagesAddedToGroup, groupKeyMap, knownGroupNames);

            // Assign pages respecting capacity
            int assigned = 0;
            while (assigned < keyPages.size()) {
                int pageCount = getEffectivePageCount(group, pagesAddedToGroup);
                int availableSlots = MAX_PAGES_PER_GROUP - pageCount;

                if (availableSlots <= 0) {
                    // Group is full, create overflow group with remaining pages
                    List<DocumentPage> remainingPages = keyPages.subList(assigned, keyPages.size());
                    group = createGroupForKey(caseId, documentType, groupingKey, remainingPages, rule, typeGroups,
                            knownGroupNames);
                    groupKeyMap.put(group.getId(), groupingKey);
                    availableSlots = MAX_PAGES_PER_GROUP;
                }

                int toAssign = Math.min(availableSlots, keyPages.size() - assigned);
                List<DocumentPage> batch = keyPages.subList(assigned, assigned + toAssign);
                documentPageService.assignPagesToGroup(batch, group);
                pagesAddedToGroup.merge(group.getId(), toAssign, Integer::sum);
                affectedGroups.add(group);
                assigned += toAssign;
            }
        }

        // Handle fallback pages (no specific key) - use default rule with DocumentType
        // grouping
        if (!fallbackPages.isEmpty()) {
            List<DocumentGroup> fallbackGroups = assignFallbackPages(caseId, documentType, fallbackPages, rule,
                    groupsByType, pagesAddedToGroup, groupKeyMap, knownGroupNames);
            affectedGroups.addAll(fallbackGroups);
        }

        return affectedGroups;
    }

    /**
     * Find existing group matching the key or create a new one.
     */
    private DocumentGroup findOrCreateGroupForKey(String caseId, DocumentType documentType, String groupingKey,
            List<DocumentPage> keyPages, GroupingRule rule, List<DocumentGroup> typeGroups,
            Map<String, Integer> pagesAddedToGroup, Map<String, String> groupKeyMap, Set<String> knownGroupNames) {

        // First, check if we already have a group with this key from current operation
        for (DocumentGroup group : typeGroups) {
            String existingKey = groupKeyMap.get(group.getId());
            if (groupingKey.equals(existingKey)) {
                int pageCount = getEffectivePageCount(group, pagesAddedToGroup);
                if (pageCount < MAX_PAGES_PER_GROUP) {
                    return group;
                }
            }
        }

        // Check existing groups' pages for matching key
        for (DocumentGroup group : typeGroups) {
            if (groupKeyMap.containsKey(group.getId())) {
                continue; // Already checked
            }

            // Check first page in group for matching key (via mapping table)
            List<DocumentPage> groupPages = pageGroupMappingRepository.findPagesByGroupIdOrdered(group.getId());
            if (!groupPages.isEmpty()) {
                DocumentPage firstPage = groupPages.get(0);
                String baseKey = rule.computeGroupingKey(firstPage);
                if (baseKey != null) {
                    // Construct full key (same format as in assignPagesWithRule)
                    String who = firstPage.getWho();
                    String existingFullKey = (who != null && !who.isBlank())
                            ? "WHO:" + GroupingRule.normalizeForGrouping(who) + "|" + baseKey : baseKey; // No
                    // WHO
                    // prefix
                    // when
                    // unknown

                    if (groupingKey.equals(existingFullKey)) {
                        groupKeyMap.put(group.getId(), existingFullKey);
                        int pageCount = getEffectivePageCount(group, pagesAddedToGroup);
                        if (pageCount < MAX_PAGES_PER_GROUP) {
                            return group;
                        }
                    }
                }
            }
        }

        // No matching group found, create new one
        return createGroupForKey(caseId, documentType, groupingKey, keyPages, rule, typeGroups, knownGroupNames);
    }

    /**
     * Create a new group for the given grouping key. Uses the naming pattern:
     * role_documentType_MMYY
     */
    private DocumentGroup createGroupForKey(String caseId, DocumentType documentType, String groupingKey,
            List<DocumentPage> keyPages, GroupingRule rule, List<DocumentGroup> typeGroups,
            Set<String> knownGroupNames) {

        // Determine the group role by aggregating 'who' from pages
        String role = determineGroupRole(keyPages);
        // Case notes are always applicant-only
        if (documentType == DocumentType.CASE_NOTE) {
            role = "applicant";
        }

        // Generate group name using pattern: role_documentType_MMYY
        String groupName = rule.generateGroupName(keyPages, documentType, role);

        // Check for duplicate names and add sequence number if needed
        groupName = ensureUniqueGroupName(groupName, knownGroupNames);

        // Use the category from DocumentType for database storage (required field)
        DocumentCategory category = documentType != null ? documentType.getCategory() : DocumentCategory.ADDITIONAL;

        DocumentGroup newGroup = documentGroupService.createGroup(caseId, groupName, category, documentType, 0.8,
                "Created from page-level classification with fine-grained rule: " + rule.getClass().getSimpleName(),
                true, "Grouped by " + rule.getClass().getSimpleName(), null);

        // Set the aggregated role on the group and save
        if (role != null) {
            newGroup.setRole(role);
            documentGroupRepository.save(newGroup);
        }

        typeGroups.add(newGroup);
        log.info("Created new group '{}' for DocumentType {} with role '{}' in case {}", groupName, documentType, role,
                caseId);

        return newGroup;
    }

    /**
     * Determine the role for a group by aggregating 'who' values from pages. Returns the
     * most common non-null role among pages, or null if no consensus.
     * @param pages List of pages in the group
     * @return Role (applicant, sponsor, dependant, adviser) or null
     */
    private String determineGroupRole(List<DocumentPage> pages) {
        if (pages == null || pages.isEmpty()) {
            return null;
        }

        // Count occurrences of each role, ignoring null values
        return pages.stream()
            .map(DocumentPage::getWho)
            .filter(Objects::nonNull)
            .filter(who -> !who.isBlank())
            .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
            .entrySet()
            .stream()
            .max(Map.Entry.comparingByValue())
            .map(Map.Entry::getKey)
            .orElse(null);
    }

    /**
     * Ensure group name is unique by checking an in-memory set of known names. Appends an
     * incrementing index suffix when duplicates are found. The new name is automatically
     * added to the set.
     * @param baseName The desired group name
     * @param knownNames Mutable set of all known group names (DB + current operation)
     * @return Unique group name (baseName, or baseName + " 2", " 3", etc.)
     */
    private String ensureUniqueGroupName(String baseName, Set<String> knownNames) {
        if (!knownNames.contains(baseName)) {
            knownNames.add(baseName);
            return baseName;
        }

        // Find next available suffix
        int suffix = 2;
        while (knownNames.contains(baseName + " " + suffix)) {
            suffix++;
        }

        String uniqueName = baseName + " " + suffix;
        knownNames.add(uniqueName);
        return uniqueName;
    }

    /**
     * Ensure group name is unique within the case by querying the database. Used by
     * legacy code paths (e.g., createGroupsFromSegments) that don't track names
     * in-memory.
     */
    private String ensureUniqueGroupName(String caseId, String baseName) {
        Set<String> existingNames = documentGroupRepository.findByCaseId(caseId)
            .stream()
            .map(DocumentGroup::getGroupName)
            .filter(Objects::nonNull)
            .collect(Collectors.toCollection(java.util.HashSet::new));
        return ensureUniqueGroupName(baseName, existingNames);
    }

    /**
     * Assign IDENTITY category pages with person-based separation. Different persons'
     * identity documents go to different groups.
     *
     * Algorithm: 1. Get existing IDENTITY groups and their baseline person identity (from
     * existing pages) 2. For each new page, find a matching group by person identity or
     * create new group 3. Pages with same person identity go to the same group
     * @deprecated Legacy method - now handled by IdentityGroupingRule and
     * PassportGroupingRule.
     */
    @Deprecated
    private List<DocumentGroup> assignIdentityPagesWithPersonSeparation(String caseId, List<DocumentPage> identityPages,
            Map<DocumentCategory, List<DocumentGroup>> groupsByCategory) {

        List<DocumentGroup> affectedGroups = new ArrayList<>();
        List<DocumentGroup> identityGroups = groupsByCategory.computeIfAbsent(DocumentCategory.IDENTITY,
                k -> new ArrayList<>());

        // Build group -> person identity mapping from existing pages
        Map<String, PersonIdentity> groupPersonIdentityMap = buildGroupPersonIdentityMap(identityGroups);

        // Track pages added to each group during this method
        Map<String, Integer> pagesAddedToGroup = new HashMap<>();

        // Group new pages by person identity for efficient assignment
        Map<String, List<DocumentPage>> pagesByPersonKey = groupPagesByPersonIdentity(identityPages);

        for (Map.Entry<String, List<DocumentPage>> personEntry : pagesByPersonKey.entrySet()) {
            String personKey = personEntry.getKey();
            List<DocumentPage> personPages = personEntry.getValue();
            PersonIdentity pagePersonIdentity = personPages.get(0).getPersonIdentity();

            // Find existing group matching this person identity
            DocumentGroup matchingGroup = findGroupForPerson(pagePersonIdentity, identityGroups, groupPersonIdentityMap,
                    pagesAddedToGroup);

            if (matchingGroup != null) {
                // Assign pages to matching group (respecting capacity)
                int assigned = assignPagesToGroupWithCapacity(personPages, matchingGroup, pagesAddedToGroup);
                if (assigned > 0) {
                    affectedGroups.add(matchingGroup);
                }

                // Handle overflow pages that couldn't fit
                if (assigned < personPages.size()) {
                    List<DocumentPage> overflowPages = personPages.subList(assigned, personPages.size());
                    DocumentGroup newGroup = createNewIdentityGroup(caseId, identityGroups);
                    groupPersonIdentityMap.put(newGroup.getId(), pagePersonIdentity);
                    documentPageService.assignPagesToGroup(overflowPages, newGroup);
                    pagesAddedToGroup.merge(newGroup.getId(), overflowPages.size(), Integer::sum);
                    affectedGroups.add(newGroup);
                    log.info("Created overflow identity group {} for {} pages (person: {})", newGroup.getId(),
                            overflowPages.size(),
                            pagePersonIdentity != null ? pagePersonIdentity.getPersonName() : "unknown");
                }
            }
            else {
                // No matching group found - create new group for this person
                DocumentGroup newGroup = createNewIdentityGroup(caseId, identityGroups);
                groupPersonIdentityMap.put(newGroup.getId(), pagePersonIdentity);
                documentPageService.assignPagesToGroup(personPages, newGroup);
                pagesAddedToGroup.put(newGroup.getId(), personPages.size());
                affectedGroups.add(newGroup);
                log.info("Created new identity group {} for {} pages (person: {})", newGroup.getId(),
                        personPages.size(),
                        pagePersonIdentity != null ? pagePersonIdentity.getPersonName() : "unknown");
            }
        }

        return affectedGroups;
    }

    /**
     * Build mapping of group ID to the baseline person identity for that group. Uses the
     * first page with valid person identity in each group.
     *
     * <p>
     * Optimized to use batch query instead of N+1 individual queries.
     */
    private Map<String, PersonIdentity> buildGroupPersonIdentityMap(List<DocumentGroup> groups) {
        if (groups.isEmpty()) {
            return new HashMap<>();
        }

        // Batch query: fetch all mappings for all groups in a single query
        List<String> groupIds = groups.stream().map(DocumentGroup::getId).toList();
        List<PageGroupMapping> allMappings = pageGroupMappingRepository.findByGroupIdsOrdered(groupIds);

        // Group pages by their mapped group ID
        Map<String, List<DocumentPage>> pagesByGroup = allMappings.stream()
            .collect(Collectors.groupingBy(m -> m.getGroup().getId(),
                    Collectors.mapping(PageGroupMapping::getPage, Collectors.toList())));

        // Find first valid identity for each group
        Map<String, PersonIdentity> map = new HashMap<>();
        for (DocumentGroup group : groups) {
            List<DocumentPage> groupPages = pagesByGroup.getOrDefault(group.getId(), List.of());
            for (DocumentPage page : groupPages) {
                PersonIdentity identity = page.getPersonIdentity();
                if (identity != null && identity.isValid()) {
                    map.put(group.getId(), identity);
                    break; // Use first valid identity as baseline
                }
            }
        }

        return map;
    }

    /**
     * Group pages by person identity key for efficient assignment. Pages with same person
     * go together, unknown persons are grouped separately.
     */
    private Map<String, List<DocumentPage>> groupPagesByPersonIdentity(List<DocumentPage> pages) {
        Map<String, List<DocumentPage>> result = new HashMap<>();

        for (DocumentPage page : pages) {
            PersonIdentity identity = page.getPersonIdentity();
            String key = getPersonIdentityKey(identity);
            result.computeIfAbsent(key, k -> new ArrayList<>()).add(page);
        }

        return result;
    }

    /**
     * Generate a unique key for person identity grouping. Uses document number (primary)
     * or name+DOB (secondary).
     */
    private String getPersonIdentityKey(PersonIdentity identity) {
        if (identity == null || !identity.isValid()) {
            return "UNKNOWN_" + System.nanoTime(); // Each unknown is treated separately
        }

        if (identity.hasDocumentNumber()) {
            return "DOC:" + GroupingRule.normalizeForGrouping(identity.getDocumentNumber()).replace(" ", "");
        }

        // Fallback to name + DOB
        String name = GroupingRule.normalizeForGrouping(identity.getPersonName());
        String dob = identity.getDateOfBirth() != null ? identity.getDateOfBirth() : "";
        return "NAME:" + name + "|DOB:" + dob;
    }

    /**
     * Find an existing group that matches the given person identity.
     */
    private DocumentGroup findGroupForPerson(PersonIdentity pageIdentity, List<DocumentGroup> identityGroups,
            Map<String, PersonIdentity> groupPersonIdentityMap, Map<String, Integer> pagesAddedToGroup) {

        if (pageIdentity == null || !pageIdentity.isValid()) {
            // For unknown identity, find any group with capacity that also has unknown
            // identity
            // OR create a new group (return null to trigger new group creation)
            return null;
        }

        for (DocumentGroup group : identityGroups) {
            PersonIdentity groupIdentity = groupPersonIdentityMap.get(group.getId());

            // Check if person matches
            if (groupIdentity != null && pageIdentity.isSamePerson(groupIdentity)) {
                // Check capacity
                int pageCount = getEffectivePageCount(group, pagesAddedToGroup);
                if (pageCount < MAX_PAGES_PER_GROUP) {
                    return group;
                }
            }
        }

        return null;
    }

    /**
     * Assign pages to a group respecting capacity limit. Returns number of pages actually
     * assigned.
     */
    private int assignPagesToGroupWithCapacity(List<DocumentPage> pages, DocumentGroup group,
            Map<String, Integer> pagesAddedToGroup) {

        int pageCount = getEffectivePageCount(group, pagesAddedToGroup);
        int availableSlots = MAX_PAGES_PER_GROUP - pageCount;
        int pagesToAssign = Math.min(availableSlots, pages.size());

        if (pagesToAssign <= 0) {
            return 0;
        }

        List<DocumentPage> pagesForGroup = pages.subList(0, pagesToAssign);
        documentPageService.assignPagesToGroup(pagesForGroup, group);
        pagesAddedToGroup.merge(group.getId(), pagesToAssign, Integer::sum);

        log.debug("Assigned {} pages to identity group '{}' (total pages now: {})", pagesToAssign, group.getGroupName(),
                pageCount + pagesToAssign);

        return pagesToAssign;
    }

    /**
     * Create a new IDENTITY category group.
     * @deprecated Legacy method - use createGroupForKey() with fine-grained rules
     * instead.
     */
    @Deprecated
    private DocumentGroup createNewIdentityGroup(String caseId, List<DocumentGroup> identityGroups,
            DocumentType documentType, List<DocumentPage> pages) {

        // Aggregate role from pages
        String role = determineGroupRole(pages);

        // Use GroupingRule to generate correct name format: role_documentType_MMYY
        GroupingRule rule = groupingRuleRegistry.getRuleForType(documentType);
        String groupName = rule.generateGroupName(pages, documentType, role);
        groupName = ensureUniqueGroupName(caseId, groupName);

        DocumentGroup newGroup = documentGroupService.createGroup(caseId, groupName, DocumentCategory.IDENTITY,
                documentType, 0.8,
                "Created from page-level classification with rule: " + rule.getClass().getSimpleName(), true,
                "Grouped by " + rule.getClass().getSimpleName(), null);

        // Set role on group
        if (role != null) {
            newGroup.setRole(role);
            documentGroupRepository.save(newGroup);
        }

        identityGroups.add(newGroup);
        log.info("Created new IDENTITY group '{}' with role '{}' in case {}", groupName, role, caseId);

        return newGroup;
    }

    /**
     * Create a new IDENTITY category group (legacy overload for backward compatibility).
     * Without DocumentType information, pages go to Unclassified group.
     * @deprecated Use createNewIdentityGroup(caseId, groups, documentType, pages)
     * instead.
     */
    @Deprecated
    private DocumentGroup createNewIdentityGroup(String caseId, List<DocumentGroup> identityGroups) {
        // Without DocumentType, pages should go to Unclassified group
        // Group name must be based on DocumentType, not Category
        DocumentGroup unclassifiedGroup = documentGroupService.findOrCreateUnclassifiedGroup(caseId);
        if (!identityGroups.contains(unclassifiedGroup)) {
            identityGroups.add(unclassifiedGroup);
        }
        log.info("No DocumentType available, using Unclassified group for case {}", caseId);
        return unclassifiedGroup;
    }

    /**
     * Assign pages to groups respecting the MAX_PAGES_PER_GROUP limit. Creates new groups
     * when current group is full. Tracks page counts locally since entity updates aren't
     * visible until flush.
     */
    List<DocumentGroup> assignPagesWithLimit(String caseId, DocumentCategory category, List<DocumentPage> pagesToAssign,
            Map<DocumentCategory, List<DocumentGroup>> groupsByCategory) {

        List<DocumentGroup> affectedGroups = new ArrayList<>();
        List<DocumentGroup> categoryGroups = groupsByCategory.computeIfAbsent(category, k -> new ArrayList<>());

        // Track pages added to each group during this method (entity totalPages not
        // updated until flush)
        Map<String, Integer> pagesAddedToGroup = new HashMap<>();

        int pageIndex = 0;
        while (pageIndex < pagesToAssign.size()) {
            // Find or create a group with available capacity
            DocumentGroup group = findGroupWithCapacity(caseId, category, categoryGroups, pagesAddedToGroup);

            // Calculate how many pages can be added to this group
            int dbPageCount = group.getTotalPages() != null ? group.getTotalPages() : 0;
            int addedPageCount = pagesAddedToGroup.getOrDefault(group.getId(), 0);
            int currentPageCount = dbPageCount + addedPageCount;
            int availableSlots = MAX_PAGES_PER_GROUP - currentPageCount;
            // For UNCLASSIFIED groups (which are returned even when full), allow all
            // remaining pages
            if (availableSlots <= 0 && category == DocumentCategory.UNCLASSIFIED) {
                availableSlots = pagesToAssign.size() - pageIndex;
            }
            int pagesToAdd = Math.min(availableSlots, pagesToAssign.size() - pageIndex);

            // Get the subset of pages to assign to this group
            List<DocumentPage> pagesForGroup = pagesToAssign.subList(pageIndex, pageIndex + pagesToAdd);
            documentPageService.assignPagesToGroup(pagesForGroup, group);
            affectedGroups.add(group);

            // Track pages added locally
            pagesAddedToGroup.merge(group.getId(), pagesToAdd, Integer::sum);

            log.debug("Assigned {} pages to group '{}' (category: {}, total pages now: {})", pagesToAdd,
                    group.getGroupName(), category, currentPageCount + pagesToAdd);

            pageIndex += pagesToAdd;
        }

        return affectedGroups;
    }

    /**
     * Find an existing group with available capacity or create a new one. Uses
     * DocumentGroupService.generateGroupName for consistent naming pattern.
     * @param pagesAddedToGroup tracks pages added to each group during current operation
     */
    private DocumentGroup findGroupWithCapacity(String caseId, DocumentCategory category,
            List<DocumentGroup> categoryGroups, Map<String, Integer> pagesAddedToGroup) {

        // Handle unclassified category specially - only one UNCLASSIFIED group allowed
        if (category == DocumentCategory.UNCLASSIFIED) {
            DocumentGroup unclassifiedGroup = documentGroupService.findOrCreateUnclassifiedGroup(caseId);
            if (!categoryGroups.contains(unclassifiedGroup)) {
                categoryGroups.add(unclassifiedGroup);
            }
            // Always return the single UNCLASSIFIED group, even if full
            return unclassifiedGroup;
        }

        // Find existing group with capacity
        for (DocumentGroup group : categoryGroups) {
            int pageCount = getEffectivePageCount(group, pagesAddedToGroup);
            if (pageCount < MAX_PAGES_PER_GROUP) {
                return group;
            }
        }

        // All groups are full - without DocumentType, pages go to Unclassified group
        // Group name must be based on DocumentType, not Category
        DocumentGroup unclassifiedGroup = documentGroupService.findOrCreateUnclassifiedGroup(caseId);
        if (!categoryGroups.contains(unclassifiedGroup)) {
            categoryGroups.add(unclassifiedGroup);
        }

        log.info("No available group with capacity for category {}, using Unclassified group in case {}", category,
                caseId);

        return unclassifiedGroup;
    }

    /**
     * Get effective page count including pages added during current operation.
     */
    private int getEffectivePageCount(DocumentGroup group, Map<String, Integer> pagesAddedToGroup) {
        int dbPageCount = group.getTotalPages() != null ? group.getTotalPages() : 0;
        int addedPageCount = pagesAddedToGroup.getOrDefault(group.getId(), 0);
        return dbPageCount + addedPageCount;
    }

    private DocumentCategory getPageCategory(DocumentPage page) {
        DocumentType docType = page.getDetectedDocumentType();
        if (docType == null || docType == DocumentType.UNCLASSIFIED || docType == DocumentType.ADDITIONAL_DOCUMENT) {
            return DocumentCategory.UNCLASSIFIED;
        }
        return docType.getCategory();
    }

    /**
     * Handle fallback pages when GroupingRule returns null key. Creates a group using
     * DocumentType-based naming pattern.
     */
    private List<DocumentGroup> assignFallbackPages(String caseId, DocumentType documentType,
            List<DocumentPage> fallbackPages, GroupingRule rule, Map<DocumentType, List<DocumentGroup>> groupsByType,
            Map<String, Integer> pagesAddedToGroup, Map<String, String> groupKeyMap, Set<String> knownGroupNames) {

        List<DocumentGroup> affectedGroups = new ArrayList<>();
        List<DocumentGroup> typeGroups = groupsByType.computeIfAbsent(documentType, k -> new ArrayList<>());

        // Group fallback pages by 'who' to ensure role isolation when role is known
        // Pages without 'who' will be grouped by DocumentType only
        Map<String, List<DocumentPage>> fallbackByKey = new HashMap<>();
        for (DocumentPage page : fallbackPages) {
            String who = page.getWho();
            // If who is known, include it in key; otherwise just use DOCTYPE
            String fallbackKey = (who != null && !who.isBlank())
                    ? "WHO:" + GroupingRule.normalizeForGrouping(who) + "|DOCTYPE:" + documentType.name()
                    : "DOCTYPE:" + documentType.name();
            fallbackByKey.computeIfAbsent(fallbackKey, k -> new ArrayList<>()).add(page);
        }

        for (Map.Entry<String, List<DocumentPage>> keyEntry : fallbackByKey.entrySet()) {
            String fallbackKey = keyEntry.getKey();
            List<DocumentPage> keyPages = keyEntry.getValue();

            // Sort pages using rule's comparator
            keyPages.sort(rule.getOrderingComparator());

            // Find or create group for fallback key
            DocumentGroup group = findOrCreateGroupForKey(caseId, documentType, fallbackKey, keyPages, rule, typeGroups,
                    pagesAddedToGroup, groupKeyMap, knownGroupNames);

            // Assign pages respecting capacity
            int assigned = 0;
            while (assigned < keyPages.size()) {
                int pageCount = getEffectivePageCount(group, pagesAddedToGroup);
                int availableSlots = MAX_PAGES_PER_GROUP - pageCount;

                if (availableSlots <= 0) {
                    List<DocumentPage> remainingPages = keyPages.subList(assigned, keyPages.size());
                    group = createGroupForKey(caseId, documentType, fallbackKey, remainingPages, rule, typeGroups,
                            knownGroupNames);
                    groupKeyMap.put(group.getId(), fallbackKey);
                    availableSlots = MAX_PAGES_PER_GROUP;
                }

                int toAssign = Math.min(availableSlots, keyPages.size() - assigned);
                List<DocumentPage> batch = keyPages.subList(assigned, assigned + toAssign);
                documentPageService.assignPagesToGroup(batch, group);
                pagesAddedToGroup.merge(group.getId(), toAssign, Integer::sum);
                affectedGroups.add(group);
                assigned += toAssign;
            }
        }

        return affectedGroups;
    }

    /**
     * Load existing groups by DocumentType, supporting multiple groups per type. Groups
     * are sorted by name to ensure consistent ordering.
     */
    private Map<DocumentType, List<DocumentGroup>> loadExistingGroupsByTypeMultiple(String caseId) {
        Map<DocumentType, List<DocumentGroup>> groupsByType = new HashMap<>();
        List<DocumentGroup> allGroups = new ArrayList<>(documentGroupRepository.findByCaseId(caseId));

        // Sort by group name to maintain consistent order
        allGroups.sort((g1, g2) -> {
            String name1 = g1.getGroupName() != null ? g1.getGroupName() : "";
            String name2 = g2.getGroupName() != null ? g2.getGroupName() : "";
            return name1.compareTo(name2);
        });

        for (DocumentGroup group : allGroups) {
            if (documentGroupService.isUnclassifiedGroup(group)) {
                continue;
            }

            // Try to determine DocumentType from group's pages (via mapping table)
            List<DocumentPage> groupPages = pageGroupMappingRepository.findPagesByGroupIdOrdered(group.getId());
            if (!groupPages.isEmpty()) {
                DocumentType docType = groupPages.get(0).getDetectedDocumentType();
                if (docType != null) {
                    groupsByType.computeIfAbsent(docType, k -> new ArrayList<>()).add(group);
                }
            }
        }
        return groupsByType;
    }

    /**
     * @deprecated Use loadExistingGroupsByTypeMultiple instead. Load existing groups by
     * category, supporting multiple groups per category.
     */
    @Deprecated
    private Map<DocumentCategory, List<DocumentGroup>> loadExistingGroupsByCategoryMultiple(String caseId) {
        Map<DocumentCategory, List<DocumentGroup>> groupsByCategory = new HashMap<>();
        List<DocumentGroup> allGroups = new ArrayList<>(documentGroupRepository.findByCaseId(caseId));

        // Sort by group name to maintain consistent order
        allGroups.sort((g1, g2) -> {
            String name1 = g1.getGroupName() != null ? g1.getGroupName() : "";
            String name2 = g2.getGroupName() != null ? g2.getGroupName() : "";
            return name1.compareTo(name2);
        });

        for (DocumentGroup group : allGroups) {
            DocumentCategory category = group.getSuggestedCategory();
            if (category != null && !documentGroupService.isUnclassifiedGroup(group)) {
                groupsByCategory.computeIfAbsent(category, k -> new ArrayList<>()).add(group);
            }
        }
        return groupsByCategory;
    }

    // ========== Legacy Segment-based Methods (for backward compatibility) ==========

    /**
     * Create groups from page segments and assign pages. Now uses DocumentType-based
     * grouping with Who_DocumentType_MostRecentDate naming.
     * @param caseId Legal case ID
     * @param segments List of page segments to group
     * @return List of created/updated groups with assigned pages
     */
    @Transactional
    public List<DocumentGroup> createGroupsFromSegments(String caseId, List<PageSegment> segments) {
        if (segments == null || segments.isEmpty()) {
            log.warn("No segments provided for grouping in case {}", caseId);
            return List.of();
        }

        log.info("Creating groups from {} segments for case {}", segments.size(), caseId);

        // Get existing groups for the case - map by DocumentType (via mapping table)
        Map<DocumentType, DocumentGroup> existingGroups = new HashMap<>();
        for (DocumentGroup group : documentGroupRepository.findByCaseId(caseId)) {
            List<DocumentPage> groupPages = pageGroupMappingRepository.findPagesByGroupIdOrdered(group.getId());
            if (!groupPages.isEmpty()) {
                DocumentType docType = groupPages.get(0).getDetectedDocumentType();
                if (docType != null && !existingGroups.containsKey(docType)) {
                    existingGroups.put(docType, group);
                }
            }
        }

        List<DocumentGroup> affectedGroups = new ArrayList<>();

        for (PageSegment segment : segments) {
            DocumentGroup group = findOrCreateGroupForSegment(caseId, segment, existingGroups);
            assignSegmentPagesToGroup(segment, group);
            affectedGroups.add(group);
        }

        log.info("Created/updated {} groups for case {}", affectedGroups.size(), caseId);
        return affectedGroups.stream().distinct().toList();
    }

    /**
     * Find existing group or create new one for a segment. Groups are organized by
     * DocumentType with Who_DocumentType_MostRecentDate naming.
     */
    private DocumentGroup findOrCreateGroupForSegment(String caseId, PageSegment segment,
            Map<DocumentType, DocumentGroup> existingGroups) {

        DocumentType documentType = segment.getDocumentType();

        // Handle unclassified segments
        if (segment.isUnclassified() || documentType == null || documentType == DocumentType.UNCLASSIFIED
                || documentType == DocumentType.ADDITIONAL_DOCUMENT) {
            return documentGroupService.findOrCreateUnclassifiedGroup(caseId);
        }

        // Check for existing group with matching DocumentType
        DocumentGroup existingGroup = existingGroups.get(documentType);
        if (existingGroup != null) {
            log.debug("Using existing group {} for DocumentType {}", existingGroup.getId(), documentType);
            return existingGroup;
        }

        // Get GroupingRule for this type to generate proper name
        GroupingRule rule = groupingRuleRegistry.getRuleForType(documentType);

        // Fetch pages for naming (need to fetch actual DocumentPage entities)
        List<DocumentPage> segmentPages = segment.getPageIds()
            .stream()
            .map(pageId -> documentPageRepository.findById(pageId).orElse(null))
            .filter(p -> p != null)
            .toList();

        // Determine the group role by aggregating 'who' from pages
        String role = determineGroupRole(segmentPages);

        // Generate group name using pattern: role_documentType_MMYY
        String groupName;
        if (!segmentPages.isEmpty()) {
            groupName = rule.generateGroupName(segmentPages, documentType, role);
        }
        else {
            groupName = documentType.getCamelCaseName();
        }
        groupName = ensureUniqueGroupName(caseId, groupName);

        // Get category for database storage (required field)
        DocumentCategory category = documentType.getCategory();

        DocumentGroup newGroup = documentGroupService.createGroup(caseId, groupName, category, documentType,
                segment.getAverageConfidence(), segment.getReasoning(), shouldRecommendMerge(segment),
                "Suggested based on page-level classification", null);

        // Set the aggregated role on the group and save
        if (role != null) {
            newGroup.setRole(role);
            documentGroupRepository.save(newGroup);
        }

        // Add to cache for reuse
        existingGroups.put(documentType, newGroup);

        log.info("Created new group '{}' for DocumentType {} with role '{}' in case {}", newGroup.getId(), documentType,
                role, caseId);

        return newGroup;
    }

    /**
     * Generate group name from document type and segment info.
     */
    private String generateGroupName(DocumentType documentType, PageSegment segment) {
        String baseName = documentType.getDisplayName();

        // Add date suffix if available
        if (segment.getDetectedDate() != null && !segment.getDetectedDate().isBlank()) {
            return baseName + " (" + segment.getDetectedDate() + ")";
        }

        return baseName;
    }

    /**
     * Determine if merge should be recommended for a segment.
     */
    private boolean shouldRecommendMerge(PageSegment segment) {
        // Recommend merge for multi-page segments with high confidence
        return segment.getPageCount() > 1 && segment.isHighConfidence();
    }

    /**
     * Assign pages from a segment to a group.
     */
    private void assignSegmentPagesToGroup(PageSegment segment, DocumentGroup group) {
        if (segment.getPageIds() == null || segment.getPageIds().isEmpty()) {
            log.warn("Segment has no page IDs, skipping assignment");
            return;
        }

        log.debug("Assigning {} pages to group {}", segment.getPageIds().size(), group.getId());

        // Fetch the actual DocumentPage entities
        List<DocumentPage> pages = segment.getPageIds()
            .stream()
            .map(pageId -> documentPageRepository.findById(pageId).orElse(null))
            .filter(p -> p != null)
            .toList();

        if (pages.isEmpty()) {
            log.warn("No valid pages found for segment, skipping assignment");
            return;
        }

        // Use DocumentPageService to assign pages (handles order indices and page counts)
        documentPageService.assignPagesToGroup(pages, group);

        log.debug("Assigned {} pages to group {}", pages.size(), group.getId());
    }

    /**
     * Split a segment into multiple groups at specified page boundaries. Used when user
     * manually identifies document boundaries within a segment.
     * @param caseId Legal case ID
     * @param segment Original segment to split
     * @param splitAtIndices Page indices where new groups should start
     * @return List of groups created from the split
     */
    @Transactional
    public List<DocumentGroup> splitSegmentAtBoundaries(String caseId, PageSegment segment,
            List<Integer> splitAtIndices) {

        if (splitAtIndices == null || splitAtIndices.isEmpty()) {
            // No split needed, treat as single segment
            return createGroupsFromSegments(caseId, List.of(segment));
        }

        log.info("Splitting segment at boundaries: {} for case {}", splitAtIndices, caseId);

        List<PageSegment> splitSegments = new ArrayList<>();
        List<String> currentPageIds = new ArrayList<>();
        List<Integer> currentPageIndices = new ArrayList<>();

        for (int i = 0; i < segment.getPageIds().size(); i++) {
            int pageIndex = segment.getPageIndices().get(i);

            // Check if this is a split point
            if (splitAtIndices.contains(pageIndex) && !currentPageIds.isEmpty()) {
                // Create segment from accumulated pages
                splitSegments.add(createSubSegment(segment, currentPageIds, currentPageIndices));
                currentPageIds = new ArrayList<>();
                currentPageIndices = new ArrayList<>();
            }

            currentPageIds.add(segment.getPageIds().get(i));
            currentPageIndices.add(pageIndex);
        }

        // Add final segment
        if (!currentPageIds.isEmpty()) {
            splitSegments.add(createSubSegment(segment, currentPageIds, currentPageIndices));
        }

        log.info("Split segment into {} sub-segments", splitSegments.size());

        return createGroupsFromSegments(caseId, splitSegments);
    }

    /**
     * Create a sub-segment from a portion of an original segment.
     */
    private PageSegment createSubSegment(PageSegment original, List<String> pageIds, List<Integer> pageIndices) {

        return PageSegment.builder()
            .sourceDocumentId(original.getSourceDocumentId())
            .pageIds(new ArrayList<>(pageIds))
            .pageIndices(new ArrayList<>(pageIndices))
            .documentType(original.getDocumentType())
            .averageConfidence(original.getAverageConfidence())
            .reasoning(original.getReasoning())
            .detectedDate(original.getDetectedDate())
            .build();
    }

}
