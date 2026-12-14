package com.moonligh.report.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 知识库复核事件的写入和查询。 */
@Mapper
public interface ReportKbReviewEventMapper {

    /** 写入一条复核事件。 */
    int insert(KbReviewEventRow row);

    /** 按文档标识列出复核事件。 */
    List<KbReviewEventRow> listByDoc(@Param("docId") String docId);
}
