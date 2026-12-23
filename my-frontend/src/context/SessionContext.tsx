import { createContext, useContext, useState, type ReactNode } from 'react'
import {
  DEMO_TRACES,
  INITIAL_EVALUATIONS,
  INITIAL_MESSAGES,
  INITIAL_REPORT,
  INITIAL_SNAPSHOT,
} from '../data/demoData'
import {
  fetchResumes,
  sendSessionMessage,
  startScreeningSession,
  submitTextResumeApi,
  uploadResumeFilesApi,
} from '../services/apiClient'
import type {
  CandidateSummary,
  ChatMessageEntry,
  ExecutionTrace,
  IngestionReport,
  MatchReport,
  RankSnapshot,
} from '../types/api'

const INITIAL_DEMO_RESUMES: CandidateSummary[] = INITIAL_EVALUATIONS.map((c, idx) => ({
  id: c.candidateId,
  name: c.candidateName,
  totalExperience: c.yearsOfExperience,
  skills:
    idx === 0
      ? ['react', 'typescript', 'graphql', 'docker']
      : idx === 1
        ? ['next.js', 'graphql', 'aws', 'typescript']
        : idx === 2
          ? ['react', 'css', 'accessibility']
          : ['react', 'html', 'css'],
  rawTextHash: `demo000${idx + 1}a9f`,
  createdAt: INITIAL_REPORT.generatedAt,
}))

interface SessionContextValue {
  report: MatchReport
  previousSnapshot: RankSnapshot | null
  messages: ChatMessageEntry[]
  traces: ExecutionTrace[]
  resumes: CandidateSummary[]
  lastIngestion: IngestionReport | null
  liveBackend: boolean
  busy: boolean
  statusMessage: string
  runNewJd: (jdText: string) => Promise<void>
  sendMessage: (message: string) => Promise<void>
  uploadResumeFiles: (files: File[]) => Promise<IngestionReport>
  addTextResume: (name: string, content: string) => Promise<IngestionReport>
  refreshResumes: () => Promise<void>
}

const SessionContext = createContext<SessionContextValue | null>(null)

const nowTime = () => new Date().toTimeString().slice(0, 8)

export const SessionProvider = ({ children }: { children: ReactNode }) => {
  const [report, setReport] = useState<MatchReport>(INITIAL_REPORT)
  const [previousSnapshot, setPreviousSnapshot] = useState<RankSnapshot | null>(null)
  const [messages, setMessages] = useState<ChatMessageEntry[]>(INITIAL_MESSAGES)
  const [traces, setTraces] = useState<ExecutionTrace[]>(DEMO_TRACES)
  const [resumes, setResumes] = useState<CandidateSummary[]>(INITIAL_DEMO_RESUMES)
  const [lastIngestion, setLastIngestion] = useState<IngestionReport | null>(null)
  const [liveBackend, setLiveBackend] = useState<boolean>(false)
  const [busy, setBusy] = useState<boolean>(false)
  const [statusMessage, setStatusMessage] = useState<string>('Ready — Demo dataset loaded (120 resumes indexed).')

  const refreshResumes = async () => {
    const result = await fetchResumes()
    if (result.live) {
      setLiveBackend(true)
      setResumes(result.resumes)
      setReport((prev) => ({ ...prev, totalScreened: result.resumes.length }))
    }
  }

  const recordIngestionTrace = (summary: string, ingestedCount: number) => {
    setTraces((prev) => [
      ...prev,
      {
        traceId: `tr-ing-${Date.now()}`,
        sessionId: report.sessionId,
        nodeName: 'resume_ingestion',
        eventType: 'TOOL_CALL',
        inputSummary: `uploaded=${ingestedCount}`,
        outputSummary: summary,
        errorMessage: null,
        durationMs: 86,
        promptTokens: 0,
        completionTokens: 0,
        createdAt: new Date().toISOString(),
      },
    ])
  }

  const uploadResumeFiles = async (files: File[]): Promise<IngestionReport> => {
    setBusy(true)
    setStatusMessage(`Ingesting ${files.length} resume file(s)...`)
    try {
      const result = await uploadResumeFilesApi(files)
      setLiveBackend(result.live)
      let finalReport = result.report

      if (result.live) {
        setResumes(result.added)
        setReport((prev) => ({ ...prev, totalScreened: result.added.length }))
      } else if (result.added.length > 0) {
        const existingHashes = new Set(resumes.map((r) => r.rawTextHash))
        const uniqueNew = result.added.filter((r) => !existingHashes.has(r.rawTextHash))
        const skipped = result.added.length - uniqueNew.length
        if (skipped > 0) {
          finalReport = {
            ...result.report,
            ingestedCount: uniqueNew.length,
            skippedDuplicatesCount: result.report.skippedDuplicatesCount + skipped,
          }
        }
        if (uniqueNew.length > 0) {
          setResumes((prev) => [...uniqueNew, ...prev])
          setReport((curr) => ({ ...curr, totalScreened: curr.totalScreened + uniqueNew.length }))
        }
      }

      setLastIngestion(finalReport)
      const summary = `Ingested ${finalReport.ingestedCount}, skipped ${finalReport.skippedDuplicatesCount} duplicate(s), failed ${finalReport.failedCount}.`
      recordIngestionTrace(summary, finalReport.ingestedCount)
      setStatusMessage(result.live ? `Live API: ${summary}` : `Demo Mode: ${summary}`)
      return finalReport
    } finally {
      setBusy(false)
    }
  }

  const addTextResume = async (name: string, content: string): Promise<IngestionReport> => {
    setBusy(true)
    setStatusMessage(`Ingesting resume for ${name}...`)
    try {
      const result = await submitTextResumeApi(name, content)
      setLiveBackend(result.live)
      let finalReport = result.report

      if (result.live) {
        setResumes(result.added)
        setReport((prev) => ({ ...prev, totalScreened: result.added.length }))
      } else if (result.added.length > 0) {
        const candidate = result.added[0]
        const isDuplicate = resumes.some((r) => r.rawTextHash === candidate.rawTextHash)
        if (isDuplicate) {
          finalReport = {
            ingestedCount: 0,
            skippedDuplicatesCount: 1,
            failedCount: 0,
            failedFiles: [],
          }
        } else {
          setResumes((prev) => [candidate, ...prev])
          setReport((prev) => ({ ...prev, totalScreened: prev.totalScreened + 1 }))
        }
      }

      setLastIngestion(finalReport)
      const summary = `Text resume "${name}": ingested ${finalReport.ingestedCount}, skipped ${finalReport.skippedDuplicatesCount}, failed ${finalReport.failedCount}.`
      recordIngestionTrace(summary, finalReport.ingestedCount)
      setStatusMessage(result.live ? `Live API: ${summary}` : `Demo Mode: ${summary}`)
      return finalReport
    } finally {
      setBusy(false)
    }
  }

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
        resumes,
        lastIngestion,
        liveBackend,
        busy,
        statusMessage,
        runNewJd,
        sendMessage,
        uploadResumeFiles,
        addTextResume,
        refreshResumes,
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
