package com.medivault.repository;

import com.medivault.entity.MedicalRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring Data JPA repository for MedicalRecord.
 *
 * Spring auto-generates all CRUD methods at runtime.
 * Custom queries below are used by the timeline / trend endpoints.
 */
@Repository
public interface MedicalRecordRepository extends JpaRepository<MedicalRecord, Long> {

    /**
     * Returns all records ordered newest-first — used for the
     * Angular timeline component.
     */
    List<MedicalRecord> findAllByOrderByCreatedAtDesc();

    /**
     * Eagerly fetch markers in a single JOIN query to avoid N+1.
     * Used when the detail view needs the full record + all markers.
     */
    @Query("SELECT DISTINCT r FROM MedicalRecord r LEFT JOIN FETCH r.markers WHERE r.id = :id")
    java.util.Optional<MedicalRecord> findByIdWithMarkers(Long id);
}
