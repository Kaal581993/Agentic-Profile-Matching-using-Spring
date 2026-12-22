package com.airtribe.recruiter.infrastructure.retrieval;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.domain.port.KeywordIndexPort;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.DoublePoint;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.queryparser.classic.ParseException;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.MatchAllDocsQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.SearcherManager;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class LuceneBm25Adapter implements KeywordIndexPort {

    private final Directory indexDirectory;
    private final IndexWriter indexWriter;
    private final SearcherManager searcherManager;
    private final StandardAnalyzer analyzer = new StandardAnalyzer();

    public LuceneBm25Adapter(
        @Value("${rag.bm25.k1:1.2}") float k1,
        @Value("${rag.bm25.b:0.75}") float b
    ) {
        try {
            this.indexDirectory = new ByteBuffersDirectory();
            IndexWriterConfig config = new IndexWriterConfig(analyzer);
            config.setSimilarity(new BM25Similarity(k1, b));
            this.indexWriter = new IndexWriter(indexDirectory, config);
            this.indexWriter.commit();
            this.searcherManager = new SearcherManager(indexWriter, null);
        } catch (IOException e) {
            throw new RuntimeException("Failed to initialize BM25 index", e);
        }
    }

    @Override
    public void indexChunk(ResumeChunk chunk) {
        if (chunk == null) {
            return;
        }

        try {
            Document doc = new Document();
            doc.add(new StringField("chunkId", chunk.chunkId(), Field.Store.YES));
            doc.add(new StringField("candidateId", chunk.candidateId(), Field.Store.YES));
            doc.add(new StringField("section", chunk.sectionName(), Field.Store.YES));
            doc.add(new DoublePoint("years", chunk.yearsOfExperience()));
            doc.add(new StoredField("years_stored", chunk.yearsOfExperience()));

            // Review Gap #1 fix: index every skill as its own StringField term (never comma-joined)
            if (chunk.normalizedSkills() != null) {
                for (String skill : chunk.normalizedSkills()) {
                    if (skill != null && !skill.isBlank()) {
                        doc.add(new StringField("skill", skill.trim().toLowerCase(Locale.ROOT), Field.Store.YES));
                    }
                }
            }

            doc.add(new TextField("chunkText", chunk.text(), Field.Store.YES));

            indexWriter.addDocument(doc);
            indexWriter.commit();
            this.searcherManager.maybeRefreshBlocking();
        } catch (IOException e) {
            throw new RuntimeException("Failed to index chunk: " + chunk.chunkId(), e);
        }
    }

    @Override
    public List<SearchHit> search(String query, int topK, double minYears, List<String> requiredSkills) {
        boolean hasText = query != null && !query.isBlank();
        boolean hasSkills = requiredSkills != null && requiredSkills.stream().anyMatch(s -> s != null && !s.isBlank());
        if ((!hasText && !hasSkills && minYears <= 0) || topK <= 0) {
            return List.of();
        }

        IndexSearcher searcher = null;
        try {
            searcher = searcherManager.acquire();

            BooleanQuery.Builder combined = new BooleanQuery.Builder();
            boolean hasClause = false;

            if (minYears > 0) {
                combined.add(
                    DoublePoint.newRangeQuery("years", minYears, Double.POSITIVE_INFINITY),
                    BooleanClause.Occur.MUST
                );
                hasClause = true;
            }

            if (hasSkills) {
                for (String skill : requiredSkills) {
                    if (skill != null && !skill.isBlank()) {
                        combined.add(
                            new TermQuery(new Term("skill", skill.trim().toLowerCase(Locale.ROOT))),
                            BooleanClause.Occur.MUST
                        );
                        hasClause = true;
                    }
                }
            }

            if (hasText) {
                String safeQuery = QueryParser.escape(query.trim());
                QueryParser parser = new QueryParser("chunkText", analyzer);
                Query textQuery = parser.parse(safeQuery);
                // If StandardAnalyzer stripped everything (e.g., pure symbols), fall back gracefully
                if (!(textQuery instanceof MatchAllDocsQuery) && !textQuery.toString().isBlank()) {
                    combined.add(textQuery, hasSkills ? BooleanClause.Occur.SHOULD : BooleanClause.Occur.MUST);
                    hasClause = true;
                }
            }

            if (!hasClause) {
                return List.of();
            }

            TopDocs topDocs = searcher.search(combined.build(), topK);

            List<SearchHit> hits = new ArrayList<>(topDocs.scoreDocs.length);
            for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
                Document doc = searcher.storedFields().document(scoreDoc.doc);
                hits.add(new SearchHit(
                    doc.get("candidateId"),
                    doc.get("chunkId"),
                    doc.get("chunkText"),
                    scoreDoc.score
                ));
            }

            return hits;
        } catch (ParseException | IOException e) {
            throw new RuntimeException("BM25 search failed for query: " + query, e);
        } finally {
            if (searcher != null) {
                try {
                    searcherManager.release(searcher);
                } catch (IOException e) {
                    throw new RuntimeException("Failed to release Lucene searcher", e);
                }
            }
        }
    }

    @Override
    public void removeCandidate(String candidateId) {
        try {
            indexWriter.deleteDocuments(new Term("candidateId", candidateId));
            indexWriter.commit();
            this.searcherManager.maybeRefreshBlocking();
        } catch (IOException e) {
            throw new RuntimeException("Failed to remove candidate: " + candidateId, e);
        }
    }
}
