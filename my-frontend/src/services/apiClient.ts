import {
  DEMO_INTERVIEW_QUESTIONS,
  DEMO_TRACES,
  INITIAL_REPORT,
  REFINED_EVALUATIONS,
  buildDemoComparison,
  explainPairwiseLocal,
} from '../data/demoData'
import type { ChatTurnResponse, EventType, ExecutionTrace, MatchReport, UserIntent } from '../types/api'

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
