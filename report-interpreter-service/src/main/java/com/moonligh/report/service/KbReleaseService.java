package com.moonligh.report.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.req.KbPublishReq;
import com.moonligh.report.api.req.KbRetireReq;
import com.moonligh.report.api.res.KbReleaseRes;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.kb.KbReleaseStore;
import com.moonligh.report.infrastructure.persistence.KbDocumentRow;
import com.moonligh.report.infrastructure.persistence.KbReviewEventRow;

/**
 * KB 发布/撤回：DRAFT→PUBLISHED→RETIRED；写审计事件。
 */
@Service
public class KbReleaseService {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_RETIRED = "RETIRED";
    public static final String ACTION_PUBLISH = "PUBLISH";
    public static final String ACTION_RETIRE = "RETIRE";

    private final KbReleaseStore store;
    private final ReportProperties properties;

    public KbReleaseService(KbReleaseStore store, ReportProperties properties) {
        this.store = store;
        this.properties = properties;
    }

    @Transactional
    public KbReleaseRes publish(String docId, KbPublishReq req) {
        requireReview(req == null ? null : req.reviewedBy(), req == null ? null : req.reviewNote());
        KbDocumentRow doc = requireDoc(docId);
        if (STATUS_PUBLISHED.equals(doc.status())) {
            return new KbReleaseRes(docId, STATUS_PUBLISHED, STATUS_PUBLISHED, null, true);
        }
        if (properties.getKb().isRequireDraftBeforePublish() && !STATUS_DRAFT.equals(doc.status())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_INVALID_TRANSITION: only DRAFT can publish");
        }
        if (!STATUS_DRAFT.equals(doc.status()) && !STATUS_PUBLISHED.equals(doc.status())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_INVALID_TRANSITION: cannot publish from " + doc.status());
        }
        if (store.countChunks(docId) <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_NOT_READY: document has no chunks");
        }
        if (doc.effectiveFrom() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_NOT_READY: effectiveFrom required");
        }
        String eventId = newEventId();
        store.updateStatus(docId, STATUS_PUBLISHED);
        store.insertReviewEvent(new KbReviewEventRow(
                eventId, docId, ACTION_PUBLISH, doc.status(), STATUS_PUBLISHED,
                req.reviewedBy().strip(), req.reviewNote().strip(), null, null));
        return new KbReleaseRes(docId, doc.status(), STATUS_PUBLISHED, eventId, false);
    }

    @Transactional
    public KbReleaseRes retire(String docId, KbRetireReq req) {
        requireReview(req == null ? null : req.reviewedBy(), req == null ? null : req.reviewNote());
        KbDocumentRow doc = requireDoc(docId);
        if (STATUS_RETIRED.equals(doc.status())) {
            return new KbReleaseRes(docId, STATUS_RETIRED, STATUS_RETIRED, null, true);
        }
        if (!STATUS_PUBLISHED.equals(doc.status())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_INVALID_TRANSITION: only PUBLISHED can retire");
        }
        String eventId = newEventId();
        String reason = req.reason() == null || req.reason().isBlank() ? null : req.reason().strip();
        store.updateStatus(docId, STATUS_RETIRED);
        store.insertReviewEvent(new KbReviewEventRow(
                eventId, docId, ACTION_RETIRE, STATUS_PUBLISHED, STATUS_RETIRED,
                req.reviewedBy().strip(), req.reviewNote().strip(), reason, null));
        return new KbReleaseRes(docId, STATUS_PUBLISHED, STATUS_RETIRED, eventId, false);
    }

    @Transactional(readOnly = true)
    public List<KbReviewEventRow> listEvents(String docId) {
        requireDoc(docId);
        return store.listReviewEvents(docId);
    }

    private KbDocumentRow requireDoc(String docId) {
        if (!StringUtils.hasText(docId)) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "docId 不能为空");
        }
        return store.findDocument(docId.strip())
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "KB_DOC_NOT_FOUND"));
    }

    private static void requireReview(String reviewedBy, String reviewNote) {
        if (!StringUtils.hasText(reviewedBy)) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "reviewedBy 不能为空");
        }
        if (!StringUtils.hasText(reviewNote)) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "reviewNote 不能为空");
        }
    }

    private static String newEventId() {
        return "kbre_" + UUID.randomUUID().toString().replace("-", "");
    }
}
