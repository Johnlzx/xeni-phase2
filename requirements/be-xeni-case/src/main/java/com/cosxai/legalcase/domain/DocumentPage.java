package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.dto.preclassify.PersonIdentity;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Type;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Represents a single page extracted from a multi-page document.
 *
 * DocumentPages store page images persistently in storage, enabling: - Page-level preview
 * with thumbnails - Drag-drop reordering within groups - Merge to single PDF for UK gov
 * submission
 *
 * Each page maintains a reference to its source document and can be assigned to a
 * DocumentGroup for organization and merge ordering.
 */
@Entity
@Table(name = "document_pages", schema = "legalcase")
@Getter
@Setter
@ToString(exclude = { "sourceDocument", "assignedGroup" })
@EqualsAndHashCode(callSuper = true, exclude = { "sourceDocument", "assignedGroup" })
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentPage extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    /**
     * Reference to the original uploaded document
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_document_id", nullable = false)
    @JsonIgnore
    private CaseDocument sourceDocument;

    /**
     * 0-indexed position in the source file
     */
    @Column(name = "page_index", nullable = false)
    private Integer pageIndex;

    /**
     * Storage ID for the full-size page image
     */
    @Column(name = "storage_id", nullable = false)
    private String storageId;

    /**
     * Storage ID for the thumbnail image (smaller for UI display)
     */
    @Column(name = "thumbnail_storage_id")
    private String thumbnailStorageId;

    /**
     * Type of source document the page was extracted from
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false)
    private SourceType sourceType;

    /**
     * Which group this page belongs to for organization.
     * @deprecated Use PageGroupMapping for group assignments. This legacy FK will be
     * removed. For primary group, use getPrimaryGroup() which reads from
     * PageGroupMapping.
     */
    @Deprecated(forRemoval = true)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_group_id")
    @JsonIgnore
    private DocumentGroup assignedGroup;

    /**
     * Position within the group for merge ordering.
     * @deprecated Use PageGroupMapping.orderIndex for page ordering. This legacy field
     * will be removed. For order index, use getEffectiveOrderIndex() which reads from
     * PageGroupMapping.
     */
    @Deprecated(forRemoval = true)
    @Column(name = "group_order_index")
    private Integer groupOrderIndex;

    // === Page-Level Classification Fields ===

    /**
     * Detected document type for this page (from page-level classification). May differ
     * from sourceDocument.documentType for multi-type PDFs.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "detected_document_type")
    private DocumentType detectedDocumentType;

    /**
     * Classification confidence for this specific page (0.0-1.0).
     */
    @Column(name = "classification_confidence")
    private Double classificationConfidence;

    /**
     * AI reasoning for the classification decision.
     */
    @Column(name = "classification_reasoning", length = 500)
    private String classificationReasoning;

    /**
     * Whether this page represents a document boundary (start of new document). True when
     * AI detects this page begins a new document within a multi-document PDF.
     */
    @Column(name = "is_document_boundary")
    @Builder.Default
    private Boolean isDocumentBoundary = Boolean.FALSE;

    /**
     * Detected date/period from page content (for ordering). Format examples: "2025-01",
     * "January 2025", "2025-01-15"
     */
    @Column(name = "detected_date")
    private String detectedDate;

    /**
     * Brief summary of page content for LLM-based sorting. Example: "Barclays Bank
     * Statement, January 2025, page 1 of 3"
     */
    @Column(name = "brief_summary", length = 200)
    private String briefSummary;

    /**
     * Total number of pages in the source document. Used to determine if page suffix
     * should be added to display label. Single-page documents (totalPagesInSource=1)
     * don't need "_001" suffix.
     */
    @Column(name = "total_pages_in_source")
    @Builder.Default
    private Integer totalPagesInSource = 1;

    // === Person Identity Fields (for IDENTITY documents) ===

    /**
     * Full name of the person on this identity document. Only populated for IDENTITY
     * category documents (Passport, BRP, National ID). Format: "Given Names Surname"
     * (e.g., "ZHANG XUN")
     */
    @Column(name = "person_name")
    private String personName;

    /**
     * Document number (passport number, ID number). Primary identifier for person
     * disambiguation.
     */
    @Column(name = "person_document_number", length = 50)
    private String personDocumentNumber;

    /**
     * Date of birth of the person on this identity document. Format: DD-MM-YYYY (e.g.,
     * "15-01-1990")
     */
    @Column(name = "person_date_of_birth", length = 20)
    private String personDateOfBirth;

    /**
     * Nationality of the person on this identity document. As shown on document (e.g.,
     * "British Citizen", "China")
     */
    @Column(name = "person_nationality", length = 100)
    private String personNationality;

    // === Financial/Employment Metadata Fields ===

    /**
     * Account holder name from bank statement documents. Used for fine-grained grouping:
     * statements with same holder + account + bank are grouped together.
     */
    @Column(name = "account_holder_name")
    private String accountHolderName;

    /**
     * Account number from bank statement documents. Primary discriminator for bank
     * statement grouping.
     */
    @Column(name = "account_number", length = 100)
    private String accountNumber;

    /**
     * Issuing bank or building society name. Used together with account number for bank
     * statement grouping.
     */
    @Column(name = "bank_name")
    private String bankName;

    /**
     * Employer/company name from payslip documents. Used for fine-grained grouping:
     * payslips with same employer + employee are grouped together.
     */
    @Column(name = "employer_name")
    private String employerName;

    /**
     * Employee name from payslip documents. Used together with employer name for payslip
     * grouping.
     */
    @Column(name = "employee_name")
    private String employeeName;

    // === Classification Metadata JSON ===

    /**
     * Classification metadata stored as JSON. Contains: who, accountHolderName,
     * accountNumber, bankName, employerName, employeeName. New data is written to this
     * JSON field; legacy columns above are read as fallback.
     *
     * Schema: { "who": "applicant", "accountHolderName": "John Smith", "accountNumber":
     * "12345678", "bankName": "Barclays", "employerName": "Acme Corp", "employeeName":
     * "John Smith" }
     */
    @Type(JsonType.class)
    @Column(name = "classification_metadata", columnDefinition = "jsonb")
    private Map<String, Object> classificationMetadata;

    // === Page Move Status Fields ===

    /**
     * Move status for pending confirmation workflow. NONE: normal state, CLASSIFYING:
     * during classification process
     * @deprecated PENDING_IN and MOVED_OUT are now tracked via
     * PageGroupMapping.moveStatus. Only NONE and CLASSIFYING are still used on
     * DocumentPage level. Cross-group moves no longer create duplicate pages.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "move_status", nullable = false)
    @Builder.Default
    @Deprecated
    private PageMoveStatus moveStatus = PageMoveStatus.NONE;

    /**
     * Original group ID before move (for revert functionality).
     * @deprecated Move tracking is now on PageGroupMapping.sourceMapping. This field will
     * be removed after migration.
     */
    @Deprecated(forRemoval = true)
    @Column(name = "previous_group_id", length = 36)
    private String previousGroupId;

    /**
     * Original order index before move (for revert to exact position).
     * @deprecated Move tracking is now on PageGroupMapping.previousOrderIndex. This field
     * will be removed after migration.
     */
    @Deprecated(forRemoval = true)
    @Column(name = "previous_order_index")
    private Integer previousOrderIndex;

    /**
     * Target group ID for MOVED_OUT pages (shows where page was moved to).
     * @deprecated MOVED_OUT status is no longer used. Moves are tracked via
     * PageGroupMapping. This field will be removed after migration.
     */
    @Deprecated(forRemoval = true)
    @Column(name = "target_group_id", length = 36)
    private String targetGroupId;

    // === Source File Metadata ===

    /**
     * Original filename of the uploaded source file. Preserved from storage service for
     * context in AI classification and auto-renaming.
     */
    @Column(name = "source_original_name")
    private String sourceOriginalName;

    /**
     * Relative path from folder upload (e.g., "subfolder/document.pdf"). Preserved from
     * storage service for semantic context analysis and grouping.
     */
    @Column(name = "source_relative_path")
    private String sourceRelativePath;

    // === Transient Fields (not persisted) ===

    /**
     * Temporal download URL for the page image. Pre-loaded during extraction phase from
     * storage service response. Used by classification service to avoid redundant storage
     * API calls. Not persisted - only lives in memory during the workflow.
     */
    @Transient
    private String temporalUrl;

    /**
     * All group mappings for this page (new 1:N model). A page can belong to multiple
     * groups: one primary + zero or more secondary (compound).
     */
    @OneToMany(mappedBy = "page", fetch = FetchType.LAZY)
    @Builder.Default
    private List<PageGroupMapping> groupMappings = new ArrayList<>();

    /**
     * Source type indicating how the page was extracted
     */
    public enum SourceType {

        /**
         * Page extracted from a PDF document
         */
        PDF_PAGE("PDF Page"),

        /**
         * Page extracted from a Word document
         */
        WORD_PAGE("Word Page"),

        /**
         * Sheet extracted from an Excel spreadsheet
         */
        EXCEL_SHEET("Excel Sheet"),

        /**
         * Page rendered from a CSV file
         */
        CSV_PAGE("CSV Page"),

        /**
         * Page rendered from an email (.eml) file
         */
        EML_PAGE("Email Page"),

        /**
         * Standalone image file (no extraction needed)
         */
        STANDALONE_IMAGE("Image");

        private final String displayName;

        SourceType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

    }

    // === Helper Methods ===

    /**
     * Get the source document's filename
     */
    public String getSourceFileName() {
        return sourceDocument != null ? sourceDocument.getTitle() : null;
    }

    /**
     * Get the source document ID
     */
    public String getSourceDocumentId() {
        return sourceDocument != null ? sourceDocument.getId() : null;
    }

    /**
     * Get the source document's storage ID
     */
    public String getSourceDocumentStorageId() {
        return sourceDocument != null ? sourceDocument.getStorageId() : null;
    }

    /**
     * Get the assigned group ID
     */
    public String getAssignedGroupId() {
        return assignedGroup != null ? assignedGroup.getId() : null;
    }

    /**
     * Check if this page is assigned to a group
     */
    public boolean isAssignedToGroup() {
        return assignedGroup != null;
    }

    /**
     * Create a display label combining source filename and 3-digit page sequence. Format
     * for multi-page: "{baseFileName}_{pageIndex}.pdf" (e.g., "passport_001.pdf") Format
     * for single-page: "{baseFileName}.pdf" (e.g., "passport.pdf")
     *
     * Single-page detection: - STANDALONE_IMAGE source type is always single-page -
     * totalPagesInSource == 1 means the source document has only one page
     */
    public String getDisplayLabel() {
        String fileName = getSourceFileName();
        String baseName = fileName != null ? removeExtension(fileName) : "page";

        // Skip page suffix for single-page documents
        if (sourceType == SourceType.STANDALONE_IMAGE || (totalPagesInSource != null && totalPagesInSource == 1)) {
            return baseName + ".pdf";
        }

        return String.format("%s_%03d.pdf", baseName, pageIndex + 1);
    }

    /**
     * Normalize a string for grouping key comparison. Applies Unicode NFC normalization,
     * Locale.ROOT uppercase, trim, and whitespace collapsing. Returns fallback for
     * null/blank input.
     */
    private static String normalizeForGrouping(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String nfc = Normalizer.normalize(value, Normalizer.Form.NFC);
        return nfc.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /**
     * Remove file extension from filename.
     */
    private String removeExtension(String fileName) {
        int lastDot = fileName.lastIndexOf('.');
        return lastDot > 0 ? fileName.substring(0, lastDot) : fileName;
    }

    // === Classification Helper Methods ===

    /**
     * Check if this page has been classified at page-level.
     */
    public boolean isClassified() {
        return detectedDocumentType != null;
    }

    /**
     * Check if this is a high-confidence classification (>= 0.7).
     */
    public boolean isHighConfidence() {
        return classificationConfidence != null && classificationConfidence >= 0.7;
    }

    /**
     * Check if this page could not be classified (OTHER with low confidence).
     */
    public boolean isUnclassified() {
        return detectedDocumentType == DocumentType.ADDITIONAL_DOCUMENT
                && (classificationConfidence == null || classificationConfidence < 0.5);
    }

    /**
     * Get the effective document type (detected type or fallback to source document
     * type).
     */
    public DocumentType getEffectiveDocumentType() {
        if (detectedDocumentType != null) {
            return detectedDocumentType;
        }
        return sourceDocument != null ? sourceDocument.getDocumentType() : null;
    }

    // === Person Identity Helper Methods ===

    /**
     * Get person identity information from this page. Returns null if no person identity
     * information is stored.
     */
    public PersonIdentity getPersonIdentity() {
        if (personName == null && personDocumentNumber == null) {
            return null;
        }
        return PersonIdentity.builder()
            .personName(personName)
            .documentNumber(personDocumentNumber)
            .dateOfBirth(personDateOfBirth)
            .nationality(personNationality)
            .build();
    }

    /**
     * Set person identity information for this page. Only relevant for IDENTITY category
     * documents.
     * @param identity Person identity to set, or null to clear
     */
    public void setPersonIdentity(PersonIdentity identity) {
        if (identity == null) {
            this.personName = null;
            this.personDocumentNumber = null;
            this.personDateOfBirth = null;
            this.personNationality = null;
        }
        else {
            this.personName = identity.getPersonName();
            this.personDocumentNumber = identity.getDocumentNumber();
            this.personDateOfBirth = identity.getDateOfBirth();
            this.personNationality = identity.getNationality();
        }
    }

    /**
     * Check if this page has person identity information.
     */
    public boolean hasPersonIdentity() {
        return personName != null || personDocumentNumber != null;
    }

    // === Financial/Employment Identity Helper Methods ===

    /**
     * Compute a grouping key for bank statement documents. Format:
     * "ACCT:HOLDER|NUMBER|BANK" (normalized, uppercase, trimmed). Returns null if
     * insufficient data for grouping. Uses effective getters that prioritize JSON
     * metadata over legacy columns.
     */
    public String getFinancialIdentityKey() {
        String effectiveAccountNumber = getEffectiveAccountNumber();
        if (effectiveAccountNumber == null || effectiveAccountNumber.isBlank()) {
            return null;
        }
        String effectiveHolder = getEffectiveAccountHolderName();
        String effectiveBank = getEffectiveBankName();

        String holder = normalizeForGrouping(effectiveHolder, "UNKNOWN");
        String number = normalizeForGrouping(effectiveAccountNumber, "").replace(" ", "");
        String bank = normalizeForGrouping(effectiveBank, "UNKNOWN");
        return "ACCT:" + holder + "|" + number + "|" + bank;
    }

    /**
     * Compute a grouping key for payslip documents. Format: "EMP:EMPLOYEE|EMPLOYER"
     * (normalized, uppercase, trimmed). Returns null if insufficient data for grouping.
     * Uses effective getters that prioritize JSON metadata over legacy columns.
     */
    public String getEmploymentIdentityKey() {
        String effectiveEmployee = getEffectiveEmployeeName();
        if (effectiveEmployee == null || effectiveEmployee.isBlank()) {
            return null;
        }
        String effectiveEmployer = getEffectiveEmployerName();

        String employee = normalizeForGrouping(effectiveEmployee, "");
        String employer = normalizeForGrouping(effectiveEmployer, "UNKNOWN");
        return "EMP:" + employee + "|" + employer;
    }

    /**
     * Check if this page has financial metadata (bank statement info).
     */
    public boolean hasFinancialMetadata() {
        String effectiveAccountNumber = getEffectiveAccountNumber();
        return effectiveAccountNumber != null && !effectiveAccountNumber.isBlank();
    }

    /**
     * Check if this page has employment metadata (payslip info).
     */
    public boolean hasEmploymentMetadata() {
        return getEffectiveEmployeeName() != null && !getEffectiveEmployeeName().isBlank();
    }

    // === Classification Metadata JSON Helper Methods ===

    /**
     * Get the role of the document owner (applicant, sponsor, dependant, adviser).
     * @return Role from classification metadata, or null if not set
     */
    public String getWho() {
        if (classificationMetadata != null && classificationMetadata.containsKey("who")) {
            return (String) classificationMetadata.get("who");
        }
        return null;
    }

    /**
     * Set the classification metadata JSON.
     * @param metadata Map containing classification metadata
     */
    public void setClassificationMetadata(Map<String, Object> metadata) {
        this.classificationMetadata = metadata;
    }

    /**
     * Get classification metadata, creating a new map if null.
     * @return The classification metadata map
     */
    public Map<String, Object> getClassificationMetadata() {
        return classificationMetadata;
    }

    /**
     * Get effective account holder name (JSON first, fallback to legacy column).
     */
    public String getEffectiveAccountHolderName() {
        if (classificationMetadata != null && classificationMetadata.containsKey("accountHolderName")) {
            return (String) classificationMetadata.get("accountHolderName");
        }
        return accountHolderName;
    }

    /**
     * Get effective account number (JSON first, fallback to legacy column).
     */
    public String getEffectiveAccountNumber() {
        if (classificationMetadata != null && classificationMetadata.containsKey("accountNumber")) {
            return (String) classificationMetadata.get("accountNumber");
        }
        return accountNumber;
    }

    /**
     * Get effective bank name (JSON first, fallback to legacy column).
     */
    public String getEffectiveBankName() {
        if (classificationMetadata != null && classificationMetadata.containsKey("bankName")) {
            return (String) classificationMetadata.get("bankName");
        }
        return bankName;
    }

    /**
     * Get effective employer name (JSON first, fallback to legacy column).
     */
    public String getEffectiveEmployerName() {
        if (classificationMetadata != null && classificationMetadata.containsKey("employerName")) {
            return (String) classificationMetadata.get("employerName");
        }
        return employerName;
    }

    /**
     * Get effective employee name (JSON first, fallback to legacy column).
     */
    public String getEffectiveEmployeeName() {
        if (classificationMetadata != null && classificationMetadata.containsKey("employeeName")) {
            return (String) classificationMetadata.get("employeeName");
        }
        return employeeName;
    }

    // === Move Status Helper Methods ===

    /**
     * Check if this page is in a pending move state.
     */
    public boolean isPendingMove() {
        return moveStatus == PageMoveStatus.PENDING_IN;
    }

    /**
     * Check if this page has been moved out (placeholder).
     */
    public boolean isMovedOut() {
        return moveStatus == PageMoveStatus.MOVED_OUT;
    }

    /**
     * Check if this page is in normal (confirmed) state.
     */
    public boolean isNormalState() {
        return moveStatus == PageMoveStatus.NONE;
    }

    /**
     * Check if this page can be reverted (only PENDING_IN pages with previous location).
     */
    public boolean canRevert() {
        return moveStatus == PageMoveStatus.PENDING_IN && previousGroupId != null;
    }

    /**
     * Clear move status and related fields (used after confirmation or revert).
     */
    public void clearMoveStatus() {
        this.moveStatus = PageMoveStatus.NONE;
        this.previousGroupId = null;
        this.previousOrderIndex = null;
        this.targetGroupId = null;
    }

    /**
     * Set up page for pending move into target group.
     * @param sourceGroupId the group this page is moving from
     * @param sourceOrderIndex the original position in the source group
     */
    public void markAsPendingIn(String sourceGroupId, Integer sourceOrderIndex) {
        this.moveStatus = PageMoveStatus.PENDING_IN;
        this.previousGroupId = sourceGroupId;
        this.previousOrderIndex = sourceOrderIndex;
        // isNew is now represented by PENDING_IN status
    }

    /**
     * Set up page as moved out placeholder in source group. Clears
     * previousGroupId/previousOrderIndex as they are only relevant for PENDING_IN pages.
     * @param targetGroupId the group this page is moving to
     */
    public void markAsMovedOut(String targetGroupId) {
        this.moveStatus = PageMoveStatus.MOVED_OUT;
        this.targetGroupId = targetGroupId;
        // Clear previous group info - only relevant for PENDING_IN state
        this.previousGroupId = null;
        this.previousOrderIndex = null;
    }

    // === Group Mapping Helper Methods ===

    /**
     * Get the primary group mapping for this page. Returns null if no primary mapping
     * exists.
     */
    public PageGroupMapping getPrimaryMapping() {
        if (groupMappings == null || groupMappings.isEmpty()) {
            return null;
        }
        return groupMappings.stream().filter(PageGroupMapping::isPrimaryMapping).findFirst().orElse(null);
    }

    /**
     * Get the primary group ID for this page. Returns null if no primary mapping exists.
     */
    public String getPrimaryGroupId() {
        PageGroupMapping primary = getPrimaryMapping();
        return primary != null ? primary.getGroupId() : null;
    }

    /**
     * Get the primary group for this page. Returns null if no primary mapping exists.
     */
    public DocumentGroup getPrimaryGroup() {
        PageGroupMapping primary = getPrimaryMapping();
        return primary != null ? primary.getGroup() : null;
    }

    /**
     * Check if this page has a primary group assignment.
     */
    public boolean hasPrimaryGroup() {
        return getPrimaryMapping() != null;
    }

    /**
     * Get all secondary (non-primary) group mappings. These represent compound document
     * references.
     */
    public List<PageGroupMapping> getSecondaryMappings() {
        if (groupMappings == null || groupMappings.isEmpty()) {
            return List.of();
        }
        return groupMappings.stream().filter(PageGroupMapping::isSecondaryMapping).toList();
    }

    // === Computed Properties (Migration Bridge) ===

    /**
     * Get the effective group for this page. Prefers primary mapping over legacy
     * assignedGroup field.
     * @return Primary group from mapping, or legacy assignedGroup as fallback
     */
    @Transient
    public DocumentGroup getEffectiveGroup() {
        PageGroupMapping primary = getPrimaryMapping();
        return primary != null ? primary.getGroup() : assignedGroup;
    }

    /**
     * Get the effective group ID for this page. Prefers primary mapping over legacy
     * assignedGroup field.
     * @return Primary group ID from mapping, or legacy assignedGroupId as fallback
     */
    @Transient
    public String getEffectiveGroupId() {
        PageGroupMapping primary = getPrimaryMapping();
        if (primary != null) {
            return primary.getGroupId();
        }
        return assignedGroup != null ? assignedGroup.getId() : null;
    }

    /**
     * Get the effective order index for this page in its primary group. Prefers mapping
     * orderIndex over legacy groupOrderIndex field.
     * @return Order index from mapping, or legacy groupOrderIndex as fallback
     */
    @Transient
    public Integer getEffectiveOrderIndex() {
        PageGroupMapping primary = getPrimaryMapping();
        return primary != null ? primary.getOrderIndex() : groupOrderIndex;
    }

    /**
     * Check if this page has any pending mapping (for display purposes).
     * @return true if any mapping is in PENDING state
     */
    @Transient
    public boolean hasAnyPendingMapping() {
        if (groupMappings == null || groupMappings.isEmpty()) {
            return false;
        }
        return groupMappings.stream().anyMatch(PageGroupMapping::isPending);
    }

    /**
     * Get the pending mapping for this page (if any).
     * @return Pending mapping or null if none exists
     */
    @Transient
    public PageGroupMapping getPendingMapping() {
        if (groupMappings == null || groupMappings.isEmpty()) {
            return null;
        }
        return groupMappings.stream().filter(PageGroupMapping::isPending).findFirst().orElse(null);
    }

    /**
     * Check if this page can be reverted from a pending move. Uses mapping-level
     * canRevert check.
     * @return true if a pending mapping with source exists
     */
    @Transient
    public boolean canRevertMapping() {
        PageGroupMapping pending = getPendingMapping();
        return pending != null && pending.canRevert();
    }

}
