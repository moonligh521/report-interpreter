package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 按患者查询趋势点。 */
@Mapper
public interface ReportTrendMapper {

    /** 按账号、患者和指标查询趋势点。 */
    List<TrendPointRow> listTrendPoints(
            @Param("accountId") String accountId,
            @Param("patientId") String patientId,
            @Param("canonicalCode") String canonicalCode,
            @Param("specimenType") String specimenType,
            @Param("from") Instant from,
            @Param("to") Instant to);
}
