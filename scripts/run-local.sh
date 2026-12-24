#!/usr/bin/env bash
set -euo pipefail

# One-command local launcher for TalentMatch AI (PostgreSQL :5432 + Spring Boot :8080 + React :5173 + optional QML desktop)
# Lets you choose between Kilo Gateway, Gemini, Claude, Codex/OpenAI, or local Ollama credentials dynamically.
# Strict credential isolation: gemini/claude/codex read ONLY native env/app credentials; ONLY provider=kilo reads Kilo credentials.
# NEVER hardcodes, prints, or commits any secret API key or password.
#
# Usage:
#   ./scripts/run-local.sh                     # Interactive provider menu + DB + Backend + Frontend
#   ./scripts/run-local.sh --provider=kilo     # kilo | gemini | claude | codex | ollama
#   ./scripts/run-local.sh --with-desktop      # Also launch installed talentmatch-desktop QML app
#   ./scripts/run-local.sh --backend-only      # DB + Backend (:8080) only
#
# Optional env overrides (or place in untracked .env.local):
#   DB_URL, DB_USER, DB_PASSWORD
#   AI_PROVIDER (kilo | gemini | claude | codex | ollama)
#   OPENAI_CHAT_BASE_URL, OPENAI_CHAT_API_KEY, OPENAI_CHAT_MODEL
#   OPENAI_EMBEDDING_BASE_URL, OPENAI_EMBEDDING_API_KEY, OPENAI_EMBEDDING_MODEL, EMBEDDING_DIMENSIONS

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="${ROOT_DIR}/logs"
mkdir -p "${LOG_DIR}"

WITH_DESKTOP=false
BACKEND_ONLY=false
PROVIDER="${AI_PROVIDER:-}"

for arg in "$@"; do
  case "${arg}" in
    --with-desktop) WITH_DESKTOP=true ;;
    --backend-only) BACKEND_ONLY=true ;;
    --provider=*) PROVIDER="${arg#--provider=}" ;;
    -h|--help)
      sed -n '3,19p' "$0"
      exit 0
      ;;
    *)
      echo "Unknown option: ${arg} (use --help for usage)" >&2
      exit 1
      ;;
  esac
done

# Load optional untracked .env.local
if [[ -f "${ROOT_DIR}/.env.local" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "${ROOT_DIR}/.env.local"
  set +a
fi

port_open() {
  local host="$1" port="$2"
  (exec 3<>"/dev/tcp/${host}/${port}") >/dev/null 2>&1
}

# Read credential dynamically from local system configs (stdout only captured into vars — NEVER printed)
read_cred() {
  local target="$1"
  python3 - "$target" <<'PY'
import json, os, pathlib, sys

target = sys.argv[1]
home = pathlib.Path.home()

def load_json(path):
    try:
        return json.loads(path.read_text(errors="replace")) if path.exists() else {}
    except Exception:
        return {}

kilo_auth = load_json(home / ".local/share/kilo/auth.json")
kilo_sec = load_json(home / ".kilocode/secrets.json")
kilo_ext = kilo_sec.get("kilo code.kilo-code") if isinstance(kilo_sec.get("kilo code.kilo-code"), dict) else {}
codex_auth = load_json(home / ".codex/auth.json")
claude_cfg = load_json(home / ".claude/settings.json")

kilo_tok = (kilo_auth.get("kilo") or {}).get("access") or kilo_ext.get("kilocodeToken") or ""
kilo_model = ""
raw_cfg = kilo_ext.get("roo_cline_config_api_config")
if raw_cfg:
    try:
        cfg = json.loads(raw_cfg) if isinstance(raw_cfg, str) else raw_cfg
        active = cfg.get("currentApiConfigName", "default")
        kilo_model = ((cfg.get("apiConfigs") or {}).get(active) or {}).get("kilocodeModel") or ""
    except Exception:
        pass

if target == "kilo":
    print(f"{os.environ.get('KILO_API_KEY') or kilo_tok}\t{kilo_model}")
elif target == "gemini":
    # Strict native-only lookup: env vars only (no Kilo auth.json / kilocode fallback)
    key = os.environ.get("GEMINI_API_KEY") or os.environ.get("GOOGLE_API_KEY") or ""
    print(f"{key}\tgemini-3.5-flash-lite")
elif target == "claude":
    # Strict native-only lookup: ANTHROPIC_API_KEY only (no Kilo Gateway fallback)
    key = os.environ.get("ANTHROPIC_API_KEY") or ""
    vertex = str((claude_cfg.get("env") or {}).get("CLAUDE_CODE_USE_VERTEX") or "")
    if key:
        print(f"direct\t{key}\tclaude-sonnet-4-5")
    else:
        print(f"vertex:{vertex}\t\t")
elif target == "codex":
    key = os.environ.get("OPENAI_API_KEY") or codex_auth.get("OPENAI_API_KEY") or ""
    oauth = (codex_auth.get("tokens") or {}).get("access_token") or ""
    if key:
        print(f"api\t{key}\tgpt-4o-mini")
    elif oauth:
        print(f"oauth\t{oauth}\tgpt-4o-mini")
    else:
        print("none\t\t")
PY
}

# Interactive provider selection menu when --provider / AI_PROVIDER is not specified
if [[ -z "${PROVIDER}" ]]; then
  if [[ -t 0 ]]; then
    echo "Select AI provider credentials to load from this system:"
    echo "  1) kilo    — Kilo Gateway only (free models like Nemotron; embeddings via local Ollama if running)"
    echo "  2) gemini  — Native Google Gemini API key (GEMINI_API_KEY / GOOGLE_API_KEY; model: gemini-3.5-flash-lite)"
    echo "  3) claude  — Native Anthropic API key (ANTHROPIC_API_KEY)"
    echo "  4) codex   — Native OpenAI / Codex CLI auth (OPENAI_API_KEY or ~/.codex/auth.json)"
    echo "  5) ollama  — Local Ollama (http://127.0.0.1:11434/v1 — no API key needed)"
    read -rp "Choice [1-5, default 1]: " choice
    case "${choice:-1}" in
      1|kilo)   PROVIDER="kilo" ;;
      2|gemini) PROVIDER="gemini" ;;
      3|claude) PROVIDER="claude" ;;
      4|codex)  PROVIDER="codex" ;;
      5|ollama) PROVIDER="ollama" ;;
      *) echo "Invalid choice: ${choice}" >&2; exit 1 ;;
    esac
  else
    PROVIDER="kilo"
  fi
fi

# Configure Chat + Embedding endpoints cleanly (Spring AI 2.1.1 appends /chat/completions and /embeddings directly!)
configure_ollama_embeddings_fallback() {
  if port_open 127.0.0.1 11434; then
    export OPENAI_EMBEDDING_BASE_URL="${OPENAI_EMBEDDING_BASE_URL:-http://127.0.0.1:11434/v1}"
    export OPENAI_EMBEDDING_API_KEY="${OPENAI_EMBEDDING_API_KEY:-ollama}"
    export OPENAI_EMBEDDING_MODEL="${OPENAI_EMBEDDING_MODEL:-mxbai-embed-large:latest}"
    export EMBEDDING_DIMENSIONS="${EMBEDDING_DIMENSIONS:-1024}"
    echo "[ai] Embeddings -> local Ollama (${OPENAI_EMBEDDING_MODEL}, dim=${EMBEDDING_DIMENSIONS})"
  else
    echo "[ai] WARNING: Selected chat provider has no /embeddings endpoint and Ollama (:11434) is not running." >&2
    echo "     Resume uploads will fail unless you start Ollama (with mxbai-embed-large) or set OPENAI_EMBEDDING_* env vars." >&2
  fi
}

case "${PROVIDER}" in
  kilo)
    IFS=$'\t' read -r TOKEN DETECTED_MODEL < <(read_cred kilo) || true
    # Guard against removed upstream free model found in older local config
    if [[ "${DETECTED_MODEL}" == "nvidia/nemotron-3-ultra-550b-a55b:free" || -z "${DETECTED_MODEL}" ]]; then
      echo "[ai] Note: replacing unavailable/empty Kilo model '${DETECTED_MODEL:-none}' with verified free model 'nvidia/nemotron-3.5-super-vl:free'."
      DETECTED_MODEL="nvidia/nemotron-3.5-super-vl:free"
    fi
    TOKEN="${TOKEN:-free-tier}"
    export OPENAI_CHAT_BASE_URL="${OPENAI_CHAT_BASE_URL:-https://ai-gateway.kilo.ai/api/v1}"
    export OPENAI_CHAT_API_KEY="${OPENAI_CHAT_API_KEY:-${TOKEN}}"
    export OPENAI_CHAT_MODEL="${OPENAI_CHAT_MODEL:-${DETECTED_MODEL}}"
    export OPENAI_API_KEY="${OPENAI_API_KEY:-${TOKEN}}"
    unset TOKEN
    echo "[ai] Chat -> Kilo Gateway (${OPENAI_CHAT_BASE_URL}, model=${OPENAI_CHAT_MODEL}, key=REDACTED)"
    configure_ollama_embeddings_fallback
    ;;

  gemini)
    IFS=$'\t' read -r TOKEN DETECTED_MODEL < <(read_cred gemini) || true
    if [[ -z "${TOKEN:-}" ]]; then
      echo "[ai] ERROR: No native Gemini API key found. Export GEMINI_API_KEY (or add GEMINI_API_KEY=... to untracked .env.local)." >&2
      echo "     (Kilo credentials are no longer used when --provider=gemini is selected.)" >&2
      exit 1
    fi
    export OPENAI_CHAT_BASE_URL="${OPENAI_CHAT_BASE_URL:-https://generativelanguage.googleapis.com/v1beta/openai}"
    export OPENAI_CHAT_API_KEY="${OPENAI_CHAT_API_KEY:-${TOKEN}}"
    export OPENAI_CHAT_MODEL="${OPENAI_CHAT_MODEL:-${DETECTED_MODEL}}"
    export OPENAI_API_KEY="${OPENAI_API_KEY:-${TOKEN}}"
    unset TOKEN
    echo "[ai] Chat -> Gemini OpenAI-compat (${OPENAI_CHAT_MODEL}, key=REDACTED)"
    echo "[ai] Note: If Gemini returns 402 RESOURCE_EXHAUSTED, add prepayment credits at https://aistudio.google.com/billing or switch to --provider=kilo / --provider=ollama."
    if port_open 127.0.0.1 11434; then
      configure_ollama_embeddings_fallback
    else
      export OPENAI_EMBEDDING_BASE_URL="${OPENAI_EMBEDDING_BASE_URL:-https://generativelanguage.googleapis.com/v1beta/openai}"
      export OPENAI_EMBEDDING_API_KEY="${OPENAI_EMBEDDING_API_KEY:-${OPENAI_CHAT_API_KEY}}"
      export OPENAI_EMBEDDING_MODEL="${OPENAI_EMBEDDING_MODEL:-gemini-embedding-001}"
      export EMBEDDING_DIMENSIONS="${EMBEDDING_DIMENSIONS:-3072}"
      echo "[ai] Embeddings -> Gemini (${OPENAI_EMBEDDING_MODEL}, dim=${EMBEDDING_DIMENSIONS}; start Ollama to reuse 1024-dim mxbai-embed-large)"
    fi
    ;;

  claude)
    IFS=$'\t' read -r MODE TOKEN DETECTED_MODEL < <(read_cred claude) || true
    if [[ "${MODE}" == "direct" && -n "${TOKEN}" ]]; then
      export OPENAI_CHAT_BASE_URL="${OPENAI_CHAT_BASE_URL:-https://api.anthropic.com/v1}"
      export OPENAI_CHAT_API_KEY="${OPENAI_CHAT_API_KEY:-${TOKEN}}"
      export OPENAI_CHAT_MODEL="${OPENAI_CHAT_MODEL:-${DETECTED_MODEL}}"
      export OPENAI_API_KEY="${OPENAI_API_KEY:-${TOKEN}}"
      echo "[ai] Chat -> Native Anthropic API (${OPENAI_CHAT_MODEL}, key=REDACTED)"
    else
      if [[ "${MODE}" == "vertex:1" || "${MODE}" == "vertex:true" ]]; then
        echo "[ai] ERROR: Native ~/.claude/settings.json is configured for Google Vertex AI (no direct ANTHROPIC_API_KEY)." >&2
      else
        echo "[ai] ERROR: No native ANTHROPIC_API_KEY found." >&2
      fi
      echo "     Export ANTHROPIC_API_KEY (or add it to .env.local), or explicitly choose --provider=kilo to route via Kilo Gateway." >&2
      exit 1
    fi
    unset TOKEN
    configure_ollama_embeddings_fallback
    ;;

  codex)
    IFS=$'\t' read -r MODE TOKEN DETECTED_MODEL < <(read_cred codex) || true
    if [[ "${MODE}" == "none" || -z "${TOKEN}" ]]; then
      echo "[ai] ERROR: No OpenAI/Codex credential found in OPENAI_API_KEY or ~/.codex/auth.json." >&2
      exit 1
    fi
    if [[ "${MODE}" == "oauth" ]]; then
      echo "[ai] WARNING: ~/.codex/auth.json holds a Codex OAuth token (not a standard OpenAI API billing key); OpenAI /v1 calls may return 401/403 unless OPENAI_API_KEY is set." >&2
    fi
    export OPENAI_CHAT_BASE_URL="${OPENAI_CHAT_BASE_URL:-https://api.openai.com/v1}"
    export OPENAI_CHAT_API_KEY="${OPENAI_CHAT_API_KEY:-${TOKEN}}"
    export OPENAI_CHAT_MODEL="${OPENAI_CHAT_MODEL:-${DETECTED_MODEL}}"
    export OPENAI_EMBEDDING_BASE_URL="${OPENAI_EMBEDDING_BASE_URL:-https://api.openai.com/v1}"
    export OPENAI_EMBEDDING_API_KEY="${OPENAI_EMBEDDING_API_KEY:-${TOKEN}}"
    export OPENAI_EMBEDDING_MODEL="${OPENAI_EMBEDDING_MODEL:-text-embedding-3-small}"
    export EMBEDDING_DIMENSIONS="${EMBEDDING_DIMENSIONS:-1536}"
    export OPENAI_API_KEY="${OPENAI_API_KEY:-${TOKEN}}"
    unset TOKEN
    echo "[ai] Chat + Embeddings -> OpenAI/Codex (${OPENAI_CHAT_MODEL}, key=REDACTED)"
    ;;

  ollama)
    if ! port_open 127.0.0.1 11434; then
      echo "[ai] ERROR: Local Ollama is not listening on 127.0.0.1:11434." >&2
      exit 1
    fi
    export OPENAI_CHAT_BASE_URL="${OPENAI_CHAT_BASE_URL:-http://127.0.0.1:11434/v1}"
    export OPENAI_CHAT_API_KEY="${OPENAI_CHAT_API_KEY:-ollama}"
    export OPENAI_CHAT_MODEL="${OPENAI_CHAT_MODEL:-qwen3:4b-instruct-2507-q4_K_M}"
    export OPENAI_EMBEDDING_BASE_URL="${OPENAI_EMBEDDING_BASE_URL:-http://127.0.0.1:11434/v1}"
    export OPENAI_EMBEDDING_API_KEY="${OPENAI_EMBEDDING_API_KEY:-ollama}"
    export OPENAI_EMBEDDING_MODEL="${OPENAI_EMBEDDING_MODEL:-mxbai-embed-large:latest}"
    export EMBEDDING_DIMENSIONS="${EMBEDDING_DIMENSIONS:-1024}"
    export OPENAI_API_KEY="${OPENAI_API_KEY:-ollama}"
    echo "[ai] Chat + Embeddings -> Local Ollama (chat=${OPENAI_CHAT_MODEL}, embed=${OPENAI_EMBEDDING_MODEL}, dim=${EMBEDDING_DIMENSIONS})"
    ;;

  *)
    echo "[ai] ERROR: Unknown provider '${PROVIDER}'. Use: kilo | gemini | claude | codex | ollama" >&2
    exit 1
    ;;
esac

# Database connection defaults (strictly port 5432 / resume_matcher)
export DB_URL="${DB_URL:-jdbc:postgresql://localhost:5432/resume_matcher}"
export DB_USER="${DB_USER:-postgres}"

if port_open 127.0.0.1 5432; then
  echo "[db] PostgreSQL already listening on 127.0.0.1:5432 (${DB_URL})."
else
  echo "[db] Starting PostgreSQL + pgvector via docker compose (5432:5432)..."
  (cd "${ROOT_DIR}" && docker compose up -d)
  for _ in $(seq 1 30); do
    if port_open 127.0.0.1 5432; then
      break
    fi
    sleep 1
  done
  if ! port_open 127.0.0.1 5432; then
    echo "[db] ERROR: PostgreSQL did not open port 5432 in time." >&2
    exit 1
  fi
fi

if [[ -z "${DB_PASSWORD:-}" ]]; then
  if [[ -t 0 ]]; then
    read -rsp "[db] Enter DB_PASSWORD for user '${DB_USER}' (hidden): " DB_PASSWORD
    echo
    export DB_PASSWORD
  else
    echo "[db] ERROR: DB_PASSWORD is not set (export DB_PASSWORD or add it to .env.local)." >&2
    exit 1
  fi
fi

PIDS=()
cleanup() {
  echo
  echo "[shutdown] Stopping app services (leaving PostgreSQL running)..."
  for pid in "${PIDS[@]:-}"; do
    if [[ -n "${pid}" ]] && kill -0 "${pid}" >/dev/null 2>&1; then
      kill "${pid}" >/dev/null 2>&1 || true
    fi
  done
  wait >/dev/null 2>&1 || true
  echo "[shutdown] Done."
}
trap cleanup INT TERM EXIT

# Start Spring Boot backend (:8080) with DevTools hot reload
echo "[backend] Starting Spring Boot on http://localhost:8080 (logs: logs/backend.log)..."
(cd "${ROOT_DIR}" && ./mvnw spring-boot:run -B) >"${LOG_DIR}/backend.log" 2>&1 &
BACKEND_PID=$!
PIDS+=("${BACKEND_PID}")

echo "[backend] Waiting for port 8080..."
for _ in $(seq 1 60); do
  if port_open 127.0.0.1 8080; then
    echo "[backend] Ready on http://localhost:8080"
    break
  fi
  if ! kill -0 "${BACKEND_PID}" >/dev/null 2>&1; then
    echo "[backend] ERROR: Spring Boot exited early. Check logs/backend.log:" >&2
    tail -n 30 "${LOG_DIR}/backend.log" >&2 || true
    exit 1
  fi
  sleep 1
done

# Start Vite React frontend (:5173) with HMR unless --backend-only
if [[ "${BACKEND_ONLY}" == false ]]; then
  if [[ ! -d "${ROOT_DIR}/my-frontend/node_modules" ]]; then
    echo "[frontend] Installing npm dependencies..."
    (cd "${ROOT_DIR}/my-frontend" && npm install)
  fi
  echo "[frontend] Starting Vite React app on http://localhost:5173 (logs: logs/frontend.log)..."
  (cd "${ROOT_DIR}/my-frontend" && npm run dev) >"${LOG_DIR}/frontend.log" 2>&1 &
  FRONTEND_PID=$!
  PIDS+=("${FRONTEND_PID}")
  for _ in $(seq 1 20); do
    if port_open 127.0.0.1 5173; then
      echo "[frontend] Ready on http://localhost:5173"
      break
    fi
    sleep 0.5
  done
fi

if [[ "${WITH_DESKTOP}" == true ]]; then
  if command -v talentmatch-desktop >/dev/null 2>&1; then
    echo "[desktop] Launching talentmatch-desktop..."
    QT_QUICK_CONTROLS_STYLE="${QT_QUICK_CONTROLS_STYLE:-Fusion}" LC_ALL="${LC_ALL:-C.UTF-8}" \
      talentmatch-desktop >"${LOG_DIR}/desktop.log" 2>&1 &
    PIDS+=("$!")
  else
    echo "[desktop] WARNING: talentmatch-desktop not found on PATH." >&2
  fi
fi

echo
echo "=== TalentMatch AI running locally ==="
echo "  AI Provider : ${PROVIDER} (chat=${OPENAI_CHAT_MODEL}, embed=${OPENAI_EMBEDDING_MODEL:-unset})"
echo "  Backend API : http://localhost:8080 (DevTools LiveReload :35729)"
if [[ "${BACKEND_ONLY}" == false ]]; then
  echo "  Web UI      : http://localhost:5173 (Vite HMR enabled)"
fi
echo "  Database    : ${DB_URL}"
echo "  Logs        : ${LOG_DIR}/"
echo "  Press Ctrl+C to stop all services."
echo

wait
