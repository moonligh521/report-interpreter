package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.kb.KbChunkStore;
import com.moonligh.report.domain.kb.KbDocumentStore;
import com.moonligh.report.domain.kb.KbReleaseStore;
import com.moonligh.report.domain.kb.KnowledgeChunk;

@Component
public class KbStoreImpl implements KbChunkStore, KbDocumentStore, KbReleaseStore {

    private final ReportKbDocumentMapper documents;
    private final ReportKbChunkMapper chunks;
    private final ReportKbReviewEventMapper reviews;

    public KbStoreImpl(
            ReportKbDocumentMapper documents,
            ReportKbChunkMapper chunks,
            ReportKbReviewEventMapper reviews) {
        this.documents = documents;
        this.chunks = chunks;
        this.reviews = reviews;
    }

    @Override
    public List<KnowledgeChunk> listPublished(Instant now, String indicatorCode, String specialty) {
        return chunks.listPublishedChunks(now, indicatorCode, specialty).stream()
                .map(r -> new KnowledgeChunk(
                        r.chunkId(), r.docId(), r.title(), r.content(), r.indicatorCode(),
                        r.specialty(), r.url(), r.kbVersion(), r.authorityLevel()))
                .toList();
    }

    @Override
    public Optional<String> currentKbVersion(Instant now) {
        return Optional.ofNullable(documents.maxPublishedKbVersion(now));
    }

    @Override
    public void upsertDocument(KbDocumentRow document, List<KbChunkRow> rows) {
        if (documents.update(document) == 0) {
            documents.insert(document);
        }
        chunks.deleteByDoc(document.docId());
        for (KbChunkRow row : rows) {
            chunks.insert(row);
        }
    }

    @Override
    public Optional<KbDocumentRow> findDocument(String docId) {
        return Optional.ofNullable(documents.findById(docId));
    }

    @Override
    public int countChunks(String docId) {
        return chunks.countByDoc(docId);
    }

    @Override
    public void updateStatus(String docId, String status) {
        documents.updateStatus(docId, status);
    }

    @Override
    public void insertReviewEvent(KbReviewEventRow event) {
        reviews.insert(event);
    }

    @Override
    public List<KbReviewEventRow> listReviewEvents(String docId) {
        return reviews.listByDoc(docId);
    }

    @Override
    public boolean isRetired(String docId) {
        KbDocumentRow doc = documents.findById(docId);
        return doc != null && "RETIRED".equals(doc.status());
    }
}
