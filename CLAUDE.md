# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**MediVault AI** is a Spring Boot 3.4 application that analyzes medical lab reports using Claude 3.5 Sonnet via Spring AI. The system processes PDFs or images, converts them to base64-encoded images, sends them to Claude for structured data extraction, and persists results to MySQL.

**Tech Stack:**
- Backend: Spring Boot 3.4 + Spring AI (Anthropic)
- Database: MySQL 8.0+
- PDF Processing: Apache PDFBox 3.0.3
- Java: 21+
- Maven: 3.9+

## Architecture Overview

### Data Flow
1. **Upload** → User submits PDF/image via `POST /api/reports/upload`
2. **Process** → `ReportAnalysisService` converts file to base64 image using `PdfProcessingService`
3. **Analyze** → Spring AI sends image + system prompt to Claude, receives JSON response
4. **Persist** → Response parsed into `MedicalRecord` + `MedicalMarker` entities, stored in MySQL
5. **Respond** → DTOs returned to client

### Key Classes

| Class | Purpose |
|-------|---------|
| `ReportAnalysisService` | Orchestrates PDF → image → Claude → DB pipeline; builds multimodal prompts |
| `PdfProcessingService` | Converts PDF pages to BufferedImage at 150 DPI, returns base64 |
| `ReportController` | REST API endpoints (`/api/reports/*`) for upload, list, fetch, delete |
| `MedicalRecord` | JPA entity (parent) — patient_name, report_date, report_type, created_at |
| `MedicalMarker` | JPA entity (child) — marker_name, value, unit, ref_range, status, note |
| `MediVaultDTOs` | API contracts (`UploadResponseDTO`, `AiParsedReport`) + Claude JSON schema |

### Why PDF → Image Rendering?
Lab reports use complex table layouts that text extraction handles poorly. Rendering at 150 DPI preserves visual structure for Claude's vision capabilities and works equally well on native PDFs and scanned documents.

### Spring AI Integration
- `AnthropicChatModel` auto-configured via `spring-ai-anthropic-spring-boot-starter`
- Type-safe `ChatResponse` with built-in retry/error handling
- Media wrapper handles base64 image encoding
- System prompt instructs Claude to return only valid JSON (no markdown)

### CORS Configuration
`CorsConfig.java` registers a `CorsFilter` allowing `localhost:4200` (Angular dev server). Change `allowedOrigins` to your production domain before deploying.

## Build & Run Commands

### Development
```bash
# Build the project
mvn clean install

# Run with auto-reload (Spring Boot)
mvn spring-boot:run

# Run tests
mvn test

# Run a single test
mvn test -Dtest=MediVaultApplicationTests

# Build for production
mvn clean package
```

### Database Setup (First Time)
```sql
CREATE DATABASE medivault CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'medivault'@'localhost' IDENTIFIED BY 'strongpassword';
GRANT ALL PRIVILEGES ON medivault.* TO 'medivault'@'localhost';
FLUSH PRIVILEGES;
```

### Environment Variables
```bash
# Required
export ANTHROPIC_API_KEY="sk-ant-..."
export DB_USERNAME="medivault"
export DB_PASSWORD="strongpassword"

# Or set in application.yml (defaults to root/your_mysql_password)
```

## Configuration Reference

### application.yml Key Settings
- **Spring AI Model**: `claude-3-5-sonnet-20241022` (line 48)
- **Temperature**: 0.1 (low for deterministic JSON output)
- **Max Tokens**: 4096
- **MySQL Auto-DDL**: `update` in dev, must be `validate` in production (line 28)
- **Upload Limits**: 20MB per file, 25MB per request
- **Server Port**: 8080
- **CORS Origin**: `http://localhost:4200`

### Logging
- `com.medivault` → DEBUG (shows service flow)
- `org.springframework.ai` → INFO
- Change log level in application.yml (lines 62–65) to DEBUG to see prompt/response details

## API Endpoints

```
POST   /api/reports/upload    → Upload + analyze a report file
GET    /api/reports           → List all records (timeline view)
GET    /api/reports/{id}      → Fetch full record with markers
DELETE /api/reports/{id}      → Delete a record
```

### Testing Upload
```bash
curl -X POST http://localhost:8080/api/reports/upload \
  -F "file=@/path/to/lab_report.pdf" \
  -H "Accept: application/json" | jq .
```

## AI Prompt Design

**System Prompt** (in `ReportAnalysisService`):
- Instructs Claude to extract structured data from lab report images
- Returns **only** valid JSON (no prose, no markdown)
- Uses low temperature (0.1) for consistency
- Defines JSON schema: `{ patient_name, report_date, report_type, markers[] }`

**Marker Status Classification**:
- `Normal` — within reference range
- `Abnormal` — outside range but not dangerous
- `Critical` — severely out of range, urgent attention required

## Important Implementation Details

### Multimodal Media Encoding
- `ReportAnalysisService.analyzeReport()` sends `Media(image, MimeTypeUtils.IMAGE_PNG_VALUE)` to Claude
- Base64 encoding handled by Spring AI's Media wrapper (no manual encoding needed in prompt)

### Database Auto-Migration
- Hibernate `ddl-auto: update` auto-creates tables on startup
- Primary key (`id`) and timestamps (`created_at`, `updated_at`) auto-generated
- `MedicalMarker` uses `@OneToMany` cascade to parent `MedicalRecord`

### Error Handling
- File validation: checks MIME type and size before processing
- JSON parsing: ObjectMapper with custom error handling in `ReportAnalysisService`
- Spring AI handles retry logic automatically

## Production Checklist

Before deploying, verify:
- [ ] `ddl-auto: validate` (not `update`) in production
- [ ] `ANTHROPIC_API_KEY` in a secrets manager (AWS Secrets Manager, Vault)
- [ ] Spring Security + JWT for multi-user auth
- [ ] Pagination on `GET /api/reports` for large datasets
- [ ] HTTPS enabled (Let's Encrypt + reverse proxy)
- [ ] CORS `allowedOrigins` restricted to production domain
- [ ] Rate limiting on `/api/reports/upload`
- [ ] File virus scanning before sending to Claude

## Common Development Tasks

### Modify AI Prompt
Edit `SYSTEM_PROMPT` in `ReportAnalysisService.java` (around line 57). Changes take effect on next Spring Boot restart.

### Change Claude Model
Update `model:` in application.yml (line 48). Ensure the model supports vision/multimodal inputs.

### Add a New Marker Field
1. Add field to `MediVaultDTOs.MarkerDTO` and `AiParsedReport`
2. Update the JSON schema in `SYSTEM_PROMPT`
3. Add corresponding field to `MedicalMarker.java`
4. Run `mvn spring-boot:run` (Hibernate will auto-migrate)

### Debug Claude Response
Set logging to DEBUG in application.yml (line 62), or add `@Transactional` + breakpoint in `analyzeReport()`.

## External Dependencies

Spring AI milestone artifacts require the Spring milestone repository (enabled in pom.xml). Once Spring AI reaches GA (stable), you can remove the `<repositories>` block in pom.xml.
