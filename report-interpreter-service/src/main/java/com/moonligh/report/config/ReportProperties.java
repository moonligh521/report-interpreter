package com.moonligh.report.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 报告解读业务配置根：report.*
 */
@ConfigurationProperties(prefix = "report")
public class ReportProperties {

    /** 服务对外说明，仅占位。 */
    private String displayName = "report-interpreter";

    /** 解析配置。 */
    private final Parse parse = new Parse();

    /** 危急配置。 */
    private final Critical critical = new Critical();

    /** 解读配置。 */
    private final Interpretation interpretation = new Interpretation();

    /** 档案配置。 */
    private final Archive archive = new Archive();

    /** 人口学配置。 */
    private final ClinicalFacts clinicalFacts = new ClinicalFacts();

    /** 知识库配置。 */
    private final Kb kb = new Kb();

    /** 调度配置。 */
    private final Ops ops = new Ops();

    /** 影子模式。 */
    private final Shadow shadow = new Shadow();

    /** 读取解读配置。 */
    public Interpretation getInterpretation() {
        return interpretation;
    }

    /** 读取档案配置。 */
    public Archive getArchive() {
        return archive;
    }

    /** 读取人口学配置。 */
    public ClinicalFacts getClinicalFacts() {
        return clinicalFacts;
    }

    /** 读取知识库配置。 */
    public Kb getKb() {
        return kb;
    }

    /** 读取调度配置。 */
    public Ops getOps() {
        return ops;
    }

    /** 读取影子模式。 */
    public Shadow getShadow() {
        return shadow;
    }

    /** 读取对外名称。 */
    public String getDisplayName() {
        return displayName;
    }

    /** 写入对外名称。 */
    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    /** 读取解析配置。 */
    public Parse getParse() {
        return parse;
    }

    /** 读取危急配置。 */
    public Critical getCritical() {
        return critical;
    }

    /** report.parse.*：上传与解析限制。 */
    public static class Parse {

        /** 单文件最大字节数，默认 20MB。 */
        private long maxFileBytes = 20L * 1024 * 1024;

        /** 是否允许 text/plain 与 .lab.txt 金标夹具；生产必须为 false。 */
        private boolean allowTextFixture = false;

        /** 文本层探针。 */
        private final Probe probe = new Probe();

        /** 抽取配置。 */
        private final Extraction extraction = new Extraction();

        /** 资源限额。 */
        private final Limits limits = new Limits();

        /** 读取单文件最大字节数。 */
        public long getMaxFileBytes() {
            return maxFileBytes;
        }

        /** 写入单文件最大字节数。 */
        public void setMaxFileBytes(long maxFileBytes) {
            this.maxFileBytes = maxFileBytes;
        }

        /** 读取是否允许文本夹具。 */
        public boolean isAllowTextFixture() {
            return allowTextFixture;
        }

        /** 写入是否允许文本夹具。 */
        public void setAllowTextFixture(boolean allowTextFixture) {
            this.allowTextFixture = allowTextFixture;
        }

        /** 读取文本层探针。 */
        public Probe getProbe() {
            return probe;
        }

        /** 读取抽取配置。 */
        public Extraction getExtraction() {
            return extraction;
        }

        /** 读取资源限额。 */
        public Limits getLimits() {
            return limits;
        }
    }

    /** report.parse.probe.*：文本层路由阈值。 */
    public static class Probe {

        /** 非空页比例下限。 */
        private double minNonEmptyPageRatio = 0.80;
        /** 可抽取字符比例下限。 */
        private double minExtractableCharRatio = 0.85;
        /** 每页最少字符数。 */
        private double minAverageCharsPerPage = 20.0;
        /** 总字符数下限。 */
        private int minTotalChars = 30;

        /** 读取非空页比例下限。 */
        public double getMinNonEmptyPageRatio() {
            return minNonEmptyPageRatio;
        }

        /** 写入非空页比例下限。 */
        public void setMinNonEmptyPageRatio(double minNonEmptyPageRatio) {
            this.minNonEmptyPageRatio = minNonEmptyPageRatio;
        }

        /** 读取可抽取字符比例下限。 */
        public double getMinExtractableCharRatio() {
            return minExtractableCharRatio;
        }

        /** 写入可抽取字符比例下限。 */
        public void setMinExtractableCharRatio(double minExtractableCharRatio) {
            this.minExtractableCharRatio = minExtractableCharRatio;
        }

        /** 读取每页最少字符数。 */
        public double getMinAverageCharsPerPage() {
            return minAverageCharsPerPage;
        }

        /** 写入每页最少字符数。 */
        public void setMinAverageCharsPerPage(double minAverageCharsPerPage) {
            this.minAverageCharsPerPage = minAverageCharsPerPage;
        }

        /** 读取总字符数下限。 */
        public int getMinTotalChars() {
            return minTotalChars;
        }

        /** 写入总字符数下限。 */
        public void setMinTotalChars(int minTotalChars) {
            this.minTotalChars = minTotalChars;
        }
    }

    /** report.parse.extraction.*：外置抽取适配。 */
    public static class Extraction {

        /** fake | http */
        private String mode = "fake";

        /** 下游地址。 */
        private String baseUrl = "http://127.0.0.1:18093";

        /** 连接超时，毫秒。 */
        private long connectTimeoutMs = 3_000;

        /** 读超时，毫秒。 */
        private long readTimeoutMs = 30_000;

        /** 请求最大字节数。 */
        private long maxRequestBytes = 20L * 1024 * 1024;

        /** 响应最大字节数。 */
        private long maxResponseBytes = 20L * 1024 * 1024;

        /** 读取抽取或发送模式。 */
        public String getMode() {
            return mode;
        }

        /** 写入抽取或发送模式。 */
        public void setMode(String mode) {
            this.mode = mode;
        }

        /** 读取下游地址。 */
        public String getBaseUrl() {
            return baseUrl;
        }

        /** 写入下游地址。 */
        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        /** 读取连接超时，毫秒。 */
        public long getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        /** 写入连接超时，毫秒。 */
        public void setConnectTimeoutMs(long connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        /** 读取读超时，毫秒。 */
        public long getReadTimeoutMs() {
            return readTimeoutMs;
        }

        /** 写入读超时，毫秒。 */
        public void setReadTimeoutMs(long readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }

        /** 读取请求最大字节数。 */
        public long getMaxRequestBytes() {
            return maxRequestBytes;
        }

        /** 写入请求最大字节数。 */
        public void setMaxRequestBytes(long maxRequestBytes) {
            this.maxRequestBytes = maxRequestBytes;
        }

        /** 读取响应最大字节数。 */
        public long getMaxResponseBytes() {
            return maxResponseBytes;
        }

        /** 写入响应最大字节数。 */
        public void setMaxResponseBytes(long maxResponseBytes) {
            this.maxResponseBytes = maxResponseBytes;
        }
    }

    /** report.parse.limits.*：页数/像素等资源限额。 */
    public static class Limits {

        /** PDF 最大页数。 */
        private int maxPdfPages = 50;

        /** 图片最大像素数。 */
        private int maxImagePixels = 40_000_000;

        /** 读取PDF 最大页数。 */
        public int getMaxPdfPages() {
            return maxPdfPages;
        }

        /** 写入PDF 最大页数。 */
        public void setMaxPdfPages(int maxPdfPages) {
            this.maxPdfPages = maxPdfPages;
        }

        /** 读取图片最大像素数。 */
        public int getMaxImagePixels() {
            return maxImagePixels;
        }

        /** 写入图片最大像素数。 */
        public void setMaxImagePixels(int maxImagePixels) {
            this.maxImagePixels = maxImagePixels;
        }
    }

    /** report.interpretation.*：解读与 KB 依赖策略。 */
    public static class Interpretation {

        /**
         * 知识库无可引用依据（为空或不可用）时是否允许降级解读（仅复述报告数据与规则判定）。
         * 为 false 时 fail-closed，返回 4104。
         */
        private boolean allowDegraded = true;

        /** 召回的结构化过滤所用专科（LAB_PANEL 对应）。 */
        private String labSpecialty = "LAB";

        /** Guard 对 RETRYABLE 的最大生成次数（含首次）。 */
        private int maxAttempts = 2;

        /** fake | http-openai */
        private String modelAdapter = "fake";

        /** 模型连接。 */
        private final Llm llm = new Llm();

        /** 读取是否允许降级解读。 */
        public boolean isAllowDegraded() {
            return allowDegraded;
        }

        /** 写入是否允许降级解读。 */
        public void setAllowDegraded(boolean allowDegraded) {
            this.allowDegraded = allowDegraded;
        }

        /** 读取检验专科。 */
        public String getLabSpecialty() {
            return labSpecialty;
        }

        /** 写入检验专科。 */
        public void setLabSpecialty(String labSpecialty) {
            this.labSpecialty = labSpecialty;
        }

        /** 读取最大尝试次数。 */
        public int getMaxAttempts() {
            return maxAttempts;
        }

        /** 写入最大尝试次数。 */
        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        /** 读取模型适配器。 */
        public String getModelAdapter() {
            return modelAdapter;
        }

        /** 写入模型适配器。 */
        public void setModelAdapter(String modelAdapter) {
            this.modelAdapter = modelAdapter;
        }

        /** 读取模型连接。 */
        public Llm getLlm() {
            return llm;
        }
    }

    /** report.interpretation.llm.*：OpenAI 兼容 chat completions。 */
    public static class Llm {

        /** 下游地址。 */
        private String baseUrl = "";

        /** 模型密钥。 */
        private String apiKey = "";

        /** 模型名。 */
        private String model = "gpt-4o-mini";

        /** 连接超时，毫秒。 */
        private long connectTimeoutMs = 2_000;

        /** 读超时，毫秒。 */
        private long readTimeoutMs = 30_000;

        /** 提示词版本。 */
        private String promptVersion = "prompt-v1";

        /** 最大生成词数。 */
        private int maxCompletionTokens = 2048;

        /** 读取下游地址。 */
        public String getBaseUrl() {
            return baseUrl;
        }

        /** 写入下游地址。 */
        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        /** 读取模型密钥。 */
        public String getApiKey() {
            return apiKey;
        }

        /** 写入模型密钥。 */
        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        /** 读取模型名。 */
        public String getModel() {
            return model;
        }

        /** 写入模型名。 */
        public void setModel(String model) {
            this.model = model;
        }

        /** 读取连接超时，毫秒。 */
        public long getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        /** 写入连接超时，毫秒。 */
        public void setConnectTimeoutMs(long connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        /** 读取读超时，毫秒。 */
        public long getReadTimeoutMs() {
            return readTimeoutMs;
        }

        /** 写入读超时，毫秒。 */
        public void setReadTimeoutMs(long readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }

        /** 读取提示词版本。 */
        public String getPromptVersion() {
            return promptVersion;
        }

        /** 写入提示词版本。 */
        public void setPromptVersion(String promptVersion) {
            this.promptVersion = promptVersion;
        }

        /** 读取最大生成词数。 */
        public int getMaxCompletionTokens() {
            return maxCompletionTokens;
        }

        /** 写入最大生成词数。 */
        public void setMaxCompletionTokens(int maxCompletionTokens) {
            this.maxCompletionTokens = maxCompletionTokens;
        }
    }

    /** report.archive.*：档案 Outbox（与危急通知 Outbox 分离）。 */
    public static class Archive {

        /** 单条档案最大投递次数，用尽后进入 DEAD，只能经补偿接口拉回。 */
        private int maxAttempts = 5;

        /** fake | http */
        private String senderAdapter = "fake";

        /** 下游 HTTP。 */
        private final Http http = new Http();

        /** 读取最大尝试次数。 */
        public int getMaxAttempts() {
            return maxAttempts;
        }

        /** 写入最大尝试次数。 */
        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        /** 读取发送适配器。 */
        public String getSenderAdapter() {
            return senderAdapter;
        }

        /** 写入发送适配器。 */
        public void setSenderAdapter(String senderAdapter) {
            this.senderAdapter = senderAdapter;
        }

        /** 读取下游 HTTP。 */
        public Http getHttp() {
            return http;
        }

        /** report.archive.http.*：Http Sender 下游。 */
        public static class Http {

            /** 下游地址。 */
            private String baseUrl = "";

            /** 连接超时，毫秒。 */
            private long connectTimeoutMs = 2_000;

            /** 读超时，毫秒。 */
            private long readTimeoutMs = 5_000;

            /** 读取下游地址。 */
            public String getBaseUrl() {
                return baseUrl;
            }

            /** 写入下游地址。 */
            public void setBaseUrl(String baseUrl) {
                this.baseUrl = baseUrl;
            }

            /** 读取连接超时，毫秒。 */
            public long getConnectTimeoutMs() {
                return connectTimeoutMs;
            }

            /** 写入连接超时，毫秒。 */
            public void setConnectTimeoutMs(long connectTimeoutMs) {
                this.connectTimeoutMs = connectTimeoutMs;
            }

            /** 读取读超时，毫秒。 */
            public long getReadTimeoutMs() {
                return readTimeoutMs;
            }

            /** 写入读超时，毫秒。 */
            public void setReadTimeoutMs(long readTimeoutMs) {
                this.readTimeoutMs = readTimeoutMs;
            }
        }
    }

    /** report.critical.*：危急通知。 */
    public static class Critical {

        /** 单条危急通知最大投递次数，超过后升级为 ESCALATED（人工）。 */
        private int maxNotifyAttempts = 5;

        /** 升级策略版本。 */
        private String escalationPolicyVersion = "ep-1";

        /** fake | http */
        private String senderAdapter = "fake";

        /** 下游 HTTP。 */
        private final Http http = new Http();

        /** 读取最大通知次数。 */
        public int getMaxNotifyAttempts() {
            return maxNotifyAttempts;
        }

        /** 写入最大通知次数。 */
        public void setMaxNotifyAttempts(int maxNotifyAttempts) {
            this.maxNotifyAttempts = maxNotifyAttempts;
        }

        /** 读取升级策略版本。 */
        public String getEscalationPolicyVersion() {
            return escalationPolicyVersion;
        }

        /** 写入升级策略版本。 */
        public void setEscalationPolicyVersion(String escalationPolicyVersion) {
            this.escalationPolicyVersion = escalationPolicyVersion;
        }

        /** 读取发送适配器。 */
        public String getSenderAdapter() {
            return senderAdapter;
        }

        /** 写入发送适配器。 */
        public void setSenderAdapter(String senderAdapter) {
            this.senderAdapter = senderAdapter;
        }

        /** 读取下游 HTTP。 */
        public Http getHttp() {
            return http;
        }

        /** report.critical.http.*：Http Sender 下游。 */
        public static class Http {

            /** 下游地址。 */
            private String baseUrl = "";

            /** 连接超时，毫秒。 */
            private long connectTimeoutMs = 2_000;

            /** 读超时，毫秒。 */
            private long readTimeoutMs = 5_000;

            /** 读取下游地址。 */
            public String getBaseUrl() {
                return baseUrl;
            }

            /** 写入下游地址。 */
            public void setBaseUrl(String baseUrl) {
                this.baseUrl = baseUrl;
            }

            /** 读取连接超时，毫秒。 */
            public long getConnectTimeoutMs() {
                return connectTimeoutMs;
            }

            /** 写入连接超时，毫秒。 */
            public void setConnectTimeoutMs(long connectTimeoutMs) {
                this.connectTimeoutMs = connectTimeoutMs;
            }

            /** 读取读超时，毫秒。 */
            public long getReadTimeoutMs() {
                return readTimeoutMs;
            }

            /** 写入读超时，毫秒。 */
            public void setReadTimeoutMs(long readTimeoutMs) {
                this.readTimeoutMs = readTimeoutMs;
            }
        }
    }

    /** report.clinical-facts.*：人口学与临床目录。 */
    public static class ClinicalFacts {

        /** fake | http-identity */
        private String patientFactsAdapter = "fake";

        /** 身份服务。 */
        private final Identity identity = new Identity();

        /** 目录。 */
        private final Catalog catalog = new Catalog();

        /** 读取人口学适配器。 */
        public String getPatientFactsAdapter() {
            return patientFactsAdapter;
        }

        /** 写入人口学适配器。 */
        public void setPatientFactsAdapter(String patientFactsAdapter) {
            this.patientFactsAdapter = patientFactsAdapter;
        }

        /** 读取身份服务。 */
        public Identity getIdentity() {
            return identity;
        }

        /** 读取目录。 */
        public Catalog getCatalog() {
            return catalog;
        }
    }

    /** report.clinical-facts.identity.* */
    public static class Identity {

        /** 下游地址。 */
        private String baseUrl = "";

        /** 连接超时，毫秒。 */
        private long connectTimeoutMs = 1_000;

        /** 读超时，毫秒。 */
        private long readTimeoutMs = 2_000;

        /** 读取下游地址。 */
        public String getBaseUrl() {
            return baseUrl;
        }

        /** 写入下游地址。 */
        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        /** 读取连接超时，毫秒。 */
        public long getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        /** 写入连接超时，毫秒。 */
        public void setConnectTimeoutMs(long connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        /** 读取读超时，毫秒。 */
        public long getReadTimeoutMs() {
            return readTimeoutMs;
        }

        /** 写入读超时，毫秒。 */
        public void setReadTimeoutMs(long readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }
    }

    /** report.clinical-facts.catalog.* */
    public static class Catalog {

        /** fake | classpath | db */
        private String adapter = "fake";

        /** 生效版本。 */
        private String activeVersion = "builtin";

        /** 读取适配器。 */
        public String getAdapter() {
            return adapter;
        }

        /** 写入适配器。 */
        public void setAdapter(String adapter) {
            this.adapter = adapter;
        }

        /** 读取生效版本。 */
        public String getActiveVersion() {
            return activeVersion;
        }

        /** 写入生效版本。 */
        public void setActiveVersion(String activeVersion) {
            this.activeVersion = activeVersion;
        }
    }

    /** report.kb.*：知识库发布治理。 */
    public static class Kb {

        /** 为 true 时仅允许 DRAFT→PUBLISHED；已是 PUBLISHED 仍可 no-op。 */
        private boolean requireDraftBeforePublish = true;

        /** 读取发布前是否必须草稿。 */
        public boolean isRequireDraftBeforePublish() {
            return requireDraftBeforePublish;
        }

        /** 写入发布前是否必须草稿。 */
        public void setRequireDraftBeforePublish(boolean requireDraftBeforePublish) {
            this.requireDraftBeforePublish = requireDraftBeforePublish;
        }
    }

    /** report.ops.*：进程内运维调度。 */
    public static class Ops {

        /** 危急派发。 */
        private final Dispatch criticalDispatch = new Dispatch();

        /** 档案派发。 */
        private final Dispatch archiveDispatch = new Dispatch();

        /** 读取危急派发。 */
        public Dispatch getCriticalDispatch() {
            return criticalDispatch;
        }

        /** 读取档案派发。 */
        public Dispatch getArchiveDispatch() {
            return archiveDispatch;
        }

        /** 一路定时派发。 */
        public static class Dispatch {

            /** 是否启用。 */
            private boolean enabled = false;

            /** 固定间隔，毫秒。 */
            private long fixedDelayMs = 30_000;

            /** 每批条数。 */
            private int limit = DispatchBatch.MAX;

            /** 读取是否启用。 */
            public boolean isEnabled() {
                return enabled;
            }

            /** 写入是否启用。 */
            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            /** 读取固定间隔，毫秒。 */
            public long getFixedDelayMs() {
                return fixedDelayMs;
            }

            /** 写入固定间隔，毫秒。 */
            public void setFixedDelayMs(long fixedDelayMs) {
                this.fixedDelayMs = fixedDelayMs;
            }

            /** 读取每批条数。 */
            public int getLimit() {
                return limit;
            }

            /** 写入每批条数。 */
            public void setLimit(int limit) {
                this.limit = limit;
            }
        }
    }

    /** report.shadow.*：影子运行。开启后禁止 critical/archive 使用 http Sender。 */
    public static class Shadow {

        /** 是否启用。 */
        private boolean enabled = false;

        /** 读取是否启用。 */
        public boolean isEnabled() {
            return enabled;
        }

        /** 写入是否启用。 */
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
