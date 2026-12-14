package com.moonligh.report.service;

import java.util.List;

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
import com.moonligh.consult.framework.Ids;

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

    /** 把草稿发布成已发布。已发布则原样返回。 */
    @Transactional
    public KbReleaseRes publish(String docId, KbPublishReq req) {
        // 审核人和说明不能空
        requireReview(req == null ? null : req.reviewedBy(), req == null ? null : req.reviewNote());
        // 取出文档
        KbDocumentRow doc = requireDoc(docId);
        // 已经发布则原样返回
        if (STATUS_PUBLISHED.equals(doc.status())) {
            return new KbReleaseRes(docId, STATUS_PUBLISHED, STATUS_PUBLISHED, null, true);
        }
        // 要求必须从草稿发布
        if (properties.getKb().isRequireDraftBeforePublish() && !STATUS_DRAFT.equals(doc.status())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_INVALID_TRANSITION: only DRAFT can publish");
        }
        // 不是草稿也不是已发布则拒绝
        if (!STATUS_DRAFT.equals(doc.status()) && !STATUS_PUBLISHED.equals(doc.status())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_INVALID_TRANSITION: cannot publish from " + doc.status());
        }
        // 没有分片不能发布
        if (store.countChunks(docId) <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_NOT_READY: document has no chunks");
        }
        // 缺少生效时间不能发布
        if (doc.effectiveFrom() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_NOT_READY: effectiveFrom required");
        }
        // 生成审核事件编号
        String eventId = newEventId();
        // 仅当状态仍是读到的值时改为已发布
        if (!store.updateStatus(docId, doc.status(), STATUS_PUBLISHED)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "知识库状态已被其他实例更新");
        }
        // 写入发布审核事件
        store.insertReviewEvent(new KbReviewEventRow(
                eventId, docId, ACTION_PUBLISH, doc.status(), STATUS_PUBLISHED,
                req.reviewedBy().strip(), req.reviewNote().strip(), null, null));
        // 返回发布前后状态
        return new KbReleaseRes(docId, doc.status(), STATUS_PUBLISHED, eventId, false);
    }

    /** 把已发布撤回。已撤回则原样返回。 */
    @Transactional
    public KbReleaseRes retire(String docId, KbRetireReq req) {
        // 审核人和说明不能空
        requireReview(req == null ? null : req.reviewedBy(), req == null ? null : req.reviewNote());
        // 取出文档
        KbDocumentRow doc = requireDoc(docId);
        // 已经撤回则原样返回
        if (STATUS_RETIRED.equals(doc.status())) {
            return new KbReleaseRes(docId, STATUS_RETIRED, STATUS_RETIRED, null, true);
        }
        // 只有已发布才能撤回
        if (!STATUS_PUBLISHED.equals(doc.status())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB_INVALID_TRANSITION: only PUBLISHED can retire");
        }
        // 生成审核事件编号
        String eventId = newEventId();
        // 撤回原因去空白，没有则空
        String reason = req.reason() == null || req.reason().isBlank() ? null : req.reason().strip();
        // 仅当状态仍是已发布时改为已撤回
        if (!store.updateStatus(docId, doc.status(), STATUS_RETIRED)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "知识库状态已被其他实例更新");
        }
        // 写入撤回审核事件
        store.insertReviewEvent(new KbReviewEventRow(
                eventId, docId, ACTION_RETIRE, STATUS_PUBLISHED, STATUS_RETIRED,
                req.reviewedBy().strip(), req.reviewNote().strip(), reason, null));
        // 返回撤回前后状态
        return new KbReleaseRes(docId, STATUS_PUBLISHED, STATUS_RETIRED, eventId, false);
    }

    /** 列出一篇文档的审核事件。 */
    @Transactional(readOnly = true)
    public List<KbReviewEventRow> listEvents(String docId) {
        // 文档必须存在
        requireDoc(docId);
        // 返回审核事件
        return store.listReviewEvents(docId);
    }

    /** 按编号取文档，没有则拒绝。 */
    private KbDocumentRow requireDoc(String docId) {
        // 文档编号不能空
        if (!StringUtils.hasText(docId)) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "docId 不能为空");
        }
        // 查文档，没有则拒绝
        return store.findDocument(docId.strip())
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "KB_DOC_NOT_FOUND"));
    }

    /** 审核人和说明都不能空。 */
    private static void requireReview(String reviewedBy, String reviewNote) {
        // 审核人不能空
        if (!StringUtils.hasText(reviewedBy)) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "reviewedBy 不能为空");
        }
        // 审核说明不能空
        if (!StringUtils.hasText(reviewNote)) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "reviewNote 不能为空");
        }
    }

    /** 生成审核事件编号。 */
    private static String newEventId() {
        // 加审核事件前缀
        return "kbre_" + Ids.newCompact();
    }
}
