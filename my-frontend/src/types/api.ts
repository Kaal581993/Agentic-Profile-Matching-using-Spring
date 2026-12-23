export type Recommendation = 'HIRE' | 'BORDERLINE' | 'NO_HIRE'
export type Round = 'ROUND_1' | 'ROUND_2' | 'ROUND_3'
export type EventType =
  | 'NODE_START'
  | 'NODE_END'
  | 'TOOL_CALL'
  | 'ERROR'
  | 'SECURITY_BLOCK'
  | 'VERIFICATION'

export type UserIntent =
  | 'NEW_JD_SEARCH'
  | 'REFINE_REQUIREMENTS'
  | 'COMPARE_CANDIDATES'
  | 'EXPLAIN_RANKING'
  | 'GENERATE_QUESTIONS'
  | 'END_SESSION'

export interface ScoringWeights {
  mustHaveWeight: number
  niceToHaveWeight: number
  experienceWeight: number
}

export interface JobRequirements {
  roleTitle: string
  mustHaveSkills: string[]
  niceToHaveSkills: string[]
  minExperience: number
  maxExperience: number | null
  domainConstraints: string[]
  scoringWeights: ScoringWeights
}

export interface EvidenceCitation {
  resumeId: string
  chunkId: string
  sectionName: string
  candidateId: string
  exactQuote: string
  verified: boolean
}

export interface CandidateEvaluation {
  candidateId: string
  resumeId: string
  candidateName: string
  yearsOfExperience: number
  mustHaveMatchRatio: number
  niceToHaveMatchRatio: number
  weightedScore: number
  roundReached: Round
  recommendation: Recommendation
  strengths: string[]
  gaps: string[]
  improvementSuggestions: string[]
  citations: EvidenceCitation[]
}

export interface RankedCandidate {
  candidateId: string
  rank: number
  totalScore: number
  mustHaveRatio: number
  niceToHaveRatio: number
  experienceScore: number
}

export interface RankSnapshot {
  iterationNumber: number
  criteriaSummary: string
  orderedCandidates: RankedCandidate[]
}

export interface MatchReport {
  sessionId: string
  jdSummary: string
  totalScreened: number
  top10Ids: string[]
  evaluations: CandidateEvaluation[]
  rankDeltaExplanation: string
  generatedAt: string
}

export interface CandidateSnapshot {
  candidateId: string
  mustHaveMatchRatio: number
  niceToHaveMatchRatio: number
  yearsOfExperience: number
  weightedScore: number
  verifiedCitations: EvidenceCitation[]
}

export interface PairwiseDiff {
  candidateA: string
  candidateB: string
  mustHaveDiff: number
  niceToHaveDiff: number
  experienceDiff: number
  weightedScoreDiff: number
}

export interface ComparisonResult {
  success: boolean
  message: string
  candidates: CandidateSnapshot[]
  pairwiseDiffs: PairwiseDiff[]
}

export interface ChatTurnResponse {
  sessionId: string
  intent: UserIntent
  reply: string
  report: MatchReport | null
  comparison: ComparisonResult | null
  interviewQuestions: string[]
  iterationCount: number
}

export interface ExecutionTrace {
  traceId: string
  sessionId: string
  nodeName: string
  eventType: EventType
  inputSummary: string | null
  outputSummary: string | null
  errorMessage: string | null
  durationMs: number
  promptTokens: number
  completionTokens: number
  createdAt: string
}

export interface ChatMessageEntry {
  id: string
  role: 'user' | 'assistant'
  intent?: UserIntent
  text: string
  timestamp: string
}

export interface GoldenEvalScenario {
  id: string
  category: 'RETRIEVAL' | 'INTENT' | 'DECISION' | 'GROUNDING' | 'SECURITY'
  description: string
  status: 'PASS'
  metric: string
}

export interface CandidateSummary {
  id: string
  name: string
  totalExperience: number
  skills: string[]
  rawTextHash: string
  createdAt: string
}

export interface IngestionReport {
  ingestedCount: number
  skippedDuplicatesCount: number
  failedCount: number
  failedFiles: string[]
}
