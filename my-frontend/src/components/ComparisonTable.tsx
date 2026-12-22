import { Link } from '@tanstack/react-router'
import type { CandidateEvaluation } from '../types/api'
import Badge from './Badge'

interface ComparisonTableProps {
  evaluations: CandidateEvaluation[]
}

const ComparisonTable = ({ evaluations }: ComparisonTableProps) => {
  return (
    <div
      tabIndex={0}
      role="region"
      aria-labelledby="compare-table-caption"
      className="table-wrapper"
    >
      <table className="data-table">
        <caption id="compare-table-caption">
          Side-by-side verified candidate comparison matrix
        </caption>
        <thead>
          <tr>
            <th scope="col">Candidate</th>
            <th scope="col">Decision</th>
            <th scope="col">Weighted Score</th>
            <th scope="col">Must-Have Match</th>
            <th scope="col">Nice-to-Have Match</th>
            <th scope="col">Experience</th>
            <th scope="col">Verified Quotes</th>
          </tr>
        </thead>
        <tbody>
          {evaluations.map((c) => {
            const verifiedCount = c.citations.filter((cit) => cit.verified).length
            return (
              <tr key={c.candidateId}>
                <th scope="row">
                  <Link to="/candidates/$candidateId" params={{ candidateId: c.candidateId }}>
                    {c.candidateName}
                  </Link>
                </th>
                <td data-label="Decision">
                  <Badge variant={c.recommendation} />
                </td>
                <td data-label="Weighted Score">
                  <strong>{c.weightedScore.toFixed(3)}</strong>
                </td>
                <td data-label="Must-Have Match">
                  {Math.round(c.mustHaveMatchRatio * 100)}%
                </td>
                <td data-label="Nice-to-Have Match">
                  {Math.round(c.niceToHaveMatchRatio * 100)}%
                </td>
                <td data-label="Experience">{c.yearsOfExperience.toFixed(1)} yrs</td>
                <td data-label="Verified Quotes">
                  {verifiedCount}/{c.citations.length}
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}

export default ComparisonTable
