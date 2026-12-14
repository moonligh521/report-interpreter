package com.moonligh.report.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.req.KbReseedReq;
import com.moonligh.report.api.res.KbReseedRes;
import com.moonligh.report.domain.interpret.InterpretationVersions;
import com.moonligh.report.domain.kb.KbDocumentStore;
import com.moonligh.report.domain.kb.KbFixtureDocument;
import com.moonligh.report.infrastructure.persistence.KbChunkRow;
import com.moonligh.report.infrastructure.persistence.KbDocumentRow;

/**
 * 内部 KB 重建：把 classpath:kb/** 夹具幂等 upsert 进 report_kb_document / report_kb_chunk。
 * 只允许 classpath 来源（禁止 file: / http: / 路径穿越）；dryRun 只校验与计数，不写库。
 */
@Service
public class KbAdminService {

    public static final String DEFAULT_SOURCE = "classpath:kb/lab-min";

    private static final Pattern SAFE_SOURCE = Pattern.compile("classpath:kb(/[A-Za-z0-9_\\-]+)+");
    private static final Set<String> STATUSES = Set.of("DRAFT", "PUBLISHED", "RETIRED");
    private static final int MAX_CONTENT = 2000;

    private final KbDocumentStore store;
    private final ObjectMapper json = new ObjectMapper();
    private final PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();

    public KbAdminService(KbDocumentStore store) {
        this.store = store;
    }

    /** 把夹具灌进知识库。试跑只计数不写库。 */
    @Transactional
    public KbReseedRes reseed(KbReseedReq req) {
        // 没传来源就用默认目录
        String source = req == null || !StringUtils.hasText(req.source()) ? DEFAULT_SOURCE : req.source().strip();
        // 是否只试跑
        boolean dryRun = req != null && req.dryRunEnabled();
        // 来源必须是 classpath 下的安全目录
        if (!SAFE_SOURCE.matcher(source).matches()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "source 仅支持 classpath:kb/ 下的目录");
        }
        // 读出夹具文档
        List<KbFixtureDocument> docs = load(source);
        // 没有可加载的文档
        if (docs.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "source 下没有可加载的 KB 文档");
        }
        // 累计分片数
        int chunkCount = 0;
        // 准备文档行
        List<KbDocumentRow> docRows = new ArrayList<>();
        // 准备分片行
        List<List<KbChunkRow>> chunkRows = new ArrayList<>();
        // 逐篇转成入库行
        for (KbFixtureDocument d : docs) {
            // 转文档
            KbDocumentRow doc = toDocument(d);
            // 转分片
            List<KbChunkRow> chunks = toChunks(d);
            // 收进文档
            docRows.add(doc);
            // 收进分片
            chunkRows.add(chunks);
            // 加上这篇的分片数
            chunkCount += chunks.size();
        }
        // 非试跑才写入
        if (!dryRun) {
            // 按篇覆盖写入
            for (int i = 0; i < docRows.size(); i++) {
                // 写入文档和分片
                store.upsertDocument(docRows.get(i), chunkRows.get(i));
            }
        }
        // 已发布文档里取最大知识版本
        String kbVersion = docRows.stream()
                .filter(d -> "PUBLISHED".equals(d.status()))
                .map(KbDocumentRow::kbVersion)
                .max(Comparator.naturalOrder())
                .orElse(InterpretationVersions.KB_EMPTY);
        // 返回篇数、分片数和版本
        return new KbReseedRes(docRows.size(), chunkCount, kbVersion);
    }

    // ---- 内部 ----

    /** 从 classpath 目录读出夹具文档。 */
    private List<KbFixtureDocument> load(String source) {
        Resource[] resources;
        // 列出目录下的 JSON
        try {
            resources = resolver.getResources(source + "/*.json");
        } catch (IOException e) {
            // 目录读失败
            throw new BusinessException(ErrorCode.PARAM_INVALID, "无法读取 KB 夹具目录");
        }
        // 按文件名排序
        Arrays.sort(resources, Comparator.comparing(r -> String.valueOf(r.getFilename())));
        // 收集读到的文档
        List<KbFixtureDocument> out = new ArrayList<>();
        // 逐个读成文档
        for (Resource r : resources) {
            // 反序列化一篇
            try (InputStream in = r.getInputStream()) {
                out.add(json.readValue(in, KbFixtureDocument.class));
            } catch (IOException e) {
                // 格式不合法
                throw new BusinessException(ErrorCode.PARAM_INVALID, "KB 夹具格式不合法：" + r.getFilename());
            }
        }
        // 返回读到的文档
        return out;
    }

    /** 夹具转成知识文档行。 */
    private static KbDocumentRow toDocument(KbFixtureDocument d) {
        // 文档编号不能空
        require(d.docId(), "docId");
        // 标题不能空
        require(d.title(), "title");
        // 知识版本不能空
        require(d.kbVersion(), "kbVersion");
        // 权威级别不能空
        require(d.authorityLevel(), "authorityLevel");
        // 状态必须是草稿、已发布或已撤回
        if (d.status() == null || !STATUSES.contains(d.status())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB 文档 status 不合法：" + d.docId());
        }
        // 解析生效开始时间
        Instant from = instant(d.effectiveFrom(), d.docId());
        // 生效开始时间不能空
        if (from == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB 文档缺少 effectiveFrom：" + d.docId());
        }
        // 组装文档行
        return new KbDocumentRow(
                d.docId(), d.title(), d.kbVersion(), d.status(), d.authorityLevel(), d.url(),
                from, instant(d.effectiveTo(), d.docId()), null, null);
    }

    /** 夹具分片转成入库行。 */
    private static List<KbChunkRow> toChunks(KbFixtureDocument d) {
        // 没有分片
        if (d.chunks() == null || d.chunks().isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB 文档没有分片：" + d.docId());
        }
        // 收集分片行
        List<KbChunkRow> rows = new ArrayList<>();
        // 逐片校验并组装
        for (KbFixtureDocument.KbFixtureChunk c : d.chunks()) {
            // 分片编号不能空
            require(c.chunkId(), "chunkId");
            // 分片正文不能空
            require(c.content(), "content");
            // 正文超过 2000 字
            if (c.content().length() > MAX_CONTENT) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "KB 分片过长：" + c.chunkId());
            }
            // 加入分片行
            rows.add(new KbChunkRow(
                    c.chunkId(), d.docId(), c.content(), d.title(), c.indicatorCode(), c.specialty(),
                    d.url(), null, null));
        }
        // 返回全部分片
        return rows;
    }

    /** 把文本解析成时间。空白则空。 */
    private static Instant instant(String text, String docId) {
        // 空白则空
        if (!StringUtils.hasText(text)) {
            return null;
        }
        // 按 ISO-8601 解析
        try {
            return Instant.parse(text.strip());
        } catch (DateTimeParseException e) {
            // 格式不合法
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB 文档时间格式不合法：" + docId);
        }
    }

    /** 字段不能空白。 */
    private static void require(String v, String field) {
        // 空白则拒绝
        if (!StringUtils.hasText(v)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "KB 夹具缺少字段 " + field);
        }
    }
}
