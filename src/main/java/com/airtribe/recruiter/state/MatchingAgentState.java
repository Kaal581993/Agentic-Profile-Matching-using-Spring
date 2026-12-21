package com.airtribe.recruiter.state;

import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.entities.RankSnapshot;
import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class MatchingAgentState extends AgentState {

    public static final String SESSION_ID = "session_id";
    public static final String CONVERSATION_HISTORY = "conversation_history";
    public static final String RAW_JD = "raw_jd";
    public static final String JOB_REQUIREMENTS = "job_requirements";
    public static final String CANDIDATE_POOL_IDS = "candidate_pool_ids";
    public static final String EVALUATIONS = "evaluations";
    public static final String PREVIOUS_RANK_SNAPSHOT = "previous_rank_snapshot";
    public static final String CURRENT_RANK_SNAPSHOT = "current_rank_snapshot";
    public static final String MATCH_REPORT = "match_report";
    public static final String ITERATION_COUNT = "iteration_count";
    public static final String PENDING_USER_ACTION = "pending_user_action";

    public static final Map<String, Channel<?>> SCHEMA = Map.ofEntries(
        // Append channel (preserves duplicate messages like "ok" or "continue")
        Map.entry(CONVERSATION_HISTORY, Channels.appenderWithDuplicate(ArrayList::new)),

        // Overwrite channels — Collections (default to empty list instead of null)
        Map.entry(CANDIDATE_POOL_IDS, Channels.base(ArrayList::new)),
        Map.entry(EVALUATIONS, Channels.base(ArrayList::new)),

        // Overwrite channel — Counter (default to 0)
        Map.entry(ITERATION_COUNT, Channels.base(() -> 0)),

        // Overwrite channels — Optional single objects (default to null)
        Map.entry(SESSION_ID, Channels.base(() -> null)),
        Map.entry(RAW_JD, Channels.base(() -> null)),
        Map.entry(JOB_REQUIREMENTS, Channels.base(() -> null)),
        Map.entry(PREVIOUS_RANK_SNAPSHOT, Channels.base(() -> null)),
        Map.entry(CURRENT_RANK_SNAPSHOT, Channels.base(() -> null)),
        Map.entry(MATCH_REPORT, Channels.base(() -> null)),
        Map.entry(PENDING_USER_ACTION, Channels.base(() -> null))
    );

    public MatchingAgentState(Map<String, Object> initData) {
        super(initData);
    }

    public Optional<String> sessionId() {
        return this.value(SESSION_ID);
    }

    public Optional<String> rawJd() {
        return this.value(RAW_JD);
    }

    public Optional<JobRequirements> jobRequirements() {
        return this.value(JOB_REQUIREMENTS);
    }

    public Optional<RankSnapshot> previousRankSnapshot() {
        return this.value(PREVIOUS_RANK_SNAPSHOT);
    }

    public Optional<RankSnapshot> currentRankSnapshot() {
        return this.value(CURRENT_RANK_SNAPSHOT);
    }

    public Optional<MatchReport> matchReport() {
        return this.value(MATCH_REPORT);
    }

    public Optional<String> pendingUserAction() {
        return this.value(PENDING_USER_ACTION);
    }

    public int iterationCount() {
        return this.<Integer>value(ITERATION_COUNT).orElse(0);
    }

    public List<String> conversationHistory() {
        return this.<List<String>>value(CONVERSATION_HISTORY).orElse(List.of());
    }

    public List<String> candidatePoolIds() {
        return this.<List<String>>value(CANDIDATE_POOL_IDS).orElse(List.of());
    }

    public List<CandidateEvaluation> evaluations() {
        return this.<List<CandidateEvaluation>>value(EVALUATIONS).orElse(List.of());
    }
}
