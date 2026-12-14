package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 知识库文档的写入和状态更新。 */
@Mapper
public interface ReportKbDocumentMapper {

    /** 写入一条知识库文档。 */
    int insert(KbDocumentRow row);

    /** 仅当状态仍是读到的值时更新整行。 */
    int update(@Param("row") KbDocumentRow row, @Param("expectedStatus") String expectedStatus);

    /** 按文档标识查询。 */
    KbDocumentRow findById(@Param("docId") String docId);

    /** 仅当状态仍是读到的值时更新。 */
    int updateStatus(
            @Param("docId") String docId,
            @Param("expectedStatus") String expectedStatus,
            @Param("status") String status);

    /** 当前生效的 PUBLISHED 文档的最大 kb_version；无则 null。 */
    String maxPublishedKbVersion(@Param("now") Instant now);

    /** 统计全部文档数。 */
    int countAll();
}
