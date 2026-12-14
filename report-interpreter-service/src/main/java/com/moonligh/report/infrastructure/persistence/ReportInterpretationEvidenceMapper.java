package com.moonligh.report.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 解读依据的批量写入和查询。 */
@Mapper
public interface ReportInterpretationEvidenceMapper {

    /** 批量写入解读依据。 */
    int batchInsert(@Param("rows") List<ReportInterpretationEvidenceRow> rows);

    /** 按解读标识列出依据。 */
    List<ReportInterpretationEvidenceRow> listByInterpretation(@Param("interpretationId") String interpretationId);
}
