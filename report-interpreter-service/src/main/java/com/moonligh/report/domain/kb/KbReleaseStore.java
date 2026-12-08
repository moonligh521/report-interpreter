package com.moonligh.report.domain.kb;

import java.util.List;
import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.KbDocumentRow;
import com.moonligh.report.infrastructure.persistence.KbReviewEventRow;

/**
 * KB 发布/撤回读写端口。
 */
public interface KbReleaseStore {

    Optional<KbDocumentRow> findDocument(String docId);

    int countChunks(String docId);

    void updateStatus(String docId, String status);

    void insertReviewEvent(KbReviewEventRow event);

    List<KbReviewEventRow> listReviewEvents(String docId);

    /** 文档当前是否已 RETIRED（不存在视为未撤回）。 */
    boolean isRetired(String docId);
}
