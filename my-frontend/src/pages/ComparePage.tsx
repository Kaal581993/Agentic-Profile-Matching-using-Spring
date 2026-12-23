import ComparisonTable from '../components/ComparisonTable'
import Badge from '../components/Badge'
import { useSession } from '../context/SessionContext'
import { buildDemoComparison, explainPairwiseLocal } from '../data/demoData'

const ComparePage = () => {
  const { report } = useSession()
  const comparison = buildDemoComparison(report.evaluations)
  const [first, second] = report.evaluations

  return (
    <>
      <section className="page-header">
        <div>
          <h1>Side-by-Side Comparison &amp; Rank Math</h1>
          <p className="page-subtitle">
            Deterministic pairwise score breakdown computed in Java — zero LLM arithmetic guesswork.
          </p>
        </div>
      </section>

      <section className="card">
        <ComparisonTable evaluations={report.evaluations} />
      </section>

      {first && second && (
        <section className="card" aria-labelledby="pairwise-heading">
          <h2 id="pairwise-heading" className="section-title">
            Why did {first.candidateName} rank higher than {second.candidateName}?
          </h2>
          <div className="delta-banner">{explainPairwiseLocal(first, second)}</div>

          <div className="kpi-grid">
            {comparison.pairwiseDiffs.map((d) => (
              <div key={`${d.candidateA}-${d.candidateB}`} className="candidate-card">
                <div style={{ fontWeight: 700 }}>
                  {d.candidateA} vs {d.candidateB}
                </div>
                <div className="meta-row">
                  <span>Must-Have &Delta;: {d.mustHaveDiff >= 0 ? `+${d.mustHaveDiff}` : d.mustHaveDiff}</span>
                  <span>Nice-to-Have &Delta;: {d.niceToHaveDiff >= 0 ? `+${d.niceToHaveDiff}` : d.niceToHaveDiff}</span>
                  <span>Exp &Delta;: {d.experienceDiff >= 0 ? `+${d.experienceDiff}` : d.experienceDiff} yrs</span>
                </div>
                <div>
                  <Badge
                    variant="NEUTRAL"
                    label={`Weighted Δ ${d.weightedScoreDiff >= 0 ? '+' : ''}${d.weightedScoreDiff}`}
                  />
                </div>
              </div>
            ))}
          </div>
        </section>
      )}
    </>
  )
}

export default ComparePage
