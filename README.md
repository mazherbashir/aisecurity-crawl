# RAG Ground-Truth & Promptfoo CSV Generator

Full-stack monorepo for crawling target websites (Jsoup + optional Playwright JS rendering) or uploading client documents (`.pdf`, `.docx`, `.md`, `.txt`), chunking cleaned Markdown into a relational database (**H2** for zero-setup local testing, **PostgreSQL 16** for production), generating grounded **Q&A + Promptfoo Assertion** pairs via **Google Gemini API** or **Local Ollama**, and exporting **Promptfoo-ready RFC 4180 CSV** files.

---

## Repository Structure

```text
.
├── docker-compose.yml        # PostgreSQL 16 container for production / local DB
├── README.md                 # Setup & run instructions
├── backend/                  # Java 21 + Spring Boot 4.1.3 (Maven Wrapper included)
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd
│   └── src/main/
│       ├── java/com/raggen/
│       │   ├── config/       # CORS, Async Executor, LLM Client config
│       │   ├── model/        # JPA Entities (Project, CrawledPage, ContentChunk, QAPair)
│       │   ├── repository/   # Spring Data JPA Repositories
│       │   ├── service/      # Crawler, DocumentParser, Chunking, LlmGenerator, PromptfooExport
│       │   ├── controller/   # REST API Controllers
│       │   └── dto/          # Request/Response Java records
│       └── resources/
│           ├── application.yml      # PostgreSQL default config (Production)
│           └── application-h2.yml   # Zero-setup H2 file DB (Quick Testing)
└── frontend/                 # React 19 + Vite + TypeScript + Tailwind CSS
    ├── package.json
    ├── vite.config.ts
    └── src/
        ├── api/              # Typed Fetch API client & TS models
        ├── components/       # Layout, SlideOverDrawer, MultiSelect, DataTable
        └── pages/            # ProjectsPage, PagesReviewPage, QaWorkbenchPage
```

---

## Prerequisites

- **Java 21** (JDK 21+)
- **Node.js 20+** & **npm**
- **Docker** *(optional — only needed for PostgreSQL; not required when using the `h2` testing profile)*
- **Google Gemini API Key** (`GOOGLE_API_KEY`) or a running **Ollama** instance (`http://localhost:11434`)

---

## 1. Set LLM Environment Variables

### Option A: Gemini API (default: `gemini-3.1-flash-lite`)

**PowerShell (Windows):**
```powershell
$env:GOOGLE_API_KEY="your-gemini-api-key"
```

**Bash / macOS / Linux:**
```bash
export GOOGLE_API_KEY="your-gemini-api-key"
```

### Option B: Local Ollama ($0 air-gapped)
Ensure Ollama is running locally on `http://localhost:11434` (or set `OLLAMA_BASE_URL`), then select **Ollama Local** in the UI's Pre-Flight Generation Bar.

---

## 2. Start the Backend (Port `8080`)

### Quick Testing Mode (H2 File Database — No Docker Required)

Activates `application-h2.yml`, persisting data to `./backend/data/raggen-h2.mv.db` with the H2 web console available at `http://localhost:8080/h2-console`.

**PowerShell (Windows):**
```powershell
cd backend
$env:SPRING_PROFILES_ACTIVE="h2"
.\mvnw.cmd spring-boot:run
```

**Bash / macOS / Linux:**
```bash
cd backend
SPRING_PROFILES_ACTIVE=h2 ./mvnw spring-boot:run
```

### Production / PostgreSQL Mode

Start PostgreSQL 16 via Docker Compose, then launch the backend using the default `application.yml`:

```bash
docker compose up -d
```

**PowerShell (Windows):**
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

**Bash / macOS / Linux:**
```bash
cd backend
./mvnw spring-boot:run
```

You can override PostgreSQL connection settings with `DATABASE_URL`, `DATABASE_USER`, and `DATABASE_PASSWORD`.

---

## 3. Start the Frontend (Port `5173`)

In a second terminal:

```bash
cd frontend
npm install
npm run dev
```

Open **http://localhost:5173** in your browser. Vite proxies all `/api/*` requests to `http://localhost:8080`.

---

## 4. Running Tests & Production Builds

### Backend Unit & Integration Tests (uses in-memory H2)
```powershell
cd backend
.\mvnw.cmd clean test
```

### Frontend TypeScript Check & Production Build
```bash
cd frontend
npm run build
```

---

## REST API Reference

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `GET / POST` | `/api/projects` | List or create a project |
| `DELETE` | `/api/projects/{id}` | Delete a project and its data |
| `POST` | `/api/projects/{id}/crawl` | Start a BFS web crawl (`seedUrl`, `businessUnit`, `maxPages`, `maxDepth`, `renderJs`) |
| `POST` | `/api/projects/{id}/upload` | Upload client documents (`.pdf`, `.docx`, `.md`, `.txt`) |
| `GET` | `/api/projects/{id}/pages` | List crawled pages/docs with chunk counts & token estimates |
| `PATCH` | `/api/pages/{pageId}/select` | Toggle `selectedForQa` for a page |
| `GET` | `/api/projects/{id}/estimate` | Return selected pages, chunks, input tokens, and estimated Gemini cost |
| `POST` | `/api/projects/{id}/generate-qa` | Generate grounded Q&A pairs (`provider`, `model`, `questionsPerChunk`) |
| `GET / PATCH / DELETE` | `/api/projects/{id}/qa` | List, filter, edit, bulk-approve/reject, or delete Q&A pairs |
| `GET` | `/api/projects/{id}/export/promptfoo-csv` | Download RFC 4180 Promptfoo CSV (`question,__expected,business_unit,category,source_url`) |
