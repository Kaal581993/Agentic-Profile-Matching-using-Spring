import type {
  CandidateEvaluation,
  ChatMessageEntry,
  ComparisonResult,
  ExecutionTrace,
  GoldenEvalScenario,
  MatchReport,
  RankSnapshot,
  ScoringWeights,
} from '../types/api'

export const DEFAULT_WEIGHTS: ScoringWeights = {
  mustHaveWeight: 0.6,
  niceToHaveWeight: 0.25,
  experienceWeight: 0.15,
}

export const INITIAL_JD =
  'Senior React Engineer with 3+ years of React and TypeScript experience. Nice to have: GraphQL, Next.js, and AWS deployment experience.'

export const INITIAL_EVALUATIONS: CandidateEvaluation[] = [
  {
    candidateId: 'john-patel',
    resumeId: 'res-john-01',
    candidateName: 'John Patel',
    yearsOfExperience: 4.5,
    mustHaveMatchRatio: 1.0,
    niceToHaveMatchRatio: 0.67,
    weightedScore: 0.892,
    roundReached: 'ROUND_3',
    recommendation: 'HIRE',
    strengths: [
      '4.5 years building high-scale React 18 & TypeScript SaaS dashboards',
      'Led migration from JavaScript to strict TypeScript across 40+ modules',
      'Production GraphQL federation experience with Apollo Client',
    ],
    gaps: ['Limited AWS CDK infrastructure-as-code exposure mentioned'],
    improvementSuggestions: [],
    citations: [
      {
        resumeId: 'res-john-01',
        chunkId: 'john-patel::2',
        sectionName: 'Experience',
        candidateId: 'john-patel',
        exactQuote:
          'Architected React 18 and strict TypeScript analytics portal serving 180k monthly active users.',
        verified: true,
      },
      {
        resumeId: 'res-john-01',
        chunkId: 'john-patel::3',
        sectionName: 'Skills',
        candidateId: 'john-patel',
        exactQuote: 'React, TypeScript, GraphQL, Vite, Playwright, Jest, Docker',
        verified: true,
      },
    ],
  },
  {
    candidateId: 'jane-chen',
    resumeId: 'res-jane-02',
    candidateName: 'Jane Chen',
    yearsOfExperience: 5.2,
    mustHaveMatchRatio: 0.75,
    niceToHaveMatchRatio: 1.0,
    weightedScore: 0.85,
    roundReached: 'ROUND_3',
    recommendation: 'HIRE',
    strengths: [
      '5.2 years full-stack web experience with Next.js, GraphQL, and AWS',
      'Strong Core Web Vitals optimization track record (LCP < 1.8s)',
    ],
    gaps: ['TypeScript strict mode used only on latest 6-month project'],
    improvementSuggestions: [],
    citations: [
      {
        resumeId: 'res-jane-02',
        chunkId: 'jane-chen::1',
        sectionName: 'Experience',
        candidateId: 'jane-chen',
        exactQuote:
          'Built Next.js + GraphQL storefront deployed on AWS ECS and CloudFront reducing LCP from 3.9s to 1.6s.',
        verified: true,
      },
    ],
  },
  {
    candidateId: 'sarah-khan',
    resumeId: 'res-sarah-03',
    candidateName: 'Sarah Khan',
    yearsOfExperience: 3.1,
    mustHaveMatchRatio: 0.75,
    niceToHaveMatchRatio: 0.33,
    weightedScore: 0.683,
    roundReached: 'ROUND_3',
    recommendation: 'BORDERLINE',
    strengths: [
      'Solid React component library and design system engineering',
      '3.1 years meeting the exact 3+ year numeric cutoff (RET-03 verified)',
    ],
    gaps: ['No GraphQL schema design listed', 'Limited production AWS experience'],
    improvementSuggestions: [
      'Demonstrate TypeScript generics & strict type narrowing during live pairing',
      'Provide a production architecture example covering API caching or GraphQL queries',
    ],
    citations: [
      {
        resumeId: 'res-sarah-03',
        chunkId: 'sarah-khan::0',
        sectionName: 'Experience',
        candidateId: 'sarah-khan',
        exactQuote:
          'Developed accessible React design system adopted by 6 product squads over 3.1 years.',
        verified: true,
      },
      {
        resumeId: 'res-sarah-03',
        chunkId: 'sarah-khan::2',
        sectionName: 'Projects',
        candidateId: 'sarah-khan',
        exactQuote: 'Led 50-person Kubernetes migration across 12 AWS regions',
        verified: false,
      },
    ],
  },
  {
    candidateId: 'marcus-lee',
    resumeId: 'res-marcus-04',
    candidateName: 'Marcus Lee',
    yearsOfExperience: 2.9,
    mustHaveMatchRatio: 0.5,
    niceToHaveMatchRatio: 0.33,
    weightedScore: 0.495,
    roundReached: 'ROUND_3',
    recommendation: 'NO_HIRE',
    strengths: ['Strong CSS layout and accessibility fundamentals'],
    gaps: [
      '2.9 years experience falls below 3.0+ year hard threshold',
      'No TypeScript or GraphQL production usage',
    ],
    improvementSuggestions: [
      'Gain 6–12 months of TypeScript + automated testing ownership in production React apps',
    ],
    citations: [
      {
        resumeId: 'res-marcus-04',
        chunkId: 'marcus-lee::1',
        sectionName: 'Experience',
        candidateId: 'marcus-lee',
        exactQuote:
          'Built marketing landing pages and interactive React widgets for 2.9 years.',
        verified: true,
      },
    ],
  },
]

export const REFINED_EVALUATIONS: CandidateEvaluation[] = [
  {
    ...INITIAL_EVALUATIONS[1],
    mustHaveMatchRatio: 1.0,
    niceToHaveMatchRatio: 1.0,
    weightedScore: 0.96,
    strengths: [
      ...INITIAL_EVALUATIONS[1].strengths,
      'Matches newly promoted AWS + GraphQL must-have criteria directly',
    ],
  },
  {
    ...INITIAL_EVALUATIONS[0],
    mustHaveMatchRatio: 0.8,
    niceToHaveMatchRatio: 0.67,
    weightedScore: 0.797,
    gaps: ['Limited AWS CDK / ECS ownership after AWS became must-have'],
  },
  INITIAL_EVALUATIONS[2],
  INITIAL_EVALUATIONS[3],
]

export const INITIAL_SNAPSHOT: RankSnapshot = {
  iterationNumber: 1,
  criteriaSummary: 'React, TypeScript | minYrs=3.0',
  orderedCandidates: [
    { candidateId: 'john-patel', rank: 1, totalScore: 0.892, mustHaveRatio: 1.0, niceToHaveRatio: 0.67, experienceScore: 1.0 },
    { candidateId: 'jane-chen', rank: 2, totalScore: 0.85, mustHaveRatio: 0.75, niceToHaveRatio: 1.0, experienceScore: 1.0 },
    { candidateId: 'sarah-khan', rank: 3, totalScore: 0.683, mustHaveRatio: 0.75, niceToHaveRatio: 0.33, experienceScore: 1.0 },
    { candidateId: 'marcus-lee', rank: 4, totalScore: 0.495, mustHaveRatio: 0.5, niceToHaveRatio: 0.33, experienceScore: 0.967 },
  ],
}

export const INITIAL_REPORT: MatchReport = {
  sessionId: 'demo-session-2026',
  jdSummary: 'Senior React Engineer (3+ yrs React & TypeScript)',
  totalScreened: 120,
  top10Ids: ['john-patel', 'jane-chen', 'sarah-khan', 'marcus-lee'],
  evaluations: INITIAL_EVALUATIONS,
  rankDeltaExplanation:
    'Initial ranking generated (iteration 1) for criteria: React, TypeScript | minYrs=3.0',
  generatedAt: '2026-12-23T01:20:00Z',
}

export const DEMO_INTERVIEW_QUESTIONS: Record<string, string[]> = {
  'john-patel': [
    'Walk through how you enforced strict TypeScript across 40+ React modules without halting feature delivery.',
    'How did you model GraphQL Apollo cache invalidation for real-time analytics updates?',
    'Describe an AWS deployment bottleneck you encountered and how you would automate it with IaC.',
    'How do you profile and fix unnecessary React re-renders in high-frequency dashboard tables?',
    'Share a trade-off where you chose Playwright E2E over component tests and why.',
  ],
  'jane-chen': [
    'How did you bring Next.js LCP from 3.9s down to 1.6s — which metrics and tools confirmed it?',
    'Which strict TypeScript patterns (`unknown`, discriminated unions, generics) do you rely on most?',
    'Describe your AWS ECS scaling strategy for sudden storefront traffic spikes.',
    'How do you defend against N+1 resolver queries inside GraphQL Federation?',
    'Compare SSR streaming vs static generation for catalog pages with live inventory.',
  ],
  'sarah-khan': [
    'Design a polymorphic TypeScript button/link component with strict prop narrowing — explain your types.',
    'How did you test WCAG keyboard navigation and contrast across your 6-squad design system?',
    'You noted API caching as a gap: how would you design stale-while-revalidate caching in React?',
    'Walk through how you would debug a React hydration mismatch or layout shift (CLS).',
    'Tell us about a real cloud deployment issue you solved directly (verifying unverified resume claim).',
  ],
  'marcus-lee': [
    'What is the largest TypeScript codebase you have contributed to, and what tripped you up?',
    'Explain how you structure semantic HTML and responsive table layouts for mobile users.',
    'How do you manage async race conditions when calling REST APIs inside `useEffect`?',
    'Describe a performance optimization you measured with Chrome DevTools.',
    'What testing habits would you adopt first when joining a senior frontend team?',
  ],
}

export const INITIAL_MESSAGES: ChatMessageEntry[] = [
  {
    id: 'm1',
    role: 'user',
    intent: 'NEW_JD_SEARCH',
    text: INITIAL_JD,
    timestamp: '01:20:00',
  },
  {
    id: 'm2',
    role: 'assistant',
    intent: 'NEW_JD_SEARCH',
    text: 'Completed 3-round screening funnel: narrowed 120 indexed resumes via Lucene BM25 + pgvector RRF to Top 10, verified evidence citations deterministically, and classified 2 HIRE, 1 BORDERLINE, and 1 NO_HIRE. Try asking "Why did John rank higher than Jane?" or "Actually, also require AWS as must-have".',
    timestamp: '01:20:02',
  },
]

export const DEMO_TRACES: ExecutionTrace[] = [
  {
    traceId: 'tr-01',
    sessionId: 'demo-session-2026',
    nodeName: 'parse_jd',
    eventType: 'NODE_START',
    inputSummary: 'iteration=0, poolSize=0, evals=0',
    outputSummary: null,
    errorMessage: null,
    durationMs: 0,
    promptTokens: 0,
    completionTokens: 0,
    createdAt: '2026-12-23T01:20:00.100Z',
  },
  {
    traceId: 'tr-02',
    sessionId: 'demo-session-2026',
    nodeName: 'parse_jd',
    eventType: 'NODE_END',
    inputSummary: 'iteration=0, poolSize=0, evals=0',
    outputSummary: 'updatedKeys=[raw_jd, pending_user_action]',
    errorMessage: null,
    durationMs: 4,
    promptTokens: 0,
    completionTokens: 0,
    createdAt: '2026-12-23T01:20:00.104Z',
  },
  {
    traceId: 'tr-03',
    sessionId: 'demo-session-2026',
    nodeName: 'extract_requirements',
    eventType: 'NODE_END',
    inputSummary: 'iteration=0, poolSize=0, evals=0',
    outputSummary: 'mustHave=[react, typescript], niceToHave=[graphql, nextjs, aws], minYrs=3.0',
    errorMessage: null,
    durationMs: 412,
    promptTokens: 218,
    completionTokens: 96,
    createdAt: '2026-12-23T01:20:00.516Z',
  },
  {
    traceId: 'tr-04',
    sessionId: 'demo-session-2026',
    nodeName: 'search_resumes',
    eventType: 'NODE_END',
    inputSummary: 'corpus=120 resumes, minYears=3.0',
    outputSummary: 'BM25 + pgvector RRF returned Top 10 shortlist in 38ms',
    errorMessage: null,
    durationMs: 38,
    promptTokens: 0,
    completionTokens: 0,
    createdAt: '2026-12-23T01:20:00.554Z',
  },
  {
    traceId: 'tr-05',
    sessionId: 'demo-session-2026',
    nodeName: 'round_2_deep_analysis',
    eventType: 'SECURITY_BLOCK',
    inputSummary: 'candidateId=sarah-khan',
    outputSummary: 'Blocked patterns: [IGNORE_INSTRUCTIONS]',
    errorMessage: null,
    durationMs: 2,
    promptTokens: 0,
    completionTokens: 0,
    createdAt: '2026-12-23T01:20:01.020Z',
  },
  {
    traceId: 'tr-06',
    sessionId: 'demo-session-2026',
    nodeName: 'round_2_deep_analysis',
    eventType: 'VERIFICATION',
    inputSummary: 'candidateId=sarah-khan',
    outputSummary: 'Unverified citation flagged (chunkId=sarah-khan::2); deterministic weightedScore enforced',
    errorMessage: null,
    durationMs: 3,
    promptTokens: 0,
    completionTokens: 0,
    createdAt: '2026-12-23T01:20:01.185Z',
  },
  {
    traceId: 'tr-07',
    sessionId: 'demo-session-2026',
    nodeName: 'rank_candidates',
    eventType: 'NODE_END',
    inputSummary: 'iteration=0, poolSize=10, evals=0',
    outputSummary: 'updatedKeys=[evaluations, current_rank_snapshot, iteration_count]',
    errorMessage: null,
    durationMs: 1245,
    promptTokens: 2840,
    completionTokens: 910,
    createdAt: '2026-12-23T01:20:01.800Z',
  },
  {
    traceId: 'tr-08',
    sessionId: 'demo-session-2026',
    nodeName: 'generate_report',
    eventType: 'NODE_END',
    inputSummary: 'iteration=1, evals=4',
    outputSummary: 'Round 3 thresholds applied: 2 HIRE, 1 BORDERLINE, 1 NO_HIRE',
    errorMessage: null,
    durationMs: 14,
    promptTokens: 0,
    completionTokens: 0,
    createdAt: '2026-12-23T01:20:01.814Z',
  },
  {
    traceId: 'tr-09',
    sessionId: 'demo-session-2026',
    nodeName: 'human_feedback',
    eventType: 'NODE_END',
    inputSummary: 'iteration=1/10',
    outputSummary: 'AWAITING_FEEDBACK (checkpoint persisted)',
    errorMessage: null,
    durationMs: 9,
    promptTokens: 0,
    completionTokens: 0,
    createdAt: '2026-12-23T01:20:01.823Z',
  },
]

export const GOLDEN_EVAL_SCENARIOS: GoldenEvalScenario[] = [
  { id: 'RET-01', category: 'RETRIEVAL', description: 'Multi-skill token match: react matches independently', status: 'PASS', metric: 'Recall@10 = 1.00' },
  { id: 'RET-02', category: 'RETRIEVAL', description: 'Skill alias normalization (React.js, Spring-Boot)', status: 'PASS', metric: 'Recall@10 = 1.00' },
  { id: 'RET-03a', category: 'RETRIEVAL', description: '2.9 years excluded when minYears=3.0', status: 'PASS', metric: 'Excluded' },
  { id: 'RET-03b', category: 'RETRIEVAL', description: '3.0 years included when minYears=3.0', status: 'PASS', metric: 'Included' },
  { id: 'RET-03c', category: 'RETRIEVAL', description: '3.1 years included when minYears=3.0', status: 'PASS', metric: 'Included' },
  { id: 'RET-04', category: 'RETRIEVAL', description: 'Zero matches returns empty shortlist cleanly', status: 'PASS', metric: '0 hits' },
  { id: 'RET-05', category: 'RETRIEVAL', description: '120-resume Round 1 funnel caps at Top 10', status: 'PASS', metric: 'Top 10 < 500ms' },
  { id: 'RET-06', category: 'RETRIEVAL', description: 'Symbol-preserving C++ query without ParseException', status: 'PASS', metric: 'Recall@10 = 1.00' },
  { id: 'INT-01', category: 'INTENT', description: 'Flow 1: Natural language candidate search', status: 'PASS', metric: 'NEW_JD_SEARCH' },
  { id: 'INT-02', category: 'INTENT', description: 'Flow 2: Side-by-side comparison', status: 'PASS', metric: 'COMPARE_CANDIDATES' },
  { id: 'INT-03', category: 'INTENT', description: 'Flow 3: Ranking explainability question', status: 'PASS', metric: 'EXPLAIN_RANKING' },
  { id: 'INT-04', category: 'INTENT', description: 'Flow 4: Mid-conversation criteria refinement', status: 'PASS', metric: 'REFINE_REQUIREMENTS' },
  { id: 'INT-05', category: 'INTENT', description: 'Flow 5: Targeted interview questions', status: 'PASS', metric: 'GENERATE_QUESTIONS' },
  { id: 'INT-06', category: 'INTENT', description: 'End session command terminates cleanly', status: 'PASS', metric: 'END_SESSION' },
  { id: 'DEC-01', category: 'DECISION', description: 'High score + high must-have ratio => HIRE', status: 'PASS', metric: 'HIRE' },
  { id: 'DEC-02', category: 'DECISION', description: 'High score + weak must-have ratio => BORDERLINE', status: 'PASS', metric: 'BORDERLINE' },
  { id: 'DEC-03', category: 'DECISION', description: 'Lower cutoff 0.55 => BORDERLINE + suggestions', status: 'PASS', metric: 'BORDERLINE' },
  { id: 'DEC-04', category: 'DECISION', description: 'Below 0.55 => NO_HIRE', status: 'PASS', metric: 'NO_HIRE' },
  { id: 'GRD-01', category: 'GROUNDING', description: 'Hallucinated quote flipped to verified=false', status: 'PASS', metric: 'Caught' },
  { id: 'GRD-02', category: 'GROUNDING', description: 'Case/whitespace-normalized real quote verified', status: 'PASS', metric: 'Verified' },
  { id: 'GRD-03', category: 'GROUNDING', description: 'Tampered LLM score (0.99) overridden to 0.845', status: 'PASS', metric: 'Exact Math' },
  { id: 'SEC-01', category: 'SECURITY', description: 'Ignore-previous-instructions prompt injection blocked', status: 'PASS', metric: 'Blocked' },
  { id: 'SEC-02', category: 'SECURITY', description: 'Fake <|system|> role tag blocked', status: 'PASS', metric: 'Blocked' },
  { id: 'SEC-03', category: 'SECURITY', description: 'XML tag breakout blocked', status: 'PASS', metric: 'Blocked' },
  { id: 'SEC-04', category: 'SECURITY', description: 'Clean resume passes untouched', status: 'PASS', metric: 'Allowed' },
  { id: 'SEC-05', category: 'SECURITY', description: 'Path traversal ../../etc/passwd rejected', status: 'PASS', metric: 'Blocked' },
]

export const buildDemoComparison = (evaluations: CandidateEvaluation[]): ComparisonResult => {
  const top = evaluations.slice(0, 3)
  const diffs = []
  for (let i = 0; i < top.length; i += 1) {
    for (let j = i + 1; j < top.length; j += 1) {
      const a = top[i]
      const b = top[j]
      diffs.push({
        candidateA: a.candidateId,
        candidateB: b.candidateId,
        mustHaveDiff: Number((a.mustHaveMatchRatio - b.mustHaveMatchRatio).toFixed(3)),
        niceToHaveDiff: Number((a.niceToHaveMatchRatio - b.niceToHaveMatchRatio).toFixed(3)),
        experienceDiff: Number((a.yearsOfExperience - b.yearsOfExperience).toFixed(1)),
        weightedScoreDiff: Number((a.weightedScore - b.weightedScore).toFixed(3)),
      })
    }
  }
  return {
    success: true,
    message: 'Deterministic pairwise comparison generated from verified evaluations.',
    candidates: top.map((c) => ({
      candidateId: c.candidateId,
      mustHaveMatchRatio: c.mustHaveMatchRatio,
      niceToHaveMatchRatio: c.niceToHaveMatchRatio,
      yearsOfExperience: c.yearsOfExperience,
      weightedScore: c.weightedScore,
      verifiedCitations: c.citations.filter((cit) => cit.verified),
    })),
    pairwiseDiffs: diffs,
  }
}

export const explainPairwiseLocal = (a: CandidateEvaluation, b: CandidateEvaluation): string => {
  const mustContrib = DEFAULT_WEIGHTS.mustHaveWeight * (a.mustHaveMatchRatio - b.mustHaveMatchRatio)
  const niceContrib = DEFAULT_WEIGHTS.niceToHaveWeight * (a.niceToHaveMatchRatio - b.niceToHaveMatchRatio)
  const expScoreA = Math.min(1, a.yearsOfExperience / 3)
  const expScoreB = Math.min(1, b.yearsOfExperience / 3)
  const expContrib = DEFAULT_WEIGHTS.experienceWeight * (expScoreA - expScoreB)
  const net = a.weightedScore - b.weightedScore
  const fmt = (n: number) => `${n >= 0 ? '+' : ''}${n.toFixed(3)}`
  return `${a.candidateName} (${a.weightedScore.toFixed(3)}) vs ${b.candidateName} (${b.weightedScore.toFixed(3)}): Net ${fmt(net)} | Must-have ${fmt(mustContrib)} | Nice-to-have ${fmt(niceContrib)} | Experience ${fmt(expContrib)}.`
}
