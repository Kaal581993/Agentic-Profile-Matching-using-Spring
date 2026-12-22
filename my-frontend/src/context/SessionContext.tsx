import { createContext, useContext, useState, type ReactNode } from 'react'
import {
  DEMO_TRACES,
  INITIAL_MESSAGES,
  INITIAL_REPORT,
  INITIAL_SNAPSHOT,
} from '../data/demoData'
import { sendSessionMessage, startScreeningSession } from '../services/apiClient'
import type { ChatMessageEntry, ExecutionTrace, MatchReport, RankSnapshot } from '../types/api'

interface SessionContextValue {
  report: MatchReport
  previousSnapshot: RankSnapshot | null
  messages: ChatMessageEntry[]
  traces: ExecutionTrace[]
  liveBackend: boolean
  busy: boolean
  statusMessage: string
  runNewJd: (jdText: string) => Promise<void>
  sendMessage: (message: string) => Promise<void>
}

const SessionContext = createContext<SessionContextValue | null>(null)

const nowTime = () => new Date().toTimeString().slice(0, 8)

export const SessionProvider = ({ children }: { children: ReactNode }) => {
  const [report, setReport] = useState<MatchReport>(INITIAL_REPORT)
  const [previousSnapshot, setPreviousSnapshot] = useState<RankSnapshot | null>(null)
  const [messages, setMessages] = useState<ChatMessageEntry[]>(INITIAL_MESSAGES)
  const [traces, setTraces] = useState<ExecutionTrace[]>(DEMO_TRACES)
  const [liveBackend, setLiveBackend] = useState<boolean>(false)
  const [busy, setBusy] = useState<boolean>(false)
  const [statusMessage, setStatusMessage] = useState<string>('Ready — Demo dataset loaded (120 resumes indexed).')

  const runNewJd = async (jdText: string) => {
    setBusy(true)
    setStatusMessage('Running 3-round screening funnel...')
    try {
      const { data, live } = await startScreeningSession(jdText)
      setLiveBackend(live)
      setPreviousSnapshot(null)
      if (data.report) setReport(data.report)
      setMessages([
        { id: `u-${Date.now()}`, role: 'user', intent: 'NEW_JD_SEARCH', text: jdText, timestamp: nowTime() },
        { id: `a-${Date.now() + 1}`, role: 'assistant', intent: data.intent, text: data.reply, timestamp: nowTime() },
      ])
      setStatusMessage(live ? 'Live backend screening complete.' : 'Screening complete (Demo Mode — backend offline).')
    } finally {
      setBusy(false)
    }
  }

  const sendMessage = async (message: string) => {
    setBusy(true)
    setStatusMessage('Processing recruiter turn...')
    const userMsg: ChatMessageEntry = {
      id: `u-${Date.now()}`,
      role: 'user',
      text: message,
      timestamp: nowTime(),
    }
    setMessages((prev) => [...prev, userMsg])
    try {
      const turn = await sendSessionMessage(report.sessionId, message, report, liveBackend)
      if (turn.intent === 'REFINE_REQUIREMENTS') {
        setPreviousSnapshot(INITIAL_SNAPSHOT)
        setTraces((prev) => [
          ...prev,
          {
            traceId: `tr-ref-${Date.now()}`,
            sessionId: report.sessionId,
            nodeName: 'rank_candidates',
            eventType: 'NODE_END',
            inputSummary: `iteration=${turn.iterationCount}, refinement=true`,
            outputSummary: turn.reply,
            errorMessage: null,
            durationMs: 142,
            promptTokens: 640,
            completionTokens: 210,
            createdAt: new Date().toISOString(),
          },
        ])
      }
      if (turn.report) setReport(turn.report)
      const assistantText =
        turn.interviewQuestions.length > 0
          ? `${turn.reply}\n${turn.interviewQuestions.map((q, i) => `${i + 1}. ${q}`).join('\n')}`
          : turn.reply
      setMessages((prev) => [
        ...prev,
        {
          id: `a-${Date.now() + 1}`,
          role: 'assistant',
          intent: turn.intent,
          text: assistantText,
          timestamp: nowTime(),
        },
      ])
      setStatusMessage(`Turn complete (${turn.intent}).`)
    } finally {
      setBusy(false)
    }
  }

  return (
    <SessionContext.Provider
      value={{
        report,
        previousSnapshot,
        messages,
        traces,
        liveBackend,
        busy,
        statusMessage,
        runNewJd,
        sendMessage,
      }}
    >
      {children}
    </SessionContext.Provider>
  )
}

export const useSession = (): SessionContextValue => {
  const ctx = useContext(SessionContext)
  if (!ctx) throw new Error('useSession must be used inside SessionProvider')
  return ctx
}
