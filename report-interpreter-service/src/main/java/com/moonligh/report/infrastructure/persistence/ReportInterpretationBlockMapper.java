package com.moonligh.report.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 解读段落的批量写入和查询。 */
@Mapper
public interface ReportInterpretationBlockMapper {

    /** 批量写入解读段落。 */
    int batchInsert(@Param("rows") List<ReportInterpretationBlockRow> rows);

    /** 按解读标识列出段落。 */
    List<ReportInterpretationBlockRow> listByInterpretation(@Param("interpretationId") String interpretationId);
}
