import fs from 'node:fs'
import path from 'node:path'
import zlib from 'node:zlib'
import { performance } from 'node:perf_hooks'
import { execSync } from 'node:child_process'

const root = path.resolve(import.meta.dirname, '..')
const distDir = path.join(root, 'dist', 'assets')

// 1. Measure Vite production build time
const tBuildStart = performance.now()
execSync('npm run build', { cwd: root, stdio: 'pipe' })
const buildMs = performance.now() - tBuildStart

// 2. Measure raw + gzip bundle sizes
const files = fs.existsSync(distDir) ? fs.readdirSync(distDir) : []
const assets = files.map((file) => {
  const raw = fs.readFileSync(path.join(distDir, file))
  const gzip = zlib.gzipSync(raw)
  return {
    file,
    rawKb: Number((raw.length / 1024).toFixed(2)),
    gzipKb: Number((gzip.length / 1024).toFixed(2)),
  }
})
const totalRawKb = Number(assets.reduce((a, b) => a + b.rawKb, 0).toFixed(2))
const totalGzipKb = Number(assets.reduce((a, b) => a + b.gzipKb, 0).toFixed(2))

// 3. Runtime micro-benchmarks (1,000 iterations each)
const corpus = Array.from({ length: 120 }, (_, i) => ({
  id: `cand-${i + 1}`,
  years: 1 + (i % 8) * 0.6,
  mustHave: (i % 5) / 4,
  niceToHave: (i % 4) / 3,
  score: Number((0.6 * ((i % 5) / 4) + 0.25 * ((i % 4) / 3) + 0.15 * Math.min(1, (1 + (i % 8) * 0.6) / 3)).toFixed(4)),
}))

const benchSort = () => {
  const t0 = performance.now()
  for (let iter = 0; iter < 1000; iter += 1) {
    corpus
      .filter((c) => c.years >= 3.0)
      .sort((a, b) => b.score - a.score || b.mustHave - a.mustHave || a.id.localeCompare(b.id))
      .slice(0, 10)
  }
  return (performance.now() - t0) / 1000
}

const queries = [
  'Find me candidates with React and 3+ years experience',
  'Compare the top 3 matches side by side',
  'Why did John rank higher than Jane?',
  'Actually, also require AWS as must-have',
  'Generate interview questions for borderline candidate',
]
const classify = (m) => {
  const l = m.toLowerCase()
  if (/^(exit|quit|bye|done|stop|end session)\b/.test(l)) return 'END_SESSION'
  if (l.includes('question')) return 'GENERATE_QUESTIONS'
  if (l.includes('compare') || l.includes('side by side')) return 'COMPARE_CANDIDATES'
  if (l.includes('why did') || l.includes('rank higher')) return 'EXPLAIN_RANKING'
  if (l.includes('actually') || l.includes('must-have')) return 'REFINE_REQUIREMENTS'
  return 'NEW_JD_SEARCH'
}
const benchIntent = () => {
  const t0 = performance.now()
  for (let iter = 0; iter < 10000; iter += 1) {
    for (const q of queries) classify(q)
  }
  return ((performance.now() - t0) / (10000 * queries.length)) * 1000 // microseconds
}

const sortAvgMs = benchSort()
const intentAvgUs = benchIntent()

console.log('=== TALENTMATCH FRONTEND BENCHMARK RESULTS ===')
console.log(`Production Build Time: ${buildMs.toFixed(0)} ms`)
console.log(`Total Bundle Size:     ${totalRawKb} KB raw | ${totalGzipKb} KB gzip`)
for (const a of assets) {
  console.log(`  - ${a.file}: ${a.rawKb} KB raw / ${a.gzipKb} KB gzip`)
}
console.log(`120-Candidate Filter+Sort+Top10 (1k runs): ${sortAvgMs.toFixed(4)} ms/op`)
console.log(`Client Intent Classification (50k runs):   ${intentAvgUs.toFixed(3)} µs/op`)
