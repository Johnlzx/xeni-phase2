package com.cosxai.legalcase.dto.preclassify;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;

/**
 * Person identity information extracted from IDENTITY category documents. Used for
 * grouping documents by person to ensure different persons' identity documents are not
 * mixed in the same DocumentGroup.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonIdentity {

    /**
     * Full name as shown on the identity document. Format: "Given Names Surname" (e.g.,
     * "ZHANG XUN", "John Michael SMITH")
     */
    private String personName;

    /**
     * Document number (passport number, ID number). Primary identifier for person
     * disambiguation. Normalized: uppercase, no spaces (e.g., "E12345678")
     */
    private String documentNumber;

    /**
     * Date of birth from the identity document. Format: DD-MM-YYYY (e.g., "15-01-1990")
     */
    private String dateOfBirth;

    /**
     * Nationality/citizenship from the identity document. As shown on document (e.g.,
     * "British Citizen", "China")
     */
    private String nationality;

    /**
     * Check if this identity represents the same person as another. Uses document number
     * as primary key if available, falls back to name + DOB.
     * @param other The other person identity to compare
     * @return true if both identities likely represent the same person
     */
    public boolean isSamePerson(PersonIdentity other) {
        if (other == null) {
            return false;
        }

        // Primary match: document number (most reliable)
        if (hasDocumentNumber() && other.hasDocumentNumber()) {
            return Objects.equals(normalizeDocumentNumber(documentNumber),
                    normalizeDocumentNumber(other.documentNumber));
        }

        // Secondary match: name + DOB combination
        if (hasName() && other.hasName() && hasDateOfBirth() && other.hasDateOfBirth()) {
            return Objects.equals(normalizeName(personName), normalizeName(other.personName))
                    && Objects.equals(dateOfBirth, other.dateOfBirth);
        }

        // Insufficient data for reliable comparison
        return false;
    }

    /**
     * Check if document number is present and non-blank.
     */
    public boolean hasDocumentNumber() {
        return documentNumber != null && !documentNumber.isBlank();
    }

    /**
     * Check if person name is present and non-blank.
     */
    public boolean hasName() {
        return personName != null && !personName.isBlank();
    }

    /**
     * Check if date of birth is present and non-blank.
     */
    public boolean hasDateOfBirth() {
        return dateOfBirth != null && !dateOfBirth.isBlank();
    }

    /**
     * Check if this identity has enough data for person comparison. Valid if it has
     * document number OR both name and DOB.
     */
    public boolean isValid() {
        return hasDocumentNumber() || (hasName() && hasDateOfBirth());
    }

    /**
     * Normalize document number for comparison. Applies Unicode NFC normalization,
     * removes whitespace, and converts to uppercase using Locale.ROOT.
     */
    private String normalizeDocumentNumber(String docNumber) {
        if (docNumber == null) {
            return null;
        }
        String nfc = Normalizer.normalize(docNumber, Normalizer.Form.NFC);
        return nfc.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    /**
     * Normalize name for comparison. Applies Unicode NFC normalization, collapses
     * multiple spaces, trims, and converts to uppercase using Locale.ROOT.
     */
    private String normalizeName(String name) {
        if (name == null) {
            return null;
        }
        String nfc = Normalizer.normalize(name, Normalizer.Form.NFC);
        return nfc.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    @Override
    public String toString() {
        return String.format("PersonIdentity{name='%s', docNumber='%s', dob='%s', nationality='%s'}", personName,
                documentNumber, dateOfBirth, nationality);
    }

}
