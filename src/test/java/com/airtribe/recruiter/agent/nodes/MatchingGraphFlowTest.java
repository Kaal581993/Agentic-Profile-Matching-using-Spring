package com.airtribe.recruiter.agent.nodes;

import com.airtribe.recruiter.agent.tools.RecruitmentTools;
import com.airtribe.recruiter.agent.tracing.TraceEvent;
import com.airtribe.recruiter.agent.verification.RankDeltaExplainerService;
import com.airtribe.recruiter.config.MatchingGraphConfig;
import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.EventType;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.entities.ScoringWeights;
import com.airtribe.recruiter.repository.CandidateRepository;
import com.airtribe.recruiter.repository.InMemoryCandidateEvaluationRepository;
import com.airtribe.recruiter.service.strategy.DeepAnalysisStage;
import com.airtribe.recruiter.service.strategy.FinalDecisionStage;
import com.airtribe.recruiter.service.strategy.InitialScreenStage;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.CompiledGraph;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MatchingGraphFlowTest {

    @Test
    void happyPathTraversesAllNodesAndRecordsOrderedTraces() throws Exception {
        List<TraceEvent> events = new ArrayList<>();
        ApplicationEventPublisher publisher = e -> events.add((TraceEvent) e);

        JobRequirements reqs = new JobRequirements(
                "React Engineer", List.of("React"), List.of("TypeScript"),
                3.0, null, List.of(), ScoringWeights.defaults()
        );
        RecruitmentTools recruitmentTools = mock(RecruitmentTools.class);
        when(recruitmentTools.extractRequirements(any())).thenReturn(reqs);

        InitialScreenStage initial = mock(InitialScreenStage.class);
        when(initial.execute(any())).thenReturn(List.of(
                new CandidateMatch("cand-1", 0.03, List.of(new SearchHit("cand-1", "cand-1::0", "React 4 yrs", 5.0)))
        ));

        DeepAnalysisStage deep = mock(DeepAnalysisStage.class);
        when(deep.execute(any())).thenReturn(List.of(
                new CandidateEvaluation(
                        "cand-1", "res-1", "Alice", 4.0, 1.0, 0.5, 0.875,
                        Round.ROUND_2, Recommendation.HIRE,
                        List.of("React"), List.of(), List.of(), List.of()
                )
        ));

        CandidateRepository candidateRepo = mock(CandidateRepository.class);
        when(candidateRepo.count()).thenReturn(120L);

        SearchResumesNode searchNode = new SearchResumesNode(initial);
        MatchingGraphConfig config = new MatchingGraphConfig();
        CompiledGraph<MatchingAgentState> graph = config.matchingAgentGraph(
                new ParseNode(),
                new ExtractRequirementsNode(recruitmentTools),
                searchNode,
                new RankCandidatesNode(deep, searchNode),
                new GenerateReportNode(
                        new FinalDecisionStage(new InMemoryCandidateEvaluationRepository()),
                        new RankDeltaExplainerService(),
                        candidateRepo
                ),
                new HumanFeedbackNode(10),
                publisher
        );

        Optional<MatchingAgentState> finalState = graph.invoke(Map.of(
                MatchingAgentState.SESSION_ID, "sess-happy",
                MatchingAgentState.RAW_JD, "Looking for a React Engineer with 3+ years experience"
        ));

        assertThat(finalState).isPresent();
        MatchingAgentState state = finalState.get();
        assertThat(state.matchReport()).isPresent();
        assertThat(state.matchReport().get().totalScreened()).isEqualTo(120);
        assertThat(state.matchReport().get().evaluations().get(0).recommendation()).isEqualTo(Recommendation.HIRE);
        assertThat(state.iterationCount()).isEqualTo(1);

        List<String> executedOrder = events.stream()
                .filter(e -> e.eventType() == EventType.NODE_END)
                .map(TraceEvent::nodeName)
                .toList();

        assertThat(executedOrder).containsExactly(
                MatchingGraphConfig.NODE_PARSE_JD,
                MatchingGraphConfig.NODE_EXTRACT_REQUIREMENTS,
                MatchingGraphConfig.NODE_SEARCH_RESUMES,
                MatchingGraphConfig.NODE_RANK_CANDIDATES,
                MatchingGraphConfig.NODE_GENERATE_REPORT,
                MatchingGraphConfig.NODE_HUMAN_FEEDBACK
        );
    }

    @Test
    void shortJdShortCircuitsToClarificationWithoutRunningSearch() throws Exception {
        List<TraceEvent> events = new ArrayList<>();
        ApplicationEventPublisher publisher = e -> events.add((TraceEvent) e);

        SearchResumesNode searchNode = new SearchResumesNode(mock(InitialScreenStage.class));
        CompiledGraph<MatchingAgentState> graph = new MatchingGraphConfig().matchingAgentGraph(
                new ParseNode(),
                new ExtractRequirementsNode(mock(RecruitmentTools.class)),
                searchNode,
                new RankCandidatesNode(mock(DeepAnalysisStage.class), searchNode),
                new GenerateReportNode(
                        new FinalDecisionStage(new InMemoryCandidateEvaluationRepository()),
                        new RankDeltaExplainerService(),
                        mock(CandidateRepository.class)
                ),
                new HumanFeedbackNode(10),
                publisher
        );

        Optional<MatchingAgentState> finalState = graph.invoke(Map.of(
                MatchingAgentState.SESSION_ID, "sess-short",
                MatchingAgentState.RAW_JD, "Hire someone"
        ));

        assertThat(finalState).isPresent();
        assertThat(finalState.get().pendingUserAction()).contains("CLARIFY_JD");
        assertThat(events.stream()
                .filter(e -> e.eventType() == EventType.NODE_END)
                .map(TraceEvent::nodeName)
                .toList()).containsExactly(MatchingGraphConfig.NODE_PARSE_JD);
    }

    @Test
    void humanFeedbackNodeEnforcesMaxIterationCap() {
        HumanFeedbackNode node = new HumanFeedbackNode(3);
        MatchingAgentState state = new MatchingAgentState(Map.of(
                MatchingAgentState.ITERATION_COUNT, 3,
                MatchingAgentState.PENDING_USER_ACTION, "REFINING"
        ));

        Map<String, Object> delta = node.apply(state);
        assertThat(delta.get(MatchingAgentState.PENDING_USER_ACTION)).isEqualTo("EXIT");
    }
}
