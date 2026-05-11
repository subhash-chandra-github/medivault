package com.medivault.entity;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Persists a single uploaded medical report.
 *
 * Relationships:
 *   MedicalRecord (1) ──► (*) MedicalMarker
 *
 * raw_json_data stores the full AI response string for auditability;
 * individual biomarkers are extracted into MedicalMarker rows.
 */
@Entity
@Table(name = "medical_records")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MedicalRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Patient name extracted by AI from the report header. */
    @Column(name = "patient_name", length = 200)
    private String patientName;

    /** Date printed on the lab report (may differ from upload date). */
    @Column(name = "report_date")
    private LocalDate reportDate;

    /** E.g. "Complete Blood Count", "Lipid Panel", "Thyroid Function". */
    @Column(name = "report_type", length = 300)
    private String reportType;

    /** Original filename as uploaded by the user. */
    @Column(name = "original_filename", length = 500)
    private String originalFilename;

    /**
     * Full raw JSON string returned by Claude — stored for audit/reprocessing.
     * Using TEXT (65 KB max); use MEDIUMTEXT/LONGTEXT annotation if needed.
     */
    @Lob
    @Column(name = "raw_json_data", columnDefinition = "TEXT")
    private String rawJsonData;

    /** Wall-clock time the record was uploaded and processed. */
    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    // ─── Relationship ────────────────────────────────────────────────

    /**
     * Cascade ALL: saving a MedicalRecord automatically saves its markers.
     * orphanRemoval: deleting the record also deletes orphaned markers.
     */
    @OneToMany(mappedBy = "record", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JsonManagedReference
    @Builder.Default
    private List<MedicalMarker> markers = new ArrayList<>();

    // ─── Helper ──────────────────────────────────────────────────────

    public void addMarker(MedicalMarker marker) {
        markers.add(marker);
        marker.setRecord(this);
    }
}
