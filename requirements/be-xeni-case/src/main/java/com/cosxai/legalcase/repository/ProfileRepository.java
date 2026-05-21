package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.Profile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository for Profile entities
 */
@Repository
public interface ProfileRepository extends JpaRepository<Profile, String> {

    /**
     * Find profile by case ID
     * @param caseId Case ID
     * @return Profile if found
     */
    @Query("SELECT p FROM Profile p WHERE p.legalCase.id = :caseId")
    Optional<Profile> findByCaseId(@Param("caseId") String caseId);

    /**
     * Find profile by case ID with legal case eagerly loaded
     * @param caseId Case ID
     * @return Profile with eagerly loaded legal case if found
     */
    @Query("SELECT p FROM Profile p JOIN FETCH p.legalCase WHERE p.legalCase.id = :caseId")
    Optional<Profile> findByCaseIdWithLegalCase(@Param("caseId") String caseId);

    /**
     * Check if profile exists for a case
     * @param caseId Case ID
     * @return true if profile exists, false otherwise
     */
    @Query("SELECT COUNT(p) > 0 FROM Profile p WHERE p.legalCase.id = :caseId")
    boolean existsByCaseId(@Param("caseId") String caseId);

}