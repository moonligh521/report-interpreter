package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.domain.kb.KbChunkStore;
import com.moonligh.report.domain.kb.KbDocumentStore;
import com.moonligh.report.domain.kb.KbReleaseStore;
import com.moonligh.report.domain.kb.KnowledgeChunk;

/** 知识库文档、分片和发布记录的持久化实现。 */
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

    /** 列出当前已发布的知识分片。 */
    @Override
    public List<KnowledgeChunk> listPublished(Instant now, String indicatorCode, String specialty) {
        // 查询已发布分片并转成领域对象
        return chunks.listPublishedChunks(now, indicatorCode, specialty).stream()
                .map(r -> new KnowledgeChunk(
                        r.chunkId(), r.docId(), r.title(), r.content(), r.indicatorCode(),
                        r.specialty(), r.url(), r.kbVersion(), r.authorityLevel()))
                .toList();
    }

    /** 取当前生效的知识库版本。 */
    @Override
    public Optional<String> currentKbVersion(Instant now) {
        // 查询当前生效的知识库版本
        return Optional.ofNullable(documents.maxPublishedKbVersion(now));
    }

    /** 写入或更新文档并替换分片。状态被别人改过就拒绝。 */
    @Override
    public void upsertDocument(KbDocumentRow document, List<KbChunkRow> rows) {
        // 先看库里现在的状态
        KbDocumentRow existing = documents.findById(document.docId());
        // 没有就插入，撞上已有行再按读到的状态更新
        if (existing == null) {
            // 插入知识库文档
            try {
                documents.insert(document);
            } catch (DuplicateKeyException ex) {
                // 别的实例刚插入，读回那一行
                existing = documents.findById(document.docId());
                // 仍然没有就按插入失败抛出
                if (existing == null) {
                    throw ex;
                }
                // 按读到的状态覆盖
                writeExisting(document, existing.status(), rows);
                return;
            }
            // 替换分片
            replaceChunks(document.docId(), rows);
            return;
        }
        // 按读到的状态覆盖
        writeExisting(document, existing.status(), rows);
    }

    /** 仅当状态没被改掉时写回文档并替换分片。 */
    private void writeExisting(KbDocumentRow document, String expectedStatus, List<KbChunkRow> rows) {
        // 状态对不上就拒绝，避免把已发布写回草稿
        if (documents.update(document, expectedStatus) == 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "知识库状态已被其他实例更新");
        }
        // 替换分片
        replaceChunks(document.docId(), rows);
    }

    /** 删掉旧分片再写入新分片。 */
    private void replaceChunks(String docId, List<KbChunkRow> rows) {
        // 删掉该文档的旧分片
        chunks.deleteByDoc(docId);
        // 逐条写入新分片
        for (KbChunkRow row : rows) {
            // 插入一条知识库分片
            chunks.insert(row);
        }
    }

    /** 按文档标识查询知识库文档。 */
    @Override
    public Optional<KbDocumentRow> findDocument(String docId) {
        // 按文档标识查询
        return Optional.ofNullable(documents.findById(docId));
    }

    /** 统计该文档的分片数。 */
    @Override
    public int countChunks(String docId) {
        // 统计该文档的分片数
        return chunks.countByDoc(docId);
    }

    /** 仅当状态仍是读到的值时更新。 */
    @Override
    public boolean updateStatus(String docId, String expectedStatus, String status) {
        // 条件更新，0 行表示别的实例已经改过
        return documents.updateStatus(docId, expectedStatus, status) == 1;
    }

    /** 写入一条复核事件。 */
    @Override
    public void insertReviewEvent(KbReviewEventRow event) {
        // 插入复核事件
        reviews.insert(event);
    }

    /** 按文档标识列出复核事件。 */
    @Override
    public List<KbReviewEventRow> listReviewEvents(String docId) {
        // 按文档标识列出复核事件
        return reviews.listByDoc(docId);
    }

    /** 判断文档是否已撤回。 */
    @Override
    public boolean isRetired(String docId) {
        // 按文档标识查询状态
        KbDocumentRow doc = documents.findById(docId);
        return doc != null && "RETIRED".equals(doc.status());
    }
}
