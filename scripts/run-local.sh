#!/usr/bin/env bash
set -euo pipefail

# One-command local launcher for TalentMatch AI (PostgreSQL + Spring Boot + React + optional QML desktop)
# Reads the Kilo Gateway token dynamically from local config at runtime — never hardcodes secrets.
#
# Usage:
#   ./scripts/run-local.sh                 # DB + Backend (:8080) + Frontend (:5173)
#   ./scripts/run-local.sh --with-desktop  # Also launches installed talentmatch-desktop QML app
#   ./scripts/run-local.sh --backend-only  # DB + Backend (:8080) only
#
# Optional env overrides (or put them in untracked .env.local):
#   DB_URL, DB_USER, DB_PASSWORD
#   OPENAI_API_KEY / KILO_API_KEY
#   OPENAI_BASE_URL (default: https://ai-gateway.kilo.ai/api)
#   OPENAI_COMPLETIONS_PATH (default: /v1/chat/completions)
#   OPENAI_CHAT_MODEL (auto-read from Kilo config or fallback)
#   OPENAI_EMBEDDING_MODEL (default: text-embedding-3-small)
#   EMBEDDING_DIMENSIONS (default: 1536)

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="${ROOT_DIR}/logs"
mkdir -p "${LOG_DIR}"

WITH_DESKTOP=false
BACKEND_ONLY=false
for arg in "$@"; do
  case "${arg}" in
    --with-desktop) WITH_DESKTOP=true ;;
    --backend-only) BACKEND_ONLY=true ;;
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

# Resolve Kilo Gateway API key & default model dynamically (never printed!)
load_kilo_config() {
  python3 - <<'PY'
import json, pathlib

home = pathlib.Path.home()
token = ""
model = ""

# 1. Try Kilo CLI auth.json
auth_path = home / ".local/share/kilo/auth.json"
if auth_path.exists():
    try:
        data = json.loads(auth_path.read_text(errors="replace"))
        kilo = data.get("kilo") or {}
        token = kilo.get("access") or ""
    except Exception:
        pass

# 2. Fallback to Kilo Code VS Code extension secrets.json
secrets_path = home / ".kilocode/secrets.json"
if secrets_path.exists():
    try:
        data = json.loads(secrets_path.read_text(errors="replace"))
        ext = data.get("kilo code.kilo-code") if isinstance(data.get("kilo code.kilo-code"), dict) else {}
        if not token:
            token = ext.get("kilocodeToken") or data.get("kilo code.kilo-code.kilocodeToken") or ""
        raw_cfg = ext.get("roo_cline_config_api_config") or data.get("kilo code.kilo-code.roo_cline_config_api_config")
        if raw_cfg:
            cfg = json.loads(raw_cfg) if isinstance(raw_cfg, str) else raw_cfg
            active = cfg.get("currentApiConfigName", "default")
            model = ((cfg.get("apiConfigs") or {}).get(active) or {}).get("kilocodeModel") or ""
    except Exception:
        pass

print(f"{token}\t{model}")
PY
}

if [[ -z "${OPENAI_API_KEY:-}" ]]; then
  if [[ -n "${KILO_API_KEY:-}" ]]; then
    export OPENAI_API_KEY="${KILO_API_KEY}"
    echo "[ai] Using API key from KILO_API_KEY env var."
  elif command -v python3 >/dev/null 2>&1; then
    IFS=$'\t' read -r KILO_TOKEN KILO_MODEL < <(load_kilo_config) || true
    if [[ -n "${KILO_TOKEN:-}" ]]; then
      export OPENAI_API_KEY="${KILO_TOKEN}"
      export OPENAI_BASE_URL="${OPENAI_BASE_URL:-https://ai-gateway.kilo.ai/api}"
      export OPENAI_COMPLETIONS_PATH="${OPENAI_COMPLETIONS_PATH:-/v1/chat/completions}"
      export OPENAI_EMBEDDINGS_PATH="${OPENAI_EMBEDDINGS_PATH:-/v1/embeddings}"
      if [[ -z "${OPENAI_CHAT_MODEL:-}" && -n "${KILO_MODEL:-}" ]]; then
        export OPENAI_CHAT_MODEL="${KILO_MODEL}"
      fi
      unset KILO_TOKEN
      echo "[ai] Loaded Kilo Gateway token from local config (redacted). Base URL: ${OPENAI_BASE_URL}, Chat Model: ${OPENAI_CHAT_MODEL:-gpt-4o-mini}"
    fi
  fi
fi

if [[ -z "${OPENAI_API_KEY:-}" ]]; then
  echo "[ai] WARNING: No OPENAI_API_KEY / Kilo Gateway token found. Backend AI calls may fail." >&2
else
  export OPENAI_BASE_URL="${OPENAI_BASE_URL:-https://api.openai.com}"
fi

# Database connection defaults
export DB_URL="${DB_URL:-jdbc:postgresql://localhost:5432/resume_matcher}"
export DB_USER="${DB_USER:-postgres}"

port_open() {
  local host="$1" port="$2"
  (exec 3<>"/dev/tcp/${host}/${port}") >/dev/null 2>&1
}

# 1. Start PostgreSQL + pgvector if nothing is listening on :5432
if port_open 127.0.0.1 5432; then
  echo "[db] PostgreSQL already listening on 127.0.0.1:5432."
else
  echo "[db] Starting PostgreSQL + pgvector via docker compose..."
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

# Prompt interactively if DB_PASSWORD is unset (never stored or echoed)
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

# 2. Start Spring Boot backend (:8080)
echo "[backend] Starting Spring Boot on http://localhost:8080 (logs: logs/backend.log)..."
(cd "${ROOT_DIR}" && ./mvnw spring-boot:run -B) >"${LOG_DIR}/backend.log" 2>&1 &
BACKEND_PID=$!
PIDS+=("${BACKEND_PID}")

echo "[backend] Waiting for port 8080..."
for i in $(seq 1 60); do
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

# 3. Start React frontend (:5173) unless --backend-only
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

# 4. Optionally launch installed Qt 6 / QML desktop client
if [[ "${WITH_DESKTOP}" == true ]]; then
  if command -v talentmatch-desktop >/dev/null 2>&1; then
    echo "[desktop] Launching talentmatch-desktop..."
    talentmatch-desktop >"${LOG_DIR}/desktop.log" 2>&1 &
    PIDS+=("$!")
  else
    echo "[desktop] WARNING: talentmatch-desktop not found on PATH." >&2
  fi
fi

echo
echo "=== TalentMatch AI running locally ==="
echo "  Backend API : http://localhost:8080"
if [[ "${BACKEND_ONLY}" == false ]]; then
  echo "  Web UI      : http://localhost:5173"
fi
echo "  Logs        : ${LOG_DIR}/"
echo "  Press Ctrl+C to stop all services."
echo

wait
