import {
  DEMO_INTERVIEW_QUESTIONS,
  DEMO_TRACES,
  INITIAL_REPORT,
  REFINED_EVALUATIONS,
  buildDemoComparison,
  explainPairwiseLocal,
} from '../data/demoData'
import type {
  CandidateSummary,
  ChatTurnResponse,
  EventType,
  ExecutionTrace,
  IngestionReport,
  MatchReport,
  UserIntent,
} from '../types/api'

const classifyLocalIntent = (message: string): UserIntent => {
  const lower = message.toLowerCase()
  if (/^(exit|quit|bye|done|stop|end session)\b/.test(lower)) return 'END_SESSION'
  if (lower.includes('question')) return 'GENERATE_QUESTIONS'
  if (lower.includes('compare') || lower.includes('side by side')) return 'COMPARE_CANDIDATES'
  if (lower.includes('why did') || lower.includes('rank higher') || lower.includes('explain ranking')) {
    return 'EXPLAIN_RANKING'
  }
  if (
    lower.includes('actually') ||
    lower.includes('also require') ||
    lower.includes('must-have') ||
    lower.includes('must have') ||
    lower.includes('bump')
  ) {
    return 'REFINE_REQUIREMENTS'
  }
  return 'NEW_JD_SEARCH'
}

export const startScreeningSession = async (
  jdText: string,
): Promise<{ data: ChatTurnResponse; live: boolean }> => {
  try {
    const res = await fetch('/api/sessions', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ jdText }),
    })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const data = (await res.json()) as ChatTurnResponse
    return { data, live: true }
  } catch {
    return {
      live: false,
      data: {
        sessionId: INITIAL_REPORT.sessionId,
        intent: 'NEW_JD_SEARCH',
        reply: `Screening complete in Demo Mode: evaluated ${INITIAL_REPORT.evaluations.length} candidates out of ${INITIAL_REPORT.totalScreened} indexed resumes.`,
        report: { ...INITIAL_REPORT, jdSummary: jdText.slice(0, 72) },
        comparison: null,
        interviewQuestions: [],
        iterationCount: 1,
      },
    }
  }
}

export const sendSessionMessage = async (
  sessionId: string,
  message: string,
  currentReport: MatchReport,
  liveBackend: boolean,
): Promise<ChatTurnResponse> => {
  if (liveBackend) {
    const res = await fetch(`/api/sessions/${encodeURIComponent(sessionId)}/message`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message, candidateIds: [] }),
    })
    if (res.ok) {
      return (await res.json()) as ChatTurnResponse
    }
  }

  const intent = classifyLocalIntent(message)
  if (intent === 'REFINE_REQUIREMENTS') {
    const updatedReport: MatchReport = {
      ...currentReport,
      evaluations: REFINED_EVALUATIONS,
      rankDeltaExplanation:
        'Rank changes from iteration 1 to iteration 2 (AWS promoted to must-have):\n- jane-chen: #2 -> #1 (UP +1) | total +0.110 (mustHave +0.25)\n- john-patel: #1 -> #2 (DOWN -1) | total -0.095 (mustHave -0.20)\n- sarah-khan: #3 -> #3 (UNCHANGED)\n- marcus-lee: #4 -> #4 (UNCHANGED)',
      generatedAt: new Date().toISOString(),
    }
    return {
      sessionId,
      intent,
      reply: updatedReport.rankDeltaExplanation,
      report: updatedReport,
      comparison: null,
      interviewQuestions: [],
      iterationCount: 2,
    }
  }

  if (intent === 'COMPARE_CANDIDATES') {
    return {
      sessionId,
      intent,
      reply: 'Side-by-side comparison ready — open the Compare tab for the full verified matrix.',
      report: currentReport,
      comparison: buildDemoComparison(currentReport.evaluations),
      interviewQuestions: [],
      iterationCount: 1,
    }
  }

  if (intent === 'EXPLAIN_RANKING') {
    const [first, second] = currentReport.evaluations
    return {
      sessionId,
      intent,
      reply: first && second ? explainPairwiseLocal(first, second) : 'Need at least 2 candidates.',
      report: currentReport,
      comparison: null,
      interviewQuestions: [],
      iterationCount: 1,
    }
  }

  if (intent === 'GENERATE_QUESTIONS') {
    return {
      sessionId,
      intent,
      reply: 'Generated 5 tailored screening questions for borderline candidate Sarah Khan:',
      report: currentReport,
      comparison: null,
      interviewQuestions: DEMO_INTERVIEW_QUESTIONS['sarah-khan'] ?? [],
      iterationCount: 1,
    }
  }

  return {
    sessionId,
    intent,
    reply: `Processed "${message}" — all checkpoints and execution traces remain persisted for audit.`,
    report: currentReport,
    comparison: null,
    interviewQuestions: [],
    iterationCount: 1,
  }
}

export const fetchSessionTraces = async (
  sessionId: string,
  eventType?: EventType,
): Promise<{ traces: ExecutionTrace[]; live: boolean }> => {
  try {
    const qs = eventType ? `?eventType=${encodeURIComponent(eventType)}` : ''
    const res = await fetch(`/api/sessions/${encodeURIComponent(sessionId)}/trace${qs}`)
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const traces = (await res.json()) as ExecutionTrace[]
    return { traces, live: true }
  } catch {
    const filtered = eventType ? DEMO_TRACES.filter((t) => t.eventType === eventType) : DEMO_TRACES
    return { traces: filtered, live: false }
  }
}

const ALLOWED_RESUME_EXTENSIONS = ['.pdf', '.docx', '.txt', '.md']
const KNOWN_DEMO_SKILLS = [
  'react',
  'typescript',
  'javascript',
  'java',
  'spring boot',
  'python',
  'graphql',
  'next.js',
  'node.js',
  'aws',
  'docker',
  'kubernetes',
  'postgresql',
  'redis',
  'kafka',
]

const inferDemoSkills = (text: string): string[] => {
  const lower = text.toLowerCase()
  const matched = KNOWN_DEMO_SKILLS.filter((skill) => lower.includes(skill))
  return matched.length > 0 ? matched : ['pending-parse']
}

const inferDemoYears = (text: string): number => {
  const match = text.match(/(\d+(?:\.\d+)?)\s*\+?\s*(?:years?|yrs?)/i)
  return match ? Number(match[1]) : 0
}

const pseudoHash = (value: string): string => {
  let hash = 2166136261
  for (let i = 0; i < value.length; i += 1) {
    hash ^= value.charCodeAt(i)
    hash = Math.imul(hash, 16777619)
  }
  return Math.abs(hash).toString(16).padStart(8, '0')
}

export const fetchResumes = async (): Promise<{ resumes: CandidateSummary[]; live: boolean }> => {
  try {
    const res = await fetch('/api/resumes')
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const resumes = (await res.json()) as CandidateSummary[]
    return { resumes, live: true }
  } catch {
    return { resumes: [], live: false }
  }
}

export const uploadResumeFilesApi = async (
  files: File[],
): Promise<{ report: IngestionReport; added: CandidateSummary[]; live: boolean }> => {
  try {
    const formData = new FormData()
    files.forEach((file) => formData.append('files', file))
    const res = await fetch('/api/resumes/upload', {
      method: 'POST',
      body: formData,
    })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const report = (await res.json()) as IngestionReport
    const refreshed = await fetchResumes()
    return { report, added: refreshed.resumes, live: true }
  } catch {
    const added: CandidateSummary[] = []
    const failedFiles: string[] = []
    for (const file of files) {
      const lower = file.name.toLowerCase()
      const valid = ALLOWED_RESUME_EXTENSIONS.some((ext) => lower.endsWith(ext))
      if (!valid || file.size === 0) {
        failedFiles.push(file.name)
        continue
      }
      const isText = lower.endsWith('.txt') || lower.endsWith('.md')
      const text = isText ? await file.text() : ''
      const cleanName = file.name.replace(/\.[^.]+$/, '').replace(/[-_]+/g, ' ')
      added.push({
        id: `demo-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
        name: cleanName || file.name,
        totalExperience: isText ? inferDemoYears(text) : 0,
        skills: isText ? inferDemoSkills(text) : ['uploaded'],
        rawTextHash: pseudoHash(`${file.name}:${file.size}:${text}`),
        createdAt: new Date().toISOString(),
      })
    }
    return {
      live: false,
      added,
      report: {
        ingestedCount: added.length,
        skippedDuplicatesCount: 0,
        failedCount: failedFiles.length,
        failedFiles,
      },
    }
  }
}

export const submitTextResumeApi = async (
  name: string,
  content: string,
): Promise<{ report: IngestionReport; added: CandidateSummary[]; live: boolean }> => {
  try {
    const res = await fetch('/api/resumes/text', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name, content }),
    })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const report = (await res.json()) as IngestionReport
    const refreshed = await fetchResumes()
    return { report, added: refreshed.resumes, live: true }
  } catch {
    const item: CandidateSummary = {
      id: `demo-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      name: name.trim(),
      totalExperience: inferDemoYears(content),
      skills: inferDemoSkills(content),
      rawTextHash: pseudoHash(content.trim().toLowerCase()),
      createdAt: new Date().toISOString(),
    }
    return {
      live: false,
      added: [item],
      report: {
        ingestedCount: 1,
        skippedDuplicatesCount: 0,
        failedCount: 0,
        failedFiles: [],
      },
    }
  }
}
