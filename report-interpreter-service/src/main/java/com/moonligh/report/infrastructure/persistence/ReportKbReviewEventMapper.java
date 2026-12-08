package com.moonligh.report.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ReportKbReviewEventMapper {

    int insert(KbReviewEventRow row);

    List<KbReviewEventRow> listByDoc(@Param("docId") String docId);
}
