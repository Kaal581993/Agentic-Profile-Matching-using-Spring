import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import {
  fetchResumes,
  fetchSessionTraces,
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

const EMPTY_REPORT: MatchReport = {
  sessionId: '',
  jdSummary: '',
  totalScreened: 0,
  top10Ids: [],
  evaluations: [],
  rankDeltaExplanation: '',
  generatedAt: new Date().toISOString(),
}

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
const formatError = (err: unknown): string => (err instanceof Error ? err.message : String(err))

export const SessionProvider = ({ children }: { children: ReactNode }) => {
  const [report, setReport] = useState<MatchReport>(EMPTY_REPORT)
  const [previousSnapshot, setPreviousSnapshot] = useState<RankSnapshot | null>(null)
  const [messages, setMessages] = useState<ChatMessageEntry[]>([])
  const [traces, setTraces] = useState<ExecutionTrace[]>([])
  const [resumes, setResumes] = useState<CandidateSummary[]>([])
  const [lastIngestion, setLastIngestion] = useState<IngestionReport | null>(null)
  const [liveBackend, setLiveBackend] = useState<boolean>(false)
  const [busy, setBusy] = useState<boolean>(false)
  const [statusMessage, setStatusMessage] = useState<string>('Connecting to Spring Boot API on :8080...')

  const refreshResumes = useCallback(async () => {
    try {
      const result = await fetchResumes()
      setLiveBackend(true)
      setResumes(result.resumes)
      setReport((prev) => ({ ...prev, totalScreened: result.resumes.length }))
      setStatusMessage(`Live API connected — ${result.resumes.length} resume(s) indexed.`)
    } catch (err) {
      setLiveBackend(false)
      setStatusMessage(`Backend error: ${formatError(err)}`)
    }
  }, [])

  useEffect(() => {
    let active = true
    fetchResumes()
      .then((result) => {
        if (!active) return
        setLiveBackend(true)
        setResumes(result.resumes)
        setReport((prev) => ({ ...prev, totalScreened: result.resumes.length }))
        setStatusMessage(`Live API connected — ${result.resumes.length} resume(s) indexed.`)
      })
      .catch((err) => {
        if (!active) return
        setLiveBackend(false)
        setStatusMessage(`Backend error: ${formatError(err)}`)
      })
    return () => {
      active = false
    }
  }, [])

  const uploadResumeFiles = async (files: File[]): Promise<IngestionReport> => {
    setBusy(true)
    setStatusMessage(`Ingesting ${files.length} resume file(s)...`)
    try {
      const result = await uploadResumeFilesApi(files)
      setLiveBackend(true)
      setResumes(result.added)
      setReport((prev) => ({ ...prev, totalScreened: result.added.length }))
      setLastIngestion(result.report)
      const summary = `Ingested ${result.report.ingestedCount}, skipped ${result.report.skippedDuplicatesCount} duplicate(s), failed ${result.report.failedCount}.`
      setStatusMessage(`Live API: ${summary}`)
      return result.report
    } catch (err) {
      const msg = formatError(err)
      setStatusMessage(`Upload failed: ${msg}`)
      const failed: IngestionReport = {
        ingestedCount: 0,
        skippedDuplicatesCount: 0,
        failedCount: files.length,
        failedFiles: files.map((f) => f.name),
      }
      setLastIngestion(failed)
      return failed
    } finally {
      setBusy(false)
    }
  }

  const addTextResume = async (name: string, content: string): Promise<IngestionReport> => {
    setBusy(true)
    setStatusMessage(`Ingesting resume for ${name}...`)
    try {
      const result = await submitTextResumeApi(name, content)
      setLiveBackend(true)
      setResumes(result.added)
      setReport((prev) => ({ ...prev, totalScreened: result.added.length }))
      setLastIngestion(result.report)
      const summary = `Text resume "${name}": ingested ${result.report.ingestedCount}, skipped ${result.report.skippedDuplicatesCount}, failed ${result.report.failedCount}.`
      setStatusMessage(`Live API: ${summary}`)
      return result.report
    } catch (err) {
      const msg = formatError(err)
      setStatusMessage(`Text resume upload failed: ${msg}`)
      const failed: IngestionReport = {
        ingestedCount: 0,
        skippedDuplicatesCount: 0,
        failedCount: 1,
        failedFiles: [name],
      }
      setLastIngestion(failed)
      return failed
    } finally {
      setBusy(false)
    }
  }

  const runNewJd = async (jdText: string) => {
    setBusy(true)
    setStatusMessage('Running 3-round screening funnel...')
    try {
      const { data } = await startScreeningSession(jdText)
      setLiveBackend(true)
      setPreviousSnapshot(null)
      if (data.report) setReport(data.report)
      setMessages([
        { id: `u-${Date.now()}`, role: 'user', intent: 'NEW_JD_SEARCH', text: jdText, timestamp: nowTime() },
        { id: `a-${Date.now() + 1}`, role: 'assistant', intent: data.intent, text: data.reply, timestamp: nowTime() },
      ])
      if (data.sessionId) {
        fetchSessionTraces(data.sessionId)
          .then((res) => setTraces(res.traces))
          .catch(() => setTraces([]))
      }
      setStatusMessage(`Live backend screening complete (${data.report?.evaluations.length ?? 0} shortlisted).`)
    } catch (err) {
      const msg = formatError(err)
      setReport((prev) => ({ ...EMPTY_REPORT, totalScreened: prev.totalScreened }))
      setPreviousSnapshot(null)
      setMessages([
        { id: `u-${Date.now()}`, role: 'user', intent: 'NEW_JD_SEARCH', text: jdText, timestamp: nowTime() },
        { id: `a-${Date.now() + 1}`, role: 'assistant', text: `Screening failed: ${msg}`, timestamp: nowTime() },
      ])
      setStatusMessage(`Screening failed: ${msg}`)
    } finally {
      setBusy(false)
    }
  }

  const sendMessage = async (message: string) => {
    if (!report.sessionId) {
      setStatusMessage('Start a live screening session first.')
      return
    }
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
      if (turn.sessionId) {
        fetchSessionTraces(turn.sessionId)
          .then((res) => setTraces(res.traces))
          .catch(() => {})
      }
      setStatusMessage(`Turn complete (${turn.intent}).`)
    } catch (err) {
      const msg = formatError(err)
      setMessages((prev) => [
        ...prev,
        { id: `a-${Date.now() + 1}`, role: 'assistant', text: `Request failed: ${msg}`, timestamp: nowTime() },
      ])
      setStatusMessage(`Request failed: ${msg}`)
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
