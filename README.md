# Candidate Matching & Screening Agent (Java + Spring Boot + Spring AI)

An agentic candidate matching and multi-round resume screening system built with **Java 17**, **Spring Boot 4.2.1**, **Spring AI 2.1.1**, **LangGraph4j 2.0.0-beta3**, **Apache Lucene 9.12.3**, and **PostgreSQL + `pgvector`**, implementing the requirements in [problem-statement.md](problem-statement.md).

See [project-implementation-plan.md](project-implementation-plan.md) for the full HLD, LLD patterns, mentoring guide, and 360-degree test/boundary plan.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language & Build | Java 17, Maven (`./mvnw`) |
| Framework | Spring Boot `4.2.1` (WebMVC, Validation, Data JPA, Actuator, Docker Compose) |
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
| **Phase 0** | Project Init, `pom.xml`, `compose.yaml`, Config | 🟡 **~90%** | `pom.xml` updated & verified (`./mvnw dependency:resolve` passes). `compose.yaml` (`pgvector/pgvector:pg16`) present. Remaining: configure `application.properties`/`application.yml` & remove duplicate `postgresContainer()` in `TestcontainersConfiguration.java`. |
| **Phase 1** | Domain Records, JPA Entities, Repositories, `MatchingAgentState` | 🟡 **~75%** | All 3 JPA `@Entity` classes, 7 immutable domain `record`s (incl. `ScoringWeights`, `RankedCandidate`), and 3 `enum`s are complete and compile cleanly (`javac --release 17`). Remaining: implement `MatchingAgentState` (LangGraph4j `AgentState`), add 3 JPA repositories, and add Jackson round-trip unit test. |
| **Phase 2** | Ingestion, Safe File Tools, Lucene BM25 + `pgvector` + RRF | ⚪ **Scaffolded** | Empty placeholder files created; implementation not started. |
| **Phase 3** | Spring AI `@Tool` Suite, Prompt Guard, Grounding Verifier | ⚪ **Scaffolded** | Empty placeholder files created; implementation not started. |
| **Phase 4** | LangGraph4j StateGraph & Multi-Round Screening Pipeline | ⚪ **Scaffolded** | Empty placeholder node files created; implementation not started. |
| **Phase 5** | Chat API/CLI, Iterative Refinement, Rank Delta Explainer | ⚪ **Scaffolded** | Empty placeholder controller/service files created; implementation not started. |
| **Phase 6** | 25+ Eval Suite, Boundary Tests, GitHub Actions CI Gate | ⚪ **Not Started** | Planned per [project-implementation-plan.md](project-implementation-plan.md). |

---

## Phase 1 Artifacts Implemented

Located under `src/main/java/com/airtribe/recruiter/entities/`:

- **JPA Entities (PostgreSQL):**
  - `CandidateEntity` (`candidates` + `candidate_skills` collection table, unique `raw_text_hash` for idempotent ingestion)
  - `AgentCheckpointEntity` (`agent_checkpoints`, indexed by `(session_id, step_index)`, `TEXT` JSON snapshot)
  - `ExecutionTraceEntity` (`execution_traces`, indexed by `(session_id, created_at)`, immutable append-only trace)
- **Immutable Domain Records:**
  - `ScoringWeights` (validates non-negative weights summing to `1.0`, `defaults()` = `0.60 / 0.25 / 0.15`)
  - `JobRequirements`, `EvidenceCitation`, `CandidateEvaluation`, `RankedCandidate`, `RankSnapshot`, `MatchReport`
- **Enums:**
  - `Recommendation` (`HIRE`, `BORDERLINE`, `NO_HIRE`), `Round` (`ROUND_1`, `ROUND_2`, `ROUND_3`), `EventType` (`NODE_START`, `NODE_END`, `TOOL_CALL`, `ERROR`, `SECURITY_BLOCK`, `VERIFICATION`)

### Known Cleanup Items (Before Phases 2–5)
- `state/MatchingAgentState.java` is currently pseudocode and must be implemented extending LangGraph4j `AgentState` so `./mvnw clean compile` passes end to end.
- `TestcontainersConfiguration.java` defines two `@ServiceConnection` `PostgreSQLContainer` beans (`pgvector/pgvector:pg16` and `postgres:latest`); remove the plain `postgres:latest` bean.
- Minor placeholder naming/package cleanups to do before writing Phase 2+: rename `PathSandbocGuard.java` → `PathSandboxGuard.java`, replace duplicate `cli/TraceController.java` with `CliChatRunner.java`, move `DocumentParserPort.java` to `domain/ports/`, `PromptInjectionSanitizer.java` to `infrastructure/security/`, and `GroundingVerifierService.java` to `agent/verification/`.

---

## Getting Started (Local Development)

### Prerequisites
- Java 17+ (`JAVA_HOME` configured)
- Docker (for `pgvector/pgvector:pg16` via `compose.yaml` and Testcontainers)
- OpenAI API key exported as `OPENAI_API_KEY` (or configure Ollama profile)

### Useful Commands
```bash
# Resolve and verify all Maven dependencies
./mvnw dependency:resolve

# Start local PostgreSQL + pgvector container
docker compose up -d

# Compile once MatchingAgentState.java is implemented
./mvnw clean compile
```
