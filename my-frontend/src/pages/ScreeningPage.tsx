import { Link } from '@tanstack/react-router'
import { ArrowDownRight, ArrowUpRight, FilePlus2, Send, Sparkles } from 'lucide-react'
import { useState, type FormEvent, type KeyboardEvent } from 'react'
import Badge from '../components/Badge'
import { useSession } from '../context/SessionContext'
import { INITIAL_JD } from '../data/demoData'

const QUICK_PROMPTS = [
  'Compare top 3 side by side',
  'Why did John rank higher than Jane?',
  'Actually, also require AWS as must-have',
  'Generate interview questions for borderline candidate',
]

const ScreeningPage = () => {
  const { report, previousSnapshot, messages, busy, statusMessage, runNewJd, sendMessage } =
    useSession()
  const [jdInput, setJdInput] = useState(INITIAL_JD)
  const [chatInput, setChatInput] = useState('')
  const [jdError, setJdError] = useState('')

  const hireCount = report.evaluations.filter((e) => e.recommendation === 'HIRE').length
  const borderlineCount = report.evaluations.filter((e) => e.recommendation === 'BORDERLINE').length
  const noHireCount = report.evaluations.filter((e) => e.recommendation === 'NO_HIRE').length

  const handleJdSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (jdInput.trim().length < 20) {
      setJdError('Enter at least 20 characters including role title, skills, and experience.')
      return
    }
    setJdError('')
    await runNewJd(jdInput.trim())
  }

  const handleChatSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (!chatInput.trim() || busy) return
    const text = chatInput.trim()
    setChatInput('')
    await sendMessage(text)
  }

  const handleChatKeyDown = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Enter' && !e.nativeEvent.isComposing && !e.shiftKey) {
      e.preventDefault()
      if (chatInput.trim() && !busy) {
        const text = chatInput.trim()
        setChatInput('')
        void sendMessage(text)
      }
    }
  }

  const getRankDelta = (candidateId: string, currentRank: number) => {
    if (!previousSnapshot) return null
    const prev = previousSnapshot.orderedCandidates.find((rc) => rc.candidateId === candidateId)
    if (!prev) return null
    return prev.rank - currentRank
  }

  return (
    <>
      <section className="page-header">
        <div>
          <h1>Candidate Screening Workspace</h1>
          <p className="page-subtitle">
            3-round LangGraph4j pipeline: Lucene BM25 + pgvector RRF retrieval → grounded rubric
            evaluation → deterministic HIRE / BORDERLINE / NO_HIRE decisions.
          </p>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', flexWrap: 'wrap' }}>
          <Link to="/resumes" className="btn-secondary" style={{ textDecoration: 'none' }}>
            <FilePlus2 size={15} aria-hidden="true" />
            <span>Add Resumes</span>
          </Link>
          <div role="status" aria-live="polite" className="mode-pill">
            {statusMessage}
          </div>
        </div>
      </section>

      <section className="kpi-grid" aria-label="Screening Funnel Metrics">
        <div className="card">
          <div className="kpi-label">Round 1 Corpus</div>
          <div className="kpi-value">{report.totalScreened}</div>
          <div className="kpi-meta">Indexed resumes (BM25 + pgvector)</div>
        </div>
        <div className="card">
          <div className="kpi-label">Shortlisted</div>
          <div className="kpi-value">{report.evaluations.length}</div>
          <div className="kpi-meta">Grounded deep evaluations</div>
        </div>
        <div className="card">
          <div className="kpi-label">Hire Ready</div>
          <div className="kpi-value">{hireCount}</div>
          <div className="kpi-meta">Score &ge; 0.78 &amp; must-have &ge; 80%</div>
        </div>
        <div className="card">
          <div className="kpi-label">Borderline / No Hire</div>
          <div className="kpi-value">
            {borderlineCount} / {noHireCount}
          </div>
          <div className="kpi-meta">Borderline coaching auto-attached</div>
        </div>
      </section>

      <div className="workspace-grid">
        <section className="card" aria-labelledby="jd-chat-heading">
          <h2 id="jd-chat-heading" className="section-title">
            Job Description &amp; Iterative Refinement
          </h2>

          <form onSubmit={handleJdSubmit} noValidate>
            <div className="field">
              <label htmlFor="jd-textarea">Job Description</label>
              <textarea
                id="jd-textarea"
                name="jdText"
                rows={3}
                value={jdInput}
                onChange={(e) => {
                  setJdInput(e.target.value)
                  if (jdError) setJdError('')
                }}
                aria-invalid={Boolean(jdError)}
                aria-describedby="jd-help"
                required
              />
              <span id="jd-help" className="hint">
                {jdError || 'Include role title, must-have skills, nice-to-haves, and min years.'}
              </span>
            </div>
            <button type="submit" className="btn-primary" disabled={busy}>
              <Sparkles size={16} aria-hidden="true" />
              <span>Run 3-Round Screening</span>
            </button>
          </form>

          <hr style={{ border: 0, borderTop: '1px solid var(--border)', margin: '1.25rem 0' }} />

          <h3 className="section-title" style={{ fontSize: '0.96rem' }}>
            Conversational Follow-Ups
          </h3>
          <div className="chip-row">
            {QUICK_PROMPTS.map((prompt) => (
              <button
                key={prompt}
                type="button"
                className="btn-secondary"
                onClick={() => void sendMessage(prompt)}
                disabled={busy}
              >
                {prompt}
              </button>
            ))}
          </div>

          <div className="chat-log" role="log" aria-label="Conversation history">
            {messages.map((m) => (
              <div key={m.id} className={`chat-bubble ${m.role}`}>
                <div className="bubble-meta">
                  {m.role === 'user' ? 'Recruiter' : 'Matching Agent'}
                  {m.intent ? ` · ${m.intent}` : ''} · {m.timestamp}
                </div>
                {m.text}
              </div>
            ))}
          </div>

          <form onSubmit={handleChatSubmit}>
            <div className="field" style={{ marginBlockEnd: '0.6rem' }}>
              <label htmlFor="chat-input">Ask or refine requirements</label>
              <input
                id="chat-input"
                type="text"
                name="message"
                placeholder='e.g. "Actually, also require AWS as must-have"'
                value={chatInput}
                onChange={(e) => setChatInput(e.target.value)}
                onKeyDown={handleChatKeyDown}
                enterKeyHint="send"
              />
            </div>
            <button type="submit" className="btn-primary" disabled={busy || !chatInput.trim()}>
              <Send size={16} aria-hidden="true" />
              <span>Send Message</span>
            </button>
          </form>
        </section>

        <section className="card" aria-labelledby="shortlist-heading">
          <h2 id="shortlist-heading" className="section-title">
            Ranked Shortlist ({report.jdSummary})
          </h2>

          {previousSnapshot && (
            <div className="delta-banner" role="status">
              <strong>Rank Delta Explanation</strong>
              {'\n'}
              {report.rankDeltaExplanation}
            </div>
          )}

          <div className="candidate-list">
            {report.evaluations.map((c, idx) => {
              const rank = idx + 1
              const delta = getRankDelta(c.candidateId, rank)
              const verifiedCount = c.citations.filter((cit) => cit.verified).length

              return (
                <article key={c.candidateId} className="candidate-card">
                  <div className="candidate-top">
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
                      <span className="badge badge-neutral">#{rank}</span>
                      <Link
                        to="/candidates/$candidateId"
                        params={{ candidateId: c.candidateId }}
                        className="candidate-name"
                      >
                        {c.candidateName}
                      </Link>
                      {delta !== null && delta !== 0 && (
                        <span className={`badge ${delta > 0 ? 'badge-hire' : 'badge-nohire'}`}>
                          {delta > 0 ? (
                            <ArrowUpRight size={13} aria-hidden="true" />
                          ) : (
                            <ArrowDownRight size={13} aria-hidden="true" />
                          )}
                          {delta > 0 ? `UP +${delta}` : `DOWN ${delta}`}
                        </span>
                      )}
                    </div>
                    <Badge variant={c.recommendation} />
                  </div>

                  <div className="score-bar-track" aria-label={`Weighted score ${(c.weightedScore * 100).toFixed(0)}%`}>
                    <div
                      className="score-bar-fill"
                      style={{ inlineSize: `${Math.round(c.weightedScore * 100)}%` }}
                    />
                  </div>

                  <div className="meta-row">
                    <span>
                      Score: <strong>{c.weightedScore.toFixed(3)}</strong>
                    </span>
                    <span>Must-Have: {Math.round(c.mustHaveMatchRatio * 100)}%</span>
                    <span>Nice-to-Have: {Math.round(c.niceToHaveMatchRatio * 100)}%</span>
                    <span>{c.yearsOfExperience.toFixed(1)} yrs</span>
                    <span>
                      Verified quotes: {verifiedCount}/{c.citations.length}
                    </span>
                  </div>

                  <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
                    <Link
                      to="/candidates/$candidateId"
                      params={{ candidateId: c.candidateId }}
                      className="btn-secondary"
                      style={{ textDecoration: 'none' }}
                    >
                      Inspect Evidence &amp; Questions
                    </Link>
                  </div>
                </article>
              )
            })}
          </div>
        </section>
      </div>
    </>
  )
}

export default ScreeningPage
