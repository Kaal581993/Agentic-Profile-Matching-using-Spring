package com.airtribe.recruiter.config;

import com.airtribe.recruiter.agent.nodes.ExtractRequirementsNode;
import com.airtribe.recruiter.agent.nodes.GenerateReportNode;
import com.airtribe.recruiter.agent.nodes.HumanFeedbackNode;
import com.airtribe.recruiter.agent.nodes.ParseNode;
import com.airtribe.recruiter.agent.nodes.RankCandidatesNode;
import com.airtribe.recruiter.agent.nodes.SearchResumesNode;
import com.airtribe.recruiter.agent.tracing.TracedNodeAction;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncEdgeAction;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

@Configuration
public class MatchingGraphConfig {

    public static final String NODE_PARSE_JD = "parse_jd";
    public static final String NODE_EXTRACT_REQUIREMENTS = "extract_requirements";
    public static final String NODE_SEARCH_RESUMES = "search_resumes";
    public static final String NODE_RANK_CANDIDATES = "rank_candidates";
    public static final String NODE_GENERATE_REPORT = "generate_report";
    public static final String NODE_HUMAN_FEEDBACK = "human_feedback";

    @Bean
    @ConditionalOnMissingBean
    public JsonMapper jsonMapper() {
        return JsonMapper.builder().build();
    }

    @Bean
    public CompiledGraph<MatchingAgentState> matchingAgentGraph(
            ParseNode parseNode,
            ExtractRequirementsNode extractRequirementsNode,
            SearchResumesNode searchResumesNode,
            RankCandidatesNode rankCandidatesNode,
            GenerateReportNode generateReportNode,
            HumanFeedbackNode humanFeedbackNode,
            ApplicationEventPublisher eventPublisher
    ) throws GraphStateException {
        StateGraph<MatchingAgentState> graph =
                new StateGraph<>(MatchingAgentState.SCHEMA, MatchingAgentState::new);

        graph.addNode(NODE_PARSE_JD, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_PARSE_JD, parseNode, eventPublisher)));
        graph.addNode(NODE_EXTRACT_REQUIREMENTS, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_EXTRACT_REQUIREMENTS, extractRequirementsNode, eventPublisher)));
        graph.addNode(NODE_SEARCH_RESUMES, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_SEARCH_RESUMES, searchResumesNode, eventPublisher)));
        graph.addNode(NODE_RANK_CANDIDATES, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_RANK_CANDIDATES, rankCandidatesNode, eventPublisher)));
        graph.addNode(NODE_GENERATE_REPORT, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_GENERATE_REPORT, generateReportNode, eventPublisher)));
        graph.addNode(NODE_HUMAN_FEEDBACK, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_HUMAN_FEEDBACK, humanFeedbackNode, eventPublisher)));

        graph.addEdge(StateGraph.START, NODE_PARSE_JD);

        // Short-circuit to END if JD is too blank/vague and needs clarification (DOC-03)
        graph.addConditionalEdges(
                NODE_PARSE_JD,
                AsyncEdgeAction.edge_async(state ->
                        "CLARIFY_JD".equals(state.pendingUserAction().orElse("")) ? "end" : "proceed"
                ),
                Map.of(
                        "proceed", NODE_EXTRACT_REQUIREMENTS,
                        "end", StateGraph.END
                )
        );

        graph.addEdge(NODE_EXTRACT_REQUIREMENTS, NODE_SEARCH_RESUMES);
        graph.addEdge(NODE_SEARCH_RESUMES, NODE_RANK_CANDIDATES);
        graph.addEdge(NODE_RANK_CANDIDATES, NODE_GENERATE_REPORT);
        graph.addEdge(NODE_GENERATE_REPORT, NODE_HUMAN_FEEDBACK);

        // Conditional loop out of human_feedback: refine re-enters extract_requirements; otherwise stop cleanly
        graph.addConditionalEdges(
                NODE_HUMAN_FEEDBACK,
                AsyncEdgeAction.edge_async(state -> {
                    String action = state.pendingUserAction().orElse("AWAITING_FEEDBACK");
                    return "REFINING".equals(action) ? "refine" : "end";
                }),
                Map.of(
                        "refine", NODE_EXTRACT_REQUIREMENTS,
                        "end", StateGraph.END
                )
        );

        return graph.compile();
    }
}
