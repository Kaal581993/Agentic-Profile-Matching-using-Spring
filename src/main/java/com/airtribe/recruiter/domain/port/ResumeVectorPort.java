package com.airtribe.recruiter.domain.port;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.model.SearchHit;

import java.util.List;

public interface ResumeVectorPort {
    void indexChunks(List<ResumeChunk> chunks);

    List<SearchHit> semanticSearch(String query, int topK, double minYears);
}
