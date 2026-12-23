# Pull Request Description — Awesome Lists (`resume-matching-agent-app`)

> Ready-to-submit Pull Request template adapted for **TalentMatch AI (`resume-matching-agent-app`)** — suitable for Awesome lists such as `awesome-spring`, `awesome-ai-agents`, `awesome-java`, or `awesome-qt`.

---

## Description

Adds **TalentMatch AI (`resume-matching-agent-app`)** to the AI Agents / Developer Tools section.

## Why It Fits This List

- **Production-grade Java agentic architecture:** Built with **Spring Boot 4.2.1**, **Spring AI 2.1.1**, and **LangGraph4j 2.0.0-beta3** implementing a deterministic 3-round screening state machine (`START → Parse JD → Extract Requirements → Search Resumes → Rank Candidates → Generate Report → Human Feedback Loop → END`).
- **Hybrid RAG + deterministic guardrails:** Combines properly tokenized **Apache Lucene BM25** (separate per-skill terms + `DoublePoint` range queries) with **PostgreSQL `pgvector`** via Reciprocal Rank Fusion (RRF), quote-level citation verification, prompt-injection sanitization, and sandboxed file tools.
- **Persistent auditability & CI eval gate:** Stores immutable `execution_traces` and `agent_checkpoints` in PostgreSQL, ships with a **26-scenario Golden Eval Suite** (`100%` pass rate, `Recall@10 = 1.0`), and gates every PR in GitHub Actions.
- **Web + cross-platform native desktop clients:** Includes a **Vite 8 + React 19 + TypeScript 7 + TanStack Router** web app (`107.28 KB` gzip) and a lightweight **Qt 6 / QML** native desktop client (`133 KB` Linux binary, plus automated Windows `.exe` and macOS `.app` builds + Garuda/Arch AUR `PKGBUILD`).

## Entry Added

```markdown
- [TalentMatch AI (resume-matching-agent-app)](https://github.com/Kaal581993/Agentic-Profile-Matching-using-Spring) - Agentic candidate matching and multi-round resume screening system built with Spring Boot, Spring AI, LangGraph4j, Lucene BM25, pgvector, React + TanStack Router, and a cross-platform Qt 6 / QML desktop client.
```

## Checklist

- [x] The link points to the official repository (`https://github.com/Kaal581993/Agentic-Profile-Matching-using-Spring`).
- [ ] The entry is placed in alphabetical order within the appropriate category *(confirm before submitting PR)*.
- [x] The description is concise, objective, and follows standard Awesome-list formatting guidelines.

---

## Quick Tips Before Opening the PR

- **Check `CONTRIBUTING.md` first:** Many Awesome lists enforce strict rules (no trailing periods, alphabetical sorting, minimum star count, or exact bullet style) and auto-close PRs that violate formatting checks.
- **Match the exact bullet style:** Check whether the target list uses `- [Name](url) - Description.` or `* [Name](url): Description` and adjust the snippet above to match neighboring entries.
