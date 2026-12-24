import type {
  CandidateSummary,
  ChatTurnResponse,
  EventType,
  ExecutionTrace,
  IngestionReport,
  MatchReport,
} from '../types/api'

const extractErrorMessage = async (res: Response): Promise<string> => {
  const raw = await res.text().catch(() => '')
  try {
    const parsed = JSON.parse(raw) as { detail?: string; message?: string; title?: string }
    if (parsed.detail) return `HTTP ${res.status}: ${parsed.detail}`
    if (parsed.message) return `HTTP ${res.status}: ${parsed.message}`
    if (parsed.title) return `HTTP ${res.status}: ${parsed.title}`
  } catch {
    // non-JSON response body
  }
  return `HTTP ${res.status}${raw ? `: ${raw.slice(0, 240)}` : ''}`
}

export const startScreeningSession = async (
  jdText: string,
): Promise<{ data: ChatTurnResponse; live: boolean }> => {
  const res = await fetch('/api/sessions', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ jdText }),
  })
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res))
  }
  const data = (await res.json()) as ChatTurnResponse
  return { data, live: true }
}

export const sendSessionMessage = async (
  sessionId: string,
  message: string,
  _currentReport: MatchReport,
  _liveBackend: boolean,
): Promise<ChatTurnResponse> => {
  const res = await fetch(`/api/sessions/${encodeURIComponent(sessionId)}/message`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ message, candidateIds: [] }),
  })
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res))
  }
  return (await res.json()) as ChatTurnResponse
}

export const fetchSessionTraces = async (
  sessionId: string,
  eventType?: EventType,
): Promise<{ traces: ExecutionTrace[]; live: boolean }> => {
  const qs = eventType ? `?eventType=${encodeURIComponent(eventType)}` : ''
  const res = await fetch(`/api/sessions/${encodeURIComponent(sessionId)}/trace${qs}`)
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res))
  }
  const traces = (await res.json()) as ExecutionTrace[]
  return { traces, live: true }
}

export const fetchResumes = async (): Promise<{ resumes: CandidateSummary[]; live: boolean }> => {
  const res = await fetch('/api/resumes')
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res))
  }
  const resumes = (await res.json()) as CandidateSummary[]
  return { resumes, live: true }
}

export const uploadResumeFilesApi = async (
  files: File[],
): Promise<{ report: IngestionReport; added: CandidateSummary[]; live: boolean }> => {
  const formData = new FormData()
  files.forEach((file) => formData.append('files', file))
  const res = await fetch('/api/resumes/upload', {
    method: 'POST',
    body: formData,
  })
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res))
  }
  const report = (await res.json()) as IngestionReport
  const refreshed = await fetchResumes()
  return { report, added: refreshed.resumes, live: true }
}

export const submitTextResumeApi = async (
  name: string,
  content: string,
): Promise<{ report: IngestionReport; added: CandidateSummary[]; live: boolean }> => {
  const res = await fetch('/api/resumes/text', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name, content }),
  })
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res))
  }
  const report = (await res.json()) as IngestionReport
  const refreshed = await fetchResumes()
  return { report, added: refreshed.resumes, live: true }
}
