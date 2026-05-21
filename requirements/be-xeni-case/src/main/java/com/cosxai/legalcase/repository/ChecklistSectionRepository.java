package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.ChecklistSection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for ChecklistSection entities.
 */
public interface ChecklistSectionRepository extends JpaRepository<ChecklistSection, String> {

    List<ChecklistSection> findByChecklistIdOrderBySectionOrder(String checklistId);

    Optional<ChecklistSection> findByChecklistIdAndSectionKey(String checklistId, String sectionKey);

}
