package com.moonligh.report.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.interpret.InterpretationStore;

/** 解读结果的持久化实现。 */
@Component
public class InterpretationStoreImpl implements InterpretationStore {

    private final ReportInterpretationMapper interpretations;
    private final ReportInterpretationBlockMapper blocks;
    private final ReportInterpretationEvidenceMapper evidence;

    public InterpretationStoreImpl(
            ReportInterpretationMapper interpretations,
            ReportInterpretationBlockMapper blocks,
            ReportInterpretationEvidenceMapper evidence) {
        this.interpretations = interpretations;
        this.blocks = blocks;
        this.evidence = evidence;
    }

    /** 保存解读、段落和依据。 */
    @Override
    public void save(
            ReportInterpretationRow row,
            List<ReportInterpretationBlockRow> blockRows,
            List<ReportInterpretationEvidenceRow> evidenceRows) {
        // 写入解读行
        interpretations.insert(row);
        // 有段落才批量写入
        if (!blockRows.isEmpty()) {
            // 批量插入解读段落
            blocks.batchInsert(blockRows);
        }
        // 有依据才批量写入
        if (!evidenceRows.isEmpty()) {
            // 批量插入解读依据
            evidence.batchInsert(evidenceRows);
        }
    }

    /** 按报告和幂等键查询解读。 */
    @Override
    public Optional<ReportInterpretationRow> findByIdempotency(String reportId, String idempotencyKey) {
        // 按报告和幂等键查询解读
        return Optional.ofNullable(interpretations.findByIdempotency(reportId, idempotencyKey));
    }

    /** 取该报告最新一条解读。 */
    @Override
    public Optional<ReportInterpretationRow> findLatest(String reportId) {
        // 取该报告最新一条解读
        return Optional.ofNullable(interpretations.findLatestByReport(reportId));
    }

    /** 按解读标识列出段落。 */
    @Override
    public List<ReportInterpretationBlockRow> listBlocks(String interpretationId) {
        // 按解读标识列出段落
        return blocks.listByInterpretation(interpretationId);
    }

    /** 按解读标识列出依据。 */
    @Override
    public List<ReportInterpretationEvidenceRow> listEvidence(String interpretationId) {
        // 按解读标识列出依据
        return evidence.listByInterpretation(interpretationId);
    }
}
