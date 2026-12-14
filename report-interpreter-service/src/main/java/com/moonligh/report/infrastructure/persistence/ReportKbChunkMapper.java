package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 知识库分片的写入和检索。 */
@Mapper
public interface ReportKbChunkMapper {

    /** 写入一条知识库分片。 */
    int insert(KbChunkRow row);

    /** 删除该文档的全部分片。 */
    int deleteByDoc(@Param("docId") String docId);

    /** 统计该文档的分片数。 */
    int countByDoc(@Param("docId") String docId);

    /** 仅返回 PUBLISHED 且在生效期内的文档分片；indicatorCode / specialty 非空时下推为结构化过滤。 */
    List<KbChunkRow> listPublishedChunks(
            @Param("now") Instant now,
            @Param("indicatorCode") String indicatorCode,
            @Param("specialty") String specialty);
}
