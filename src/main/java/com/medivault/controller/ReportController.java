package com.medivault.controller;

import com.medivault.dto.MediVaultDTOs.*;
import com.medivault.entity.MedicalRecord;
import com.medivault.repository.MedicalRecordRepository;
import com.medivault.service.ReportAnalysisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * ReportController — REST API for MediVault AI.
 *
 * Endpoints:
 *   POST   /api/reports/upload      → Analyse + persist a report file
 *   GET    /api/reports             → List all records (timeline)
 *   GET    /api/reports/{id}        → Fetch full detail (with markers)
 *   DELETE /api/reports/{id}        → Remove a record
 */
@Slf4j
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportAnalysisService analysisService;
    private final MedicalRecordRepository recordRepository;

    /** Allowed MIME types for upload validation. */
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "application/pdf",
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp"
    );

    // ─── POST /api/reports/upload ─────────────────────────────────

    /**
     * Accepts a PDF or image file, sends it to Claude, persists the result,
     * and returns the full structured report.
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponseDTO> uploadReport(
            @RequestParam("file") MultipartFile file) {

        log.info("Upload received: {} ({} bytes)", file.getOriginalFilename(), file.getSize());

        // ── Validation ───────────────────────────────────────────
        if (file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(UploadResponseDTO.failure("No file provided."));
        }

        if (file.getSize() > 20 * 1024 * 1024) { // 20 MB
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .body(UploadResponseDTO.failure("File exceeds 20 MB limit."));
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType.toLowerCase())) {
            return ResponseEntity.badRequest()
                    .body(UploadResponseDTO.failure(
                            "Unsupported file type: " + contentType + ". Allowed: PDF, JPEG, PNG, WebP."));
        }

        // ── Process ──────────────────────────────────────────────
        try {
            RecordDetailDTO result = analysisService.analyseAndSave(file);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(UploadResponseDTO.success(result));

        } catch (Exception e) {
            log.error("Error processing report upload", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(UploadResponseDTO.failure("Analysis failed: " + e.getMessage()));
        }
    }

    // ─── GET /api/reports ─────────────────────────────────────────

    /**
     * Returns a summary list of all reports ordered newest-first.
     * Used by Angular's timeline / history component.
     */
    @GetMapping
    public ResponseEntity<List<RecordSummaryDTO>> getAllRecords() {
        List<MedicalRecord> records = recordRepository.findAllByOrderByCreatedAtDesc();
        List<RecordSummaryDTO> dtos = records.stream()
                .map(analysisService::toSummaryDTO)
                .toList();
        return ResponseEntity.ok(dtos);
    }

    // ─── GET /api/reports/{id} ────────────────────────────────────

    /**
     * Returns a single report with all its markers (for the detail / smart-table view).
     */
    @GetMapping("/{id}")
    public ResponseEntity<RecordDetailDTO> getRecord(@PathVariable Long id) {
        return recordRepository.findByIdWithMarkers(id)
                .map(record -> ResponseEntity.ok(analysisService.toDetailDTO(record)))
                .orElse(ResponseEntity.notFound().build());
    }

    // ─── DELETE /api/reports/{id} ─────────────────────────────────

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRecord(@PathVariable Long id) {
        if (!recordRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        recordRepository.deleteById(id);
        log.info("Deleted MedicalRecord id={}", id);
        return ResponseEntity.noContent().build();
    }
}
