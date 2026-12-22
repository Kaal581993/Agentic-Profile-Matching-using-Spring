import { Link, useParams } from '@tanstack/react-router'
import { ArrowLeft, MessageSquareText } from 'lucide-react'
import Badge from '../components/Badge'
import { useSession } from '../context/SessionContext'
import { DEMO_INTERVIEW_QUESTIONS } from '../data/demoData'

const CandidateDetailPage = () => {
  const { candidateId } = useParams({ from: '/candidates/$candidateId' })
  const { report } = useSession()
  const candidate = report.evaluations.find((c) => c.candidateId === candidateId)

  if (!candidate) {
    return (
      <section className="card">
        <h1>Candidate not found</h1>
        <p className="page-subtitle">No evaluation exists for ID: {candidateId}</p>
        <Link to="/" className="btn-secondary" style={{ textDecoration: 'none', marginBlockStart: '1rem' }}>
          <ArrowLeft size={16} aria-hidden="true" />
          <span>Back to Screening</span>
        </Link>
      </section>
    )
  }

  const questions = DEMO_INTERVIEW_QUESTIONS[candidate.candidateId] ?? []

  return (
    <>
      <section className="page-header">
        <div>
          <Link to="/" className="btn-secondary" style={{ textDecoration: 'none', marginBlockEnd: '0.75rem' }}>
            <ArrowLeft size={15} aria-hidden="true" />
            <span>Back to Screening</span>
          </Link>
          <h1>{candidate.candidateName}</h1>
          <p className="page-subtitle">
            {candidate.yearsOfExperience.toFixed(1)} years experience &middot; Weighted Score{' '}
            <strong>{candidate.weightedScore.toFixed(3)}</strong> &middot; {candidate.roundReached}
          </p>
        </div>
        <Badge variant={candidate.recommendation} />
      </section>

      <div className="workspace-grid">
        <section className="card" aria-labelledby="strengths-heading">
          <h2 id="strengths-heading" className="section-title">
            Strengths &amp; Gaps
          </h2>
          <h3 style={{ fontSize: '0.92rem', margin: '0.5rem 0' }}>Verified Strengths</h3>
          <ul className="list-clean">
            {candidate.strengths.map((s) => (
              <li key={s}>{s}</li>
            ))}
          </ul>

          <h3 style={{ fontSize: '0.92rem', margin: '1rem 0 0.5rem' }}>Identified Gaps</h3>
          <ul className="list-clean">
            {candidate.gaps.length > 0 ? (
              candidate.gaps.map((g) => <li key={g}>{g}</li>)
            ) : (
              <li>No major gaps identified.</li>
            )}
          </ul>

          {candidate.improvementSuggestions.length > 0 && (
            <>
              <h3 style={{ fontSize: '0.92rem', margin: '1rem 0 0.5rem' }}>
                Borderline Coaching &amp; Improvement Suggestions
              </h3>
              <ul className="list-clean">
                {candidate.improvementSuggestions.map((tip) => (
                  <li key={tip}>{tip}</li>
                ))}
              </ul>
            </>
          )}
        </section>

        <section className="card" aria-labelledby="citations-heading">
          <h2 id="citations-heading" className="section-title">
            Evidence Citations (Grounding Verifier)
          </h2>
          <div className="candidate-list">
            {candidate.citations.map((cit) => (
              <blockquote
                key={`${cit.chunkId}-${cit.exactQuote}`}
                className={`quote-box ${cit.verified ? '' : 'unverified'}`}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: '0.5rem', marginBlockEnd: '0.35rem', flexWrap: 'wrap' }}>
                  <strong>
                    {cit.sectionName} &middot; <code>{cit.chunkId}</code>
                  </strong>
                  <Badge variant={cit.verified ? 'VERIFIED' : 'UNVERIFIED'} />
                </div>
                &ldquo;{cit.exactQuote}&rdquo;
              </blockquote>
            ))}
          </div>
        </section>
      </div>

      <section className="card" aria-labelledby="questions-heading">
        <h2 id="questions-heading" className="section-title" style={{ display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
          <MessageSquareText size={18} aria-hidden="true" />
          <span>Tailored Screening Interview Questions</span>
        </h2>
        <ol className="list-clean">
          {questions.map((q) => (
            <li key={q}>{q}</li>
          ))}
        </ol>
      </section>
    </>
  )
}

export default CandidateDetailPage
