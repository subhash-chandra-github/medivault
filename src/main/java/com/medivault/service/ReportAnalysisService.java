package com.medivault.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medivault.dto.MediVaultDTOs.*;
import com.medivault.entity.MedicalMarker;
import com.medivault.entity.MedicalRecord;
import com.medivault.repository.MedicalRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.Media;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * ReportAnalysisService — The heart of MediVault AI.
 *
 * Pipeline:
 *   1. Convert uploaded file → base64 image (via PdfProcessingService)
 *   2. Build a multimodal prompt (system + user + image)
 *   3. Send to Claude 3.5 Sonnet via Spring AI ChatClient
 *   4. Parse the JSON response into JPA entities
 *   5. Persist to MySQL and return DTOs to the controller
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportAnalysisService {

    private final AnthropicChatModel chatModel;
    private final PdfProcessingService pdfProcessingService;
    private final MedicalRecordRepository recordRepository;
    private final ObjectMapper objectMapper;

    // ─── System Prompt ───────────────────────────────────────────────

    /**
     * Instructs Claude to act as a medical data extractor and return
     * ONLY a valid JSON object — no prose, no markdown fences.
     *
     * The JSON schema mirrors MediVaultDTOs.AiParsedReport exactly.
     */
    private static final String SYSTEM_PROMPT = """
            You are a precise medical data extraction engine. Your sole purpose is to
            analyse the provided medical lab report image and extract all structured data.
            
            OUTPUT RULES — follow them strictly:
            1. Return ONLY a single, valid JSON object. No prose. No markdown code fences.
            2. Never add comments inside the JSON.
            3. If a field is not present in the report, use null.
            4. Dates must be formatted as YYYY-MM-DD where possible; otherwise use the exact
               text found in the report.
            
            JSON SCHEMA:
            {
              "patient_name": "string | null",
              "report_date":  "YYYY-MM-DD | null",
              "report_type":  "string — e.g. 'Complete Blood Count'",
              "markers": [
                {
                  "marker_name": "string — exact test name",
                  "value":       "string — numeric value as printed",
                  "unit":        "string | null",
                  "ref_range":   "string — reference / normal range | null",
                  "status":      "Normal | Abnormal | Critical",
                  "note":        "string — one-sentence clinical note | null"
                }
              ]
            }
            
            STATUS CLASSIFICATION RULES:
            - Normal  : value is within the printed reference range
            - Abnormal: value is outside reference range but not dangerously so
            - Critical: value is severely out of range and warrants urgent attention
            
            Extract EVERY test/marker visible in the report. Do not skip any row.
            """;

    // ─── Main Entry Point ────────────────────────────────────────────

    /**
     * Full pipeline: upload → AI → persist → return DTO.
     *
     * @param file  The MultipartFile from the HTTP request (PDF or image)
     * @return      A fully populated RecordDetailDTO ready for the API response
     */
    @Transactional
    public RecordDetailDTO analyseAndSave(MultipartFile file) throws IOException {
        log.info("Starting analysis for file: {}", file.getOriginalFilename());

        // Step 1: Convert to base64 image
        String base64Image = pdfProcessingService.toBase64Image(file);
        String mimeType    = pdfProcessingService.getImageMimeType(file);
        log.debug("File converted to base64 image ({} bytes encoded)", base64Image.length());

        // Step 2: Build Spring AI prompt
        Prompt prompt = buildMultimodalPrompt(base64Image, mimeType);

        // Step 3: Call Claude 3.5 Sonnet
        log.info("Sending image to Claude...");
        ChatResponse response = chatModel.call(prompt);
        String rawJson = response.getResult().getOutput().getText();
        log.info("Claude response received ({} chars)", rawJson.length());
        log.debug("Raw AI JSON: {}", rawJson);

        // Step 4: Parse AI JSON → entities
        AiParsedReport parsed = parseAiResponse(rawJson);

        // Step 5: Build and save MedicalRecord + MedicalMarkers
        MedicalRecord record = buildRecord(parsed, file.getOriginalFilename(), rawJson);
        MedicalRecord saved  = recordRepository.save(record);
        log.info("Saved MedicalRecord id={} with {} markers", saved.getId(), saved.getMarkers().size());

        // Step 6: Map to DTO and return
        return toDetailDTO(saved);
    }

    // ─── Private Helpers ─────────────────────────────────────────────

    /**
     * Constructs a Spring AI Prompt with:
     *   - A SystemMessage (the extraction rules)
     *   - A UserMessage containing the base64-encoded image
     */
    private Prompt buildMultimodalPrompt(String base64Image, String mimeType) {
        SystemMessage system = new SystemMessage(SYSTEM_PROMPT);

        // Decode base64 back to bytes for Spring AI Media wrapper
        byte[] imageBytes = Base64.getDecoder().decode(base64Image);

        // Spring AI Media wraps binary content (images) for multimodal models
        var media = new Media(
                MimeTypeUtils.parseMimeType(mimeType),
                new org.springframework.core.io.ByteArrayResource(imageBytes)
        );

        UserMessage user = new UserMessage(
                "Please analyse this medical report and return the structured JSON.", 
                List.of(media)
        );

        return new Prompt(List.of(system, user));
    }

    /**
     * Strips any accidental markdown fences Claude may have added,
     * then deserialises the JSON string into AiParsedReport.
     */
    private AiParsedReport parseAiResponse(String rawJson) {
        try {
            // Strip potential ```json ... ``` wrappers
            String clean = rawJson.strip();
            if (clean.startsWith("```")) {
                clean = clean.replaceAll("^```[a-zA-Z]*\\n?", "").replaceAll("```$", "").strip();
            }
            return objectMapper.readValue(clean, AiParsedReport.class);
        } catch (Exception e) {
            log.error("Failed to parse AI JSON response: {}", rawJson, e);
            throw new RuntimeException("AI returned malformed JSON. Raw response: " + rawJson, e);
        }
    }

    /**
     * Maps AiParsedReport → MedicalRecord + attached MedicalMarkers.
     */
    private MedicalRecord buildRecord(AiParsedReport parsed, String filename, String rawJson) {
        MedicalRecord record = MedicalRecord.builder()
                .patientName(parsed.getPatientName())
                .reportDate(parseDate(parsed.getReportDate()))
                .reportType(parsed.getReportType())
                .originalFilename(filename)
                .rawJsonData(rawJson)
                .build();

        if (parsed.getMarkers() != null) {
            for (AiParsedReport.AiMarker aiMarker : parsed.getMarkers()) {
                MedicalMarker marker = MedicalMarker.builder()
                        .markerName(aiMarker.getMarkerName())
                        .value(aiMarker.getValue())
                        .unit(aiMarker.getUnit())
                        .refRange(aiMarker.getRefRange())
                        .status(normaliseStatus(aiMarker.getStatus()))
                        .note(aiMarker.getNote())
                        .build();
                record.addMarker(marker);
            }
        }
        return record;
    }

    /** Attempts ISO and common lab-report date formats. Returns null on failure. */
    private LocalDate parseDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) return null;
        String[] patterns = {"yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy", "dd-MM-yyyy", "MMM dd, yyyy"};
        for (String pattern : patterns) {
            try {
                return LocalDate.parse(dateStr.strip(), DateTimeFormatter.ofPattern(pattern));
            } catch (DateTimeParseException ignored) { /* try next */ }
        }
        log.warn("Could not parse report date: '{}' — storing as null", dateStr);
        return null;
    }

    /** Ensures status is always one of the three canonical values. */
    private String normaliseStatus(String raw) {
        if (raw == null) return "Normal";
        return switch (raw.strip().toLowerCase()) {
            case "critical"  -> "Critical";
            case "abnormal"  -> "Abnormal";
            default          -> "Normal";
        };
    }

    // ─── DTO Mappers ─────────────────────────────────────────────────

    public RecordDetailDTO toDetailDTO(MedicalRecord r) {
        RecordDetailDTO dto = new RecordDetailDTO();
        dto.setId(r.getId());
        dto.setPatientName(r.getPatientName());
        dto.setReportDate(r.getReportDate());
        dto.setReportType(r.getReportType());
        dto.setOriginalFilename(r.getOriginalFilename());
        dto.setCreatedAt(r.getCreatedAt());

        List<MarkerDTO> markerDTOs = new ArrayList<>();
        for (MedicalMarker m : r.getMarkers()) {
            MarkerDTO mdto = new MarkerDTO();
            mdto.setId(m.getId());
            mdto.setMarkerName(m.getMarkerName());
            mdto.setValue(m.getValue());
            mdto.setUnit(m.getUnit());
            mdto.setRefRange(m.getRefRange());
            mdto.setStatus(m.getStatus());
            mdto.setNote(m.getNote());
            markerDTOs.add(mdto);
        }
        dto.setMarkers(markerDTOs);
        return dto;
    }

    public RecordSummaryDTO toSummaryDTO(MedicalRecord r) {
        RecordSummaryDTO dto = new RecordSummaryDTO();
        dto.setId(r.getId());
        dto.setPatientName(r.getPatientName());
        dto.setReportDate(r.getReportDate());
        dto.setReportType(r.getReportType());
        dto.setOriginalFilename(r.getOriginalFilename());
        dto.setCreatedAt(r.getCreatedAt());
        dto.setTotalMarkers(r.getMarkers().size());
        dto.setAbnormalCount(r.getMarkers().stream()
                .filter(m -> !"Normal".equals(m.getStatus())).count());
        return dto;
    }
}
