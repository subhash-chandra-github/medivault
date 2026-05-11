# MediVault AI — Enterprise-Lite MVP
### Spring Boot 3.4 + Spring AI (Claude) + MySQL + Angular 19

---

## Project Structure

```
medivault-ai/
├── medivault-backend/          ← Spring Boot + Spring AI
│   ├── pom.xml
│   └── src/main/java/com/medivault/
│       ├── MediVaultApplication.java
│       ├── config/
│       │   ├── CorsConfig.java         ← Allows Angular on :4200
│       │   └── JacksonConfig.java
│       ├── controller/
│       │   └── ReportController.java   ← REST endpoints
│       ├── dto/
│       │   └── MediVaultDTOs.java      ← API contracts + AI JSON schema
│       ├── entity/
│       │   ├── MedicalRecord.java      ← JPA entity (parent)
│       │   └── MedicalMarker.java      ← JPA entity (child)
│       ├── repository/
│       │   └── MedicalRecordRepository.java
│       └── service/
│           ├── PdfProcessingService.java   ← PDFBox → base64 image
│           └── ReportAnalysisService.java  ← Spring AI + Claude
│
└── medivault-frontend/         ← Angular 19 + Tailwind CSS
    ├── package.json
    └── src/app/
        ├── models/medical.models.ts
        ├── services/report.service.ts
        └── components/dashboard/
            ├── dashboard.component.ts
            └── dashboard.component.html
```

---

## Prerequisites

| Tool | Version | Notes |
|------|---------|-------|
| Java | 21+ | `java -version` |
| Maven | 3.9+ | `mvn -version` |
| MySQL | 8.0+ | Running locally |
| Node.js | 20+ | `node -v` |
| Angular CLI | 19+ | `npm i -g @angular/cli` |

---

## Backend Setup

### 1. Create MySQL Database
```sql
CREATE DATABASE medivault CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'medivault'@'localhost' IDENTIFIED BY 'strongpassword';
GRANT ALL PRIVILEGES ON medivault.* TO 'medivault'@'localhost';
FLUSH PRIVILEGES;
```

### 2. Set Environment Variables
```bash
# Linux / macOS — add to ~/.bashrc or ~/.zshrc
export ANTHROPIC_API_KEY="sk-ant-..."
export DB_USERNAME="medivault"
export DB_PASSWORD="strongpassword"

# Windows PowerShell
$env:ANTHROPIC_API_KEY = "sk-ant-..."
$env:DB_USERNAME = "medivault"
$env:DB_PASSWORD = "strongpassword"
```

> **Never** commit API keys. Use `.env` files with spring-dotenv or system environment variables.

### 3. Run Spring Boot
```bash
cd medivault-backend
mvn spring-boot:run
```

Spring Boot will:
- Auto-create all MySQL tables via `ddl-auto: update`
- Start the REST API at `http://localhost:8080`
- Expose CORS for `http://localhost:4200`

---



## AI Prompt Architecture

Claude 3.5 Sonnet receives:
1. **System prompt**: Extraction rules + JSON schema + status classification logic
2. **User message**: Rendered image of the report page

The system prompt instructs Claude to return **only valid JSON** — no markdown, no prose.

### Status Classification
- `Normal`   — within reference range
- `Abnormal` — outside range but not dangerous
- `Critical` — severely out of range, requires urgent attention

---

## Key Design Decisions

### Why render PDF → image instead of text extraction?
Lab reports use complex table layouts that text-extract poorly.
Apache PDFBox renders the page at 150 DPI → passed to Claude vision.
This works for both native PDFs AND scanned documents.

### Why Spring AI instead of raw HTTP?
- Auto-configuration (no manual bean setup)
- Built-in retry / error handling
- Media wrapper handles binary image encoding
- Type-safe ChatResponse with clean API

### CORS
`CorsConfig.java` registers a `CorsFilter` for `/api/**`,
allowing `localhost:4200`. Change to your production domain before deploying.

---

## Production Checklist

- [ ] Set `ddl-auto: validate` (not `update`) in production
- [ ] Move `ANTHROPIC_API_KEY` to a secrets manager (AWS Secrets Manager / Vault)
- [ ] Add Spring Security + JWT for multi-user auth
- [ ] Add pagination to `GET /api/reports` for large datasets
- [ ] Enable HTTPS (Let's Encrypt + reverse proxy)
- [ ] Restrict CORS `allowedOrigins` to production domain only
- [ ] Add rate limiting on `/api/reports/upload`
- [ ] Add file virus scanning before sending to AI

---

## Testing the Upload

```bash
curl -X POST http://localhost:8080/api/reports/upload \
  -F "file=@/path/to/your/lab_report.pdf" \
  -H "Accept: application/json" | jq .
```
