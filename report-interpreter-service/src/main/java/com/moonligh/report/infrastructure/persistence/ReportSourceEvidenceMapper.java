package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 指标原文证据的写入和查询。 */
@Mapper
public interface ReportSourceEvidenceMapper {

    /** 写入一条原文证据。 */
    int insert(ReportSourceEvidenceRow row);

    /** 按指标标识查询原文证据。 */
    ReportSourceEvidenceRow findByIndicator(@Param("indicatorId") String indicatorId);
}