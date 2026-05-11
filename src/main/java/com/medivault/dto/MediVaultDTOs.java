package com.medivault.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Data Transfer Objects — keep API contracts stable independently of JPA entities.
 *
 * All DTOs are static inner classes for single-file convenience.
 * In a larger project, split into separate files under dto/.
 */
public class MediVaultDTOs {

    // ─── Marker DTO ──────────────────────────────────────────────────

    @Data
    @NoArgsConstructor
    public static class MarkerDTO {
        private Long id;
        private String markerName;
        private String value;
        private String unit;
        private String refRange;
        private String status;
        private String note;
    }

    // ─── Record Summary (for timeline list) ─────────────────────────

    @Data
    @NoArgsConstructor
    public static class RecordSummaryDTO {
        private Long id;
        private String patientName;
        private LocalDate reportDate;
        private String reportType;
        private String originalFilename;
        private LocalDateTime createdAt;
        private long totalMarkers;
        private long abnormalCount;
    }

    // ─── Record Detail (for detail view) ────────────────────────────

    @Data
    @NoArgsConstructor
    public static class RecordDetailDTO {
        private Long id;
        private String patientName;
        private LocalDate reportDate;
        private String reportType;
        private String originalFilename;
        private LocalDateTime createdAt;
        private List<MarkerDTO> markers;
    }

    // ─── Upload Response ─────────────────────────────────────────────

    @Data
    @NoArgsConstructor
    public static class UploadResponseDTO {
        private boolean success;
        private String message;
        private RecordDetailDTO record;

        public static UploadResponseDTO success(RecordDetailDTO record) {
            UploadResponseDTO dto = new UploadResponseDTO();
            dto.success = true;
            dto.message = "Report analysed and saved successfully.";
            dto.record = record;
            return dto;
        }

        public static UploadResponseDTO failure(String message) {
            UploadResponseDTO dto = new UploadResponseDTO();
            dto.success = false;
            dto.message = message;
            return dto;
        }
    }

    // ─── AI Parsed Response (intermediate — parsed from Claude JSON) ─

    /**
     * Mirrors the JSON structure Claude is instructed to produce.
     * Jackson deserializes Claude's raw JSON string into this object.
     */
    @Data
    @NoArgsConstructor
    public static class AiParsedReport {

        @JsonProperty("patient_name")
        private String patientName;

        @JsonProperty("report_date")
        private String reportDate;          // String; parsed to LocalDate in service

        @JsonProperty("report_type")
        private String reportType;

        @JsonProperty("markers")
        private List<AiMarker> markers;

        @Data
        @NoArgsConstructor
        public static class AiMarker {

            @JsonProperty("marker_name")
            private String markerName;

            @JsonProperty("value")
            private String value;

            @JsonProperty("unit")
            private String unit;

            @JsonProperty("ref_range")
            private String refRange;

            @JsonProperty("status")
            private String status;

            @JsonProperty("note")
            private String note;
        }
    }
}
