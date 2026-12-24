package com.airtribe.recruiter.service;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Warms the in-memory Lucene BM25 index (and repairs missing vector chunks) from persisted PostgreSQL
 * candidates whenever the application starts or DevTools reloads.
 */
@Component
public class ResumeIndexStartupRehydrator {

    private final ResumeIngestionService resumeIngestionService;

    public ResumeIndexStartupRehydrator(ResumeIngestionService resumeIngestionService) {
        this.resumeIngestionService = resumeIngestionService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        resumeIngestionService.rehydrateIndexes();
    }
}
