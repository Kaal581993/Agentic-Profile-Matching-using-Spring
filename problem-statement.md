# Problem Statement: Candidate Matching & Screening Agent

## Brief

### Assignment Requirements

#### Part A: Agent Architecture (40%)

Create `matching_agent.py` using LangGraph:

1. **Agent State Design**
   - Track conversation history
   - Maintain job requirements understanding
   - Store candidate shortlist and reasoning

2. **Agent Workflow (Graph Structure)**
   `START → Parse JD → Extract Requirements → Search Resumes → Rank Candidates → Generate Report → Human Feedback Loop → END`

3. **Tools Available to Agent**
   - All file system tools (from Milestone 1)
   - RAG search tool (from Milestone 2)
   - Additional tools:
     - `extract_requirements(jd: str)` - Parse must-have vs nice-to-have
     - `compare_candidates(candidate_ids: list)` - Head-to-head comparison
     - `generate_interview_questions(candidate_id: str)` - Create screening questions

---

#### Part B: Interactive Features (30%)

1. **Conversational Interface**
   - Accept natural language queries:
     - “Find me candidates with React and 3+ years experience”
     - “Compare the top 3 matches side by side”
     - “Why did John rank higher than Jane?”

2. **Iterative Refinement**
   - Allow users to adjust requirements mid-conversation
   - Agent re-ranks based on new criteria
   - Explains changes in rankings

---

#### Part C: Advanced Capabilities (30%)

1. **Multi-Round Screening**
   - Initial screen: top 10 from 100 resumes
   - Second round: deep analysis of top 10
   - Final round: generate hire/no-hire recommendation

2. **Explainability**
   - Generate detailed match reports
   - Highlight strengths and gaps for each candidate
   - Provide improvement suggestions for borderline candidates

---

### Submission Guidelines

- LangGraph-based agent implementation
- State machine diagram (visual representation)
- Chat interface (CLI or Streamlit/Gradio)
- Test scenarios: 5+ conversation flows
- Demo video (5-6 minutes) showing agent reasoning
