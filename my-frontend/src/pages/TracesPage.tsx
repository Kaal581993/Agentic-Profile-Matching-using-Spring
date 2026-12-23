import { useState } from 'react'
import Badge from '../components/Badge'
import { useSession } from '../context/SessionContext'
import { GOLDEN_EVAL_SCENARIOS } from '../data/demoData'
import type { EventType } from '../types/api'

const EVENT_FILTERS: Array<EventType | 'ALL'> = [
  'ALL',
  'NODE_START',
  'NODE_END',
  'SECURITY_BLOCK',
  'VERIFICATION',
  'ERROR',
]

const TracesPage = () => {
  const { traces } = useSession()
  const [filter, setFilter] = useState<EventType | 'ALL'>('ALL')

  const visibleTraces = filter === 'ALL' ? traces : traces.filter((t) => t.eventType === filter)
  const totalTokens = traces.reduce((acc, t) => acc + t.promptTokens + t.completionTokens, 0)

  return (
    <>
      <section className="page-header">
        <div>
          <h1>Persistent Execution Traces &amp; Golden Evals</h1>
          <p className="page-subtitle">
            Immutable PostgreSQL audit logs (<code>GET /api/sessions/&#123;id&#125;/trace</code>) +
            26-scenario CI eval gate results.
          </p>
        </div>
      </section>

      <section className="kpi-grid" aria-label="Evaluation Summary">
        <div className="card">
          <div className="kpi-label">Golden Evals</div>
          <div className="kpi-value">26 / 26</div>
          <div className="kpi-meta">100% pass rate in CI</div>
        </div>
        <div className="card">
          <div className="kpi-label">Avg Recall@10</div>
          <div className="kpi-value">1.00</div>
          <div className="kpi-meta">BM25 + pgvector RRF</div>
        </div>
        <div className="card">
          <div className="kpi-label">Grounding &amp; Security</div>
          <div className="kpi-value">100%</div>
          <div className="kpi-meta">All quotes &amp; injections checked</div>
        </div>
        <div className="card">
          <div className="kpi-label">Audit Tokens</div>
          <div className="kpi-value">{totalTokens.toLocaleString()}</div>
          <div className="kpi-meta">{traces.length} persisted trace rows</div>
        </div>
      </section>

      <section className="card" aria-labelledby="trace-heading">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap', marginBlockEnd: '0.75rem' }}>
          <h2 id="trace-heading" className="section-title" style={{ margin: 0 }}>
            Execution Trace Stream
          </h2>
          <div className="chip-row" style={{ margin: 0 }}>
            {EVENT_FILTERS.map((evt) => (
              <button
                key={evt}
                type="button"
                className="btn-secondary"
                aria-pressed={filter === evt}
                style={filter === evt ? { borderColor: 'var(--accent)', fontWeight: 700 } : undefined}
                onClick={() => setFilter(evt)}
              >
                {evt}
              </button>
            ))}
          </div>
        </div>

        <div tabIndex={0} role="region" aria-labelledby="trace-table-caption" className="table-wrapper">
          <table className="data-table">
            <caption id="trace-table-caption">Immutable graph node &amp; guardrail execution traces</caption>
            <thead>
              <tr>
                <th scope="col">Node</th>
                <th scope="col">Event</th>
                <th scope="col">Duration</th>
                <th scope="col">Tokens</th>
                <th scope="col">Output / Details</th>
              </tr>
            </thead>
            <tbody>
              {visibleTraces.map((tr) => (
                <tr key={tr.traceId}>
                  <th scope="row">
                    <code>{tr.nodeName}</code>
                  </th>
                  <td data-label="Event">
                    <Badge
                      variant={
                        tr.eventType === 'SECURITY_BLOCK'
                          ? 'UNVERIFIED'
                          : tr.eventType === 'VERIFICATION'
                            ? 'BORDERLINE'
                            : 'NEUTRAL'
                      }
                      label={tr.eventType}
                    />
                  </td>
                  <td data-label="Duration">{tr.durationMs} ms</td>
                  <td data-label="Tokens">
                    {tr.promptTokens + tr.completionTokens > 0
                      ? `${tr.promptTokens} / ${tr.completionTokens}`
                      : '—'}
                  </td>
                  <td data-label="Output / Details">
                    {tr.outputSummary ?? tr.errorMessage ?? tr.inputSummary ?? '—'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <section className="card" aria-labelledby="eval-heading">
        <h2 id="eval-heading" className="section-title">
          26-Scenario Golden Eval Suite (CI Gate)
        </h2>
        <div tabIndex={0} role="region" aria-labelledby="eval-table-caption" className="table-wrapper">
          <table className="data-table">
            <caption id="eval-table-caption">Automated quality, boundary, grounding, and security evaluations</caption>
            <thead>
              <tr>
                <th scope="col">Scenario</th>
                <th scope="col">Category</th>
                <th scope="col">Description</th>
                <th scope="col">Metric</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {GOLDEN_EVAL_SCENARIOS.map((ev) => (
                <tr key={ev.id}>
                  <th scope="row">
                    <code>{ev.id}</code>
                  </th>
                  <td data-label="Category">{ev.category}</td>
                  <td data-label="Description">{ev.description}</td>
                  <td data-label="Metric">{ev.metric}</td>
                  <td data-label="Status">
                    <Badge variant="PASS" />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </>
  )
}

export default TracesPage
