package com.moonligh.report.domain.interpret;

import java.util.List;
import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.ReportInterpretationBlockRow;
import com.moonligh.report.infrastructure.persistence.ReportInterpretationEvidenceRow;
import com.moonligh.report.infrastructure.persistence.ReportInterpretationRow;

/**
 * 解读仓储端口。
 */
public interface InterpretationStore {

    /** 一次写入解读、块与依据快照（同事务）。 */
    void save(
            ReportInterpretationRow row,
            List<ReportInterpretationBlockRow> blocks,
            List<ReportInterpretationEvidenceRow> evidence);

    /** 按报告和幂等键查询解读。 */
    Optional<ReportInterpretationRow> findByIdempotency(String reportId, String idempotencyKey);

    /** 查询该报告最新一条解读。 */
    Optional<ReportInterpretationRow> findLatest(String reportId);

    /** 列出这次解读的块。 */
    List<ReportInterpretationBlockRow> listBlocks(String interpretationId);

    /** 列出这次解读的依据。 */
    List<ReportInterpretationEvidenceRow> listEvidence(String interpretationId);
}
