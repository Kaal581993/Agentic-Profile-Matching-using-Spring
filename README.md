# Candidate Matching & Screening Agent (Java + Spring Boot + Spring AI)

An agentic candidate matching and multi-round resume screening system built with **Java 21**, **Spring Boot 4.2.1**, **Spring AI 2.1.1**, **LangGraph4j 2.0.0-beta3**, **Apache Lucene 9.12.3**, and **PostgreSQL + `pgvector`**, implementing the requirements in [problem-statement.md](problem-statement.md).

See [project-implementation-plan.md](project-implementation-plan.md) for the full HLD, LLD patterns, mentoring guide, and 360-degree test/boundary plan.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language & Build | Java 21, Maven (`./mvnw`) |
| Framework | Spring Boot `4.2.1` (WebMVC, Validation, Data JPA, Actuator, DevTools, Docker Compose) |
| AI & Agent Graph | Spring AI `2.1.1` (OpenAI starter, PGVector store, Tika reader, VectorStore advisor), LangGraph4j `2.0.0-beta3` (`langgraph4j-spring-ai`) |
| Hybrid Retrieval | Apache Lucene `9.12.3` (BM25 + exact token & numeric range filtering) + PostgreSQL `pgvector` (`pgvector/pgvector:pg16`) + Reciprocal Rank Fusion (RRF) |
| Resilience | Spring Cloud `2026.0.1` (`spring-cloud-starter-circuitbreaker-resilience4j`) |
| Observability & Audit | Persistent `execution_traces` & `agent_checkpoints` tables in PostgreSQL, Spring Boot Actuator |
| Testing | JUnit 5, Mockito, AssertJ, Testcontainers (`pgvector/pgvector:pg16`) |

---

## Agent Workflow (State Machine)

```mermaid
stateDiagram-v2
    [*] --> ParseJD : START (JD or Query)
    ParseJD --> ExtractRequirements : Normalized JD text
    ExtractRequirements --> SearchResumes : mustHave[] + niceToHave[] + filters
    SearchResumes --> RankCandidates : Round 1 (100+ -> Top 10 via BM25 + pgvector + RRF)
    RankCandidates --> GenerateReport : Round 2 Deep Eval + RankDelta + Round 3 Hire/No-Hire
    GenerateReport --> HumanFeedbackLoop : MatchReport + Evidence Citations
    HumanFeedbackLoop --> ExtractRequirements : Iterative Refinement (criteria/weights change)
    HumanFeedbackLoop --> CompareOrExplain : "Compare top 3" / "Why John > Jane?" / Questions
    CompareOrExplain --> HumanFeedbackLoop : Grounded answer from saved evaluations
    HumanFeedbackLoop --> [*] : END
```

---

## Current Implementation Status

| Phase | Scope | Status | Summary |
| :--- | :--- | :---: | :--- |
| **Phase 0** | Project Init, `pom.xml`, `compose.yaml`, Config | ✅ **Complete** | `pom.xml` (Java 21 + DevTools), `compose.yaml` (`5432:5432/resume_matcher`), `application.properties` (`spring.docker.compose.enabled=false`, separate chat/embedding endpoints), `META-INF/spring-devtools.properties`, and cleaned `TestcontainersConfiguration.java`. |
| **Phase 1** | Domain Records, JPA Entities, Repositories, `MatchingAgentState` | ✅ **Complete** | All 3 JPA `@Entity` classes, 7 domain `record`s, 3 `enum`s, `MatchingAgentState` (LangGraph4j `AgentState` + `appenderWithDuplicate`), 3 JPA repositories, and unit tests (`Phase1ModelSerializationTest`, `MatchingAgentStateTest`) pass (`./mvnw clean test`). |
| **Phase 2** | Ingestion, Safe File Tools, Lucene BM25 + `pgvector` + RRF | ✅ **Complete** | `PathSandboxGuard`, `TikaResumeParser`, `MetaDataExtractor`, `ResumeSectionChunker`, `LuceneBm25Adapter`, `PgVectorAdapter`, `HybridSearchService` (RRF), `ResumeIngestionService`, domain ports & models, and unit tests all pass. |
| **Phase 3** | Spring AI `@Tool` Suite, Prompt Guard, Grounding Verifier | ✅ **Complete** | `PromptInjectionSanitizer`, `GroundingVerifierService`, `FileSystemTools`, `RagSearchTools`, `RecruitmentTools`, `ComparisonResult`, `CandidateEvaluationRepository`, and unit tests all pass. |
| **Phase 4** | LangGraph4j StateGraph & Multi-Round Screening Pipeline | ✅ **Complete** | Event-driven tracing (`TraceEventListener`, `TracedNodeAction`), `PostgresCheckpointStore`, 3-round pipeline (`InitialScreenStage`, `DeepAnalysisStage`, `FinalDecisionStage`), `RankDeltaExplainerService`, all 6 nodes, `MatchingGraphConfig`, and unit tests pass. |
| **Phase 5** | Chat API/CLI, Iterative Refinement, Rank Delta Explainer | ✅ **Complete** | REST/SSE `ChatController`, `TraceController`, `GlobalExceptionHandler`, `IntentRouterService`, `ChatSessionService`, `CliChatRunner` (`@Profile("cli")`), and unit tests pass. |
| **Phase 6** | 25+ Eval Suite, Boundary Tests, GitHub Actions CI Gate | ✅ **Complete** | 26-scenario `golden-eval-dataset.json`, `EvalMetricsCalculator`, `AgentEvalSuiteTest` (incl. 120-resume benchmark), `CandidateRepositoryQueryTest`, `GlobalExceptionHandlerTest`, expanded service tests (**148 / 148 PASS**), and `.github/workflows/ci-evals.yml`. |

---

## Phase 1 Artifacts Implemented

Located under `src/main/java/com/airtribe/recruiter/entities/`:

- **JPA Entities (PostgreSQL):**
  - `CandidateEntity` (`candidates` + `candidate_skills` collection table, unique `raw_text_hash` for idempotent ingestion)
  - `AgentCheckpointEntity` (`agent_checkpoints`, indexed by `(session_id, step_index)`, `TEXT` JSON snapshot)
  - `ExecutionTraceEntity` (`execution_traces`, indexed by `(session_id, created_at)`, immutable append-only trace)
- **Immutable Domain Records:**
  - `ScoringWeights` (strictly validates non-negative weights summing to `1.0`, `defaults()` = `0.60 / 0.25 / 0.15`, plus `normalized(...)` used by `RecruitmentTools`'s lenient `RawJobRequirements` / `RawScoringWeights` DTOs so unnormalized LLM outputs like `{1.0, 1.0, 1.0}` never crash `/api/sessions`)
  - `JobRequirements`, `EvidenceCitation`, `CandidateEvaluation`, `RankedCandidate`, `RankSnapshot`, `MatchReport`
- **Enums:**
  - `Recommendation` (`HIRE`, `BORDERLINE`, `NO_HIRE`), `Round` (`ROUND_1`, `ROUND_2`, `ROUND_3`), `EventType` (`NODE_START`, `NODE_END`, `TOOL_CALL`, `ERROR`, `SECURITY_BLOCK`, `VERIFICATION`)

### Final Submission Checklist
- [x] Live 30 fps workflow screen recording captured at [`docs/workflow-demo.mp4`](docs/workflow-demo.mp4) with feature screenshots `01..08*.png`.
- [x] Passing CI Golden Eval gate (`26 / 26`), **148 / 148** backend tests, and cross-platform [`v1.3.0` release](https://github.com/Kaal581993/Agentic-Profile-Matching-using-Spring/releases/tag/v1.3.0).
- [ ] Optional: configure `DB_PASSWORD` in untracked `.env.local` and run `./scripts/run-local.sh` for live end-to-end runs (chat defaults to free hosted Kilo Gateway Nemotron + local Ollama embeddings).

---

## Frontend Web App (`my-frontend/` — Vite 8 + React 19 + TypeScript 7 + TanStack Router)

All components follow the **`rafce`** arrow-function export pattern, strict end-to-end **TanStack Router** type safety (`declare module '@tanstack/react-router'`), adaptive light/dark theming (`color-scheme` + `light-dark()` + FOUC prevention), semantic accessible forms, and `@container`-query responsive tables.

### Typed Routes
| Route | View | Assignment Flow Covered |
| :--- | :--- | :--- |
| `/` | Screening Workspace | **Flow 1** (3-round funnel) & **Flow 4** (iterative refinement + Rank Delta badges) |
| `/resumes` | Resume Corpus Manager | Upload `.pdf` / `.docx` / `.txt` / `.md` resumes or paste raw text (SHA-256 deduplicated) |
| `/compare` | Side-by-Side Comparison Matrix | **Flow 2** (comparison table) & **Flow 3** (deterministic pairwise Java math) |
| `/candidates/$candidateId` | Candidate Deep Dive | **Flow 5** (`BORDERLINE` coaching, verified/unverified quote citations, 5 interview questions) |
| `/traces` | Persistent Audit Traces & Golden Evals | Review Gap #2 (`execution_traces` stream) & Gap #4 (26/26 eval suite) |

*(Connects directly to Spring Boot on `http://localhost:8080/api/*` via Vite dev proxy; surfaces real HTTP/RFC-7807 backend errors with no fabricated Demo Mode shortlist.)*

### Resume Ingestion REST Endpoints (`ResumeController`)
| Method & Path | Purpose |
| :--- | :--- |
| `POST /api/resumes/upload` | Multipart upload of `.pdf`, `.docx`, `.txt`, `.md` files (sanitized basename, `PathSandboxGuard`, SHA-256 dedupe, returns `IngestionReport`) |
| `POST /api/resumes/text` | Ingest raw pasted resume text (`{ name, content }`) as a sanitized `.txt` file |
| `POST /api/resumes/ingest-dir` | Batch ingest resumes inside the sandboxed resumes directory |
| `GET /api/resumes` | List indexed candidate summaries (`id`, `name`, `totalExperience`, `skills`, `rawTextHash`, `createdAt`) via `LEFT JOIN FETCH c.skills` (`open-in-view=false`, no N+1) |

### Validations, Custom Exceptions & RFC-7807 Global Error Handling
- **Request Validation (Jakarta Bean Validation):**
  - `StartSessionRequest` (`@NotBlank`, `@Size(min = 10, max = 20_000)`), `ChatMessageRequest` (`@NotBlank`, `@Size(max = 5_000)`, `@Size(max = 10)` on `candidateIds`), `TextResumeRequest` (`@NotBlank`, `@Size(min = 2, max = 120)` name, `@Size(min = 20, max = 200_000)` content), `IngestDirectoryRequest` (`@Size(max = 260)`).
  - `@Validated` on `ChatController` and `TraceController` path/query parameters (`sessionId`, `message`).
- **Custom Domain Exceptions (`com.airtribe.recruiter.exception`):** `AppException` (base), `InvalidRequestException` (`400`), `ResourceNotFoundException` (`404`), `SecurityViolationException` (`403`), `ResumeStorageException` (`500`).
- **Global Handler (`GlobalExceptionHandler`):** Returns structured RFC-7807 `ProblemDetail` (`title`, `status`, `detail`, `type`, `errorCode`, `timestamp`, `path`, plus `fieldErrors` map on validation failures) covering `AppException`, `MethodArgumentNotValidException`, `ConstraintViolationException`, `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException`, `MissingServletRequestParameterException`, `MissingServletRequestPartException`, `MaxUploadSizeExceededException` (`413`), `HttpMediaTypeNotSupportedException` (`415`), `ResumeParsingException` (`422`), `SecurityException` (`403`), `NoSuchElementException` (`404`), `ResponseStatusException`, and safe redacted `Exception` (`500`).

### Workflow Demo Video & Feature Screenshots
- **Full Workflow Screen Recording:** [`docs/workflow-demo.mp4`](docs/workflow-demo.mp4) *(Live 30 fps H.264 MP4, 1440×900, 52 s, 2.22 MB — real Chromium screen capture via Xvfb + `ffmpeg x11grab`: Screening Workspace → Dark/Light Theme Toggle → Resume Upload & Live Typing on `/resumes` (`120 → 121` corpus) → Iterative Refinement Rank Delta → Side-by-Side Compare → Candidate Deep Dive → Traces & Security Filters)*

| Screening Workspace (Dark) | Screening Workspace (Light) |
| :---: | :---: |
| ![Screening Workspace Dark](docs/screenshots/01-screening-workspace-dark.png) | ![Screening Workspace Light](docs/screenshots/02-screening-workspace-light.png) |

| Resume Corpus Manager (`/resumes`) | Iterative Refinement & Rank Delta |
| :---: | :---: |
| ![Resume Corpus Manager](docs/screenshots/08-resumes-upload.png) | ![Refinement Rank Delta](docs/screenshots/03-refinement-rank-delta.png) |

| Side-by-Side Compare & Pairwise Math | Candidate Detail & Grounding Citations |
| :---: | :---: |
| ![Compare Side by Side](docs/screenshots/04-compare-side-by-side.png) | ![Candidate Detail](docs/screenshots/05-candidate-detail.png) |

| Persistent Traces & 26 Golden Evals | Mobile Responsive Compare Table (390×844) |
| :---: | :---: |
| ![Audit Traces and Evals](docs/screenshots/06-audit-traces-evals.png) | ![Mobile Responsive Compare](docs/screenshots/07-mobile-responsive.png) |

### Measured Frontend Benchmark Results (`node my-frontend/scripts/benchmark.mjs`)
| Metric | Result |
| :--- | :--- |
| Production Build Time (`tsc -b && vite build`) | **810 ms** *(Vite transform: 233 ms)* |
| Total Bundle Size (raw / gzip) | **342.88 KB raw / 107.28 KB gzip** |
| — JavaScript (`index-*.js`) | 332.02 KB raw / 104.63 KB gzip |
| — CSS (`index-*.css`) | 10.86 KB raw / 2.65 KB gzip |
| 120-Candidate Filter + Sort + Top-10 (1,000 runs) | **0.0308 ms / op** |
| Client Intent Classification (50,000 runs) | **0.126 µs / op** |

---

## Cross-Platform Desktop Client (`desktop-qml/` — Qt 6 / QML)

A lightweight native **Qt 6 Quick / QML** desktop application sharing the same Spring Boot REST API (`/api/sessions`, `/api/resumes`, `/api/resumes/upload`, `/api/resumes/text`, `/api/sessions/{id}/trace`) with an **Add Resumes** tab (native `FileDialog` + paste-text form) and real backend error banners (no Demo Mode shortlist).

- **Local Linux Install (Verified):** Built natively with **Qt 6.12.1 + CMake** → **203 KB** executable installed at `~/.local/bin/talentmatch-desktop` with desktop launcher entry.
- **Prebuilt Binaries (Linux, Windows `.exe` + DLLs, macOS `.app`):** [`.github/workflows/desktop-release.yml`](.github/workflows/desktop-release.yml) automatically builds and uploads downloadable artifacts for all three operating systems (Qt `6.10.*` for macOS AGL compatibility + `windeployqt` on `windows-latest`).

| OS | One-Command Build & Install Script | Output Location |
| :--- | :--- | :--- |
| **Linux** | `./desktop-qml/install-linux.sh` | `~/.local/bin/talentmatch-desktop` + `.desktop` menu entry |
| **Windows** | `powershell -ExecutionPolicy Bypass -File .\desktop-qml\install-windows.ps1` | `%LOCALAPPDATA%\Programs\TalentMatchAI\talentmatch-desktop.exe` + Desktop shortcut |
| **macOS** | `./desktop-qml/install-macos.sh` | `/Applications/TalentMatch AI.app` |

### Packaging & Distribution ([`v1.3.0`](https://github.com/Kaal581993/Agentic-Profile-Matching-using-Spring/releases/tag/v1.3.0))
| Platform / Registry | Package Files | Install / Submit Command |
| :--- | :--- | :--- |
| **GitHub Releases** | [`.github/workflows/desktop-release.yml`](.github/workflows/desktop-release.yml) | [`v1.3.0`](https://github.com/Kaal581993/Agentic-Profile-Matching-using-Spring/releases/tag/v1.3.0) publishes Spring Boot JAR (`219.2 MB`), React bundle (`115.9 KB`), Linux binary (`266.2 KB`), `.deb` (`54.3 KB`), Windows `.zip` (`38.2 MB`, `windeployqt`), macOS `.tar.gz` (`49.3 KB`), `SHA256SUMS.txt`, `PKGBUILD`, and WinGet manifests |
| **Debian / Ubuntu (`.deb`)** | [`packaging/debian/build-deb.sh`](packaging/debian/build-deb.sh) | `sudo apt install ./talentmatch-desktop_1.3.0_amd64.deb` |
| **Arch / Garuda (AUR)** | [`packaging/aur/PKGBUILD`](packaging/aur/PKGBUILD) | `cd packaging/aur && makepkg -si && makepkg --printsrcinfo > .SRCINFO` *(push to `ssh://aur@aur.archlinux.org/talentmatch-desktop-git.git` with your AUR SSH key)* |
| **Windows (WinGet)** | [`packaging/winget/`](packaging/winget/) (`Kaal581993.TalentMatchAI`) | Real `v1.3.0` `InstallerSha256` already populated — submit PR to `microsoft/winget-pkgs` via `wingetcreate submit` |

### Garuda / Arch Linux AUR Package (`packaging/aur/PKGBUILD`)

A ready-to-submit **Qt 6 + QML + CMake** AUR package is included at [`packaging/aur/PKGBUILD`](packaging/aur/PKGBUILD) (`talentmatch-desktop-git`, MIT license, verified MIT [`LICENSE`](LICENSE) and desktop entry [`desktop-qml/assets/talentmatch-desktop.desktop`](desktop-qml/assets/talentmatch-desktop.desktop)):

```bash
# 1. Test building and installing locally on Garuda / Arch Linux
cd packaging/aur
makepkg -si

# 2. Generate .SRCINFO (required by AUR on every commit)
makepkg --printsrcinfo > .SRCINFO

# 3. Push PKGBUILD and .SRCINFO to your AUR remote
git clone ssh://aur@aur.archlinux.org/talentmatch-desktop-git.git aur-repo
cp PKGBUILD .SRCINFO aur-repo/
cd aur-repo && git add PKGBUILD .SRCINFO && git commit -m "Initial upload: talentmatch-desktop-git" && git push
```

### Verified Desktop & Backend Benchmarks
| Component | Metric | Verified Result |
| :--- | :--- | :--- |
| **Backend Eval Suite** | 26-scenario Golden Evals (`./mvnw test`) | **26 / 26 PASS** (`Recall@10 = 1.0`, Grounding `100%`, Decision `100%`, Security `100%`) |
| **Backend Retrieval** | 120-resume Round 1 Lucene BM25 funnel | **Top 10 in `< 500 ms`** |
| **Backend Unit Suite** | All unit + workflow + eval tests | **148 / 148 PASS** (CI green on JDK 21) |
| **QML Desktop Binary** | Compiled native Linux executable (`Qt 6.12.1`) | **203 KB** (`~/.local/bin/talentmatch-desktop`) |
| **Release CI Matrix** | GitHub Actions `desktop-release.yml` ([`v1.3.0` run `51594078258`](https://github.com/Kaal581993/Agentic-Profile-Matching-using-Spring/actions/runs/51594078258)) | **JAR ✅ · React ✅ · Linux + `.deb` ✅ · Windows `.zip` ✅ · macOS `.app` ✅** |

### Awesome-List Submission Template
A ready-to-submit PR description adapted for **TalentMatch AI (`resume-matching-agent-app`)** is included at [`docs/AWESOME_LIST_PR.md`](docs/AWESOME_LIST_PR.md).

---

## Getting Started (Local Development)

- **Default Hosted LLM (Zero Secret Committed):** `application.properties` defaults chat to **Kilo Gateway** (`https://ai-gateway.kilo.ai/api/v1`) with **`nvidia/nemotron-3.5-super-vl:free`** (verified returning clean structured JSON — `nvidia/nemotron-3-ultra-550b-a55b:free` currently returns HTTP `404` upstream at Nvidia) and embeddings to local Ollama `mxbai-embed-large:latest` (`1024`-dim). `RecruitmentTools` deserializes extracted JD requirements through lenient DTOs (`ScoringWeights.normalized(...)`) so unnormalized LLM weights are scaled safely to sum to `1.0`. Override any value via env vars or untracked `.env.local`.

### Prerequisites
- Java 21+ (`JAVA_HOME` configured — required by `langgraph4j-core 2.0.0-beta3`)
- Node.js 20+ & npm (for `my-frontend/`)
- Qt 6.5+ & CMake 3.20+ (optional, for `desktop-qml/`)
- Docker (for `pgvector/pgvector:pg16` via `compose.yaml` on port `5432` and Testcontainers)
- Local Ollama (`http://127.0.0.1:11434/v1`) with `mxbai-embed-large:latest` for embeddings (or override `OPENAI_EMBEDDING_*` for Gemini/OpenAI)
- Optional: API key exported via env / `.env.local` if overriding the default free Kilo Gateway Nemotron chat model

### Hot Reload & Local Database Notes
- **Strict Port `5432` Routing:** `spring.docker.compose.enabled=false` prevents Spring Boot from starting a duplicate Postgres container on a random port; it always connects to `jdbc:postgresql://localhost:5432/resume_matcher`.
- **Hot Reload:** Backend uses `spring-boot-devtools` (`LiveReload :35729`) with [`src/main/resources/META-INF/spring-devtools.properties`](src/main/resources/META-INF/spring-devtools.properties) keeping `langgraph4j` and `async-generator` inside `RestartClassLoader` (prevents `ClassCastException` on `JobRequirements`/domain records during state cloning). Frontend uses Vite HMR (`strictPort: true`, `http://localhost:5173`).
- **`pgvector` Dimensions & Gemini Notes:** Keep `EMBEDDING_DIMENSIONS` consistent with your existing `vector_store` table (`1024` for Ollama `mxbai-embed-large`, `3072` for Gemini `gemini-embedding-001`, `1536` for OpenAI `text-embedding-3-small`). `./scripts/run-local.sh --provider=gemini` replaces the deprecated `text-embedding-004` model and automatically reuses local Ollama (`1024`-dim) when running to match the existing schema and avoid extra API cost. If Gemini chat returns `402 RESOURCE_EXHAUSTED`, your AI Studio project's prepayment credits are depleted — fund it at AI Studio billing or use `--provider=kilo` / `--provider=ollama`. Drop/recreate `vector_store` when switching embedding dimensions.
- **Desktop Warnings (Linux):** `./scripts/run-local.sh --with-desktop` launches `talentmatch-desktop` with `QT_QUICK_CONTROLS_STYLE=Fusion` and `LC_ALL=C.UTF-8` to suppress upstream KDE Breeze binding-loop and `xkbcommon` compose warnings.

### Useful Commands
```bash
# One-command local startup (PostgreSQL :5432 + Spring Boot :8080 + React :5173)
# Interactive provider menu (strict native credential isolation):
#   gemini/claude/codex read ONLY native env/app credentials; ONLY provider=kilo reads Kilo credentials
./scripts/run-local.sh                     # Interactive choice + DB + Backend + Frontend
./scripts/run-local.sh --provider=kilo     # Kilo Gateway chat (Nemotron free) + local Ollama mxbai-embed-large
./scripts/run-local.sh --provider=gemini   # Native GEMINI_API_KEY (gemini-3.5-flash-lite) + local Ollama mxbai-embed-large (fallback: gemini-embedding-001)
./scripts/run-local.sh --provider=claude   # Native ANTHROPIC_API_KEY only
./scripts/run-local.sh --provider=codex    # Native OPENAI_API_KEY / ~/.codex/auth.json
./scripts/run-local.sh --provider=ollama   # 100% local Ollama (no API key needed)
./scripts/run-local.sh --with-desktop      # Also launch installed Qt6/QML desktop app
./scripts/run-local.sh --backend-only      # DB + Backend only

# Backend: compile & run unit tests + 26-scenario Golden Eval Suite
./mvnw clean test -Dtest='!*ApplicationTests' -B

# Start local PostgreSQL + pgvector container
docker compose up -d

# Frontend: dev server, lint, production build, and benchmarks
cd my-frontend
npm run dev
npm run lint && npm run build
node scripts/benchmark.mjs
```
