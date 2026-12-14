package com.moonligh.report.domain.kb;

import java.util.List;
import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.KbDocumentRow;
import com.moonligh.report.infrastructure.persistence.KbReviewEventRow;

/**
 * KB 发布/撤回读写端口。
 */
public interface KbReleaseStore {

    /** 按文档标识读取知识库文档。 */
    Optional<KbDocumentRow> findDocument(String docId);

    /** 统计文档下的分片数。 */
    int countChunks(String docId);

    /** 仅当状态仍是读到的值时更新。更新到 1 行返回 true。 */
    boolean updateStatus(String docId, String expectedStatus, String status);

    /** 写入一条审核事件。 */
    void insertReviewEvent(KbReviewEventRow event);

    /** 列出文档的审核事件。 */
    List<KbReviewEventRow> listReviewEvents(String docId);

    /** 文档当前是否已 RETIRED（不存在视为未撤回）。 */
    boolean isRetired(String docId);
}
