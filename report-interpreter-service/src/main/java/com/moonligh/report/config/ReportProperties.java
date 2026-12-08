package com.moonligh.report.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 报告解读业务配置根：report.*
 */
@ConfigurationProperties(prefix = "report")
public class ReportProperties {

    /** 服务对外说明，仅占位。 */
    private String displayName = "report-interpreter";

    private final Parse parse = new Parse();

    private final Critical critical = new Critical();

    private final Interpretation interpretation = new Interpretation();

    private final Archive archive = new Archive();

    private final ClinicalFacts clinicalFacts = new ClinicalFacts();

    private final Kb kb = new Kb();

    private final Ops ops = new Ops();

    private final Shadow shadow = new Shadow();

    public Interpretation getInterpretation() {
        return interpretation;
    }

    public Archive getArchive() {
        return archive;
    }

    public ClinicalFacts getClinicalFacts() {
        return clinicalFacts;
    }

    public Kb getKb() {
        return kb;
    }

    public Ops getOps() {
        return ops;
    }

    public Shadow getShadow() {
        return shadow;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public Parse getParse() {
        return parse;
    }

    public Critical getCritical() {
        return critical;
    }

    /** report.parse.*：上传与解析限制。 */
    public static class Parse {

        /** 单文件最大字节数，默认 20MB。 */
        private long maxFileBytes = 20L * 1024 * 1024;

        /** 是否允许 text/plain 与 .lab.txt 金标夹具；生产必须为 false。 */
        private boolean allowTextFixture = false;

        private final Probe probe = new Probe();

        private final Extraction extraction = new Extraction();

        private final Limits limits = new Limits();

        public long getMaxFileBytes() {
            return maxFileBytes;
        }

        public void setMaxFileBytes(long maxFileBytes) {
            this.maxFileBytes = maxFileBytes;
        }

        public boolean isAllowTextFixture() {
            return allowTextFixture;
        }

        public void setAllowTextFixture(boolean allowTextFixture) {
            this.allowTextFixture = allowTextFixture;
        }

        public Probe getProbe() {
            return probe;
        }

        public Extraction getExtraction() {
            return extraction;
        }

        public Limits getLimits() {
            return limits;
        }
    }

    /** report.parse.probe.*：文本层路由阈值。 */
    public static class Probe {

        private double minNonEmptyPageRatio = 0.80;
        private double minExtractableCharRatio = 0.85;
        private double minAverageCharsPerPage = 20.0;
        private int minTotalChars = 30;

        public double getMinNonEmptyPageRatio() {
            return minNonEmptyPageRatio;
        }

        public void setMinNonEmptyPageRatio(double minNonEmptyPageRatio) {
            this.minNonEmptyPageRatio = minNonEmptyPageRatio;
        }

        public double getMinExtractableCharRatio() {
            return minExtractableCharRatio;
        }

        public void setMinExtractableCharRatio(double minExtractableCharRatio) {
            this.minExtractableCharRatio = minExtractableCharRatio;
        }

        public double getMinAverageCharsPerPage() {
            return minAverageCharsPerPage;
        }

        public void setMinAverageCharsPerPage(double minAverageCharsPerPage) {
            this.minAverageCharsPerPage = minAverageCharsPerPage;
        }

        public int getMinTotalChars() {
            return minTotalChars;
        }

        public void setMinTotalChars(int minTotalChars) {
            this.minTotalChars = minTotalChars;
        }
    }

    /** report.parse.extraction.*：外置抽取适配。 */
    public static class Extraction {

        /** fake | http */
        private String mode = "fake";

        private String baseUrl = "http://127.0.0.1:18093";

        private long connectTimeoutMs = 3_000;

        private long readTimeoutMs = 30_000;

        private long maxRequestBytes = 20L * 1024 * 1024;

        private long maxResponseBytes = 20L * 1024 * 1024;

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public long getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(long connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public long getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(long readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }

        public long getMaxRequestBytes() {
            return maxRequestBytes;
        }

        public void setMaxRequestBytes(long maxRequestBytes) {
            this.maxRequestBytes = maxRequestBytes;
        }

        public long getMaxResponseBytes() {
            return maxResponseBytes;
        }

        public void setMaxResponseBytes(long maxResponseBytes) {
            this.maxResponseBytes = maxResponseBytes;
        }
    }

    /** report.parse.limits.*：页数/像素等资源限额。 */
    public static class Limits {

        private int maxPdfPages = 50;

        private int maxImagePixels = 40_000_000;

        public int getMaxPdfPages() {
            return maxPdfPages;
        }

        public void setMaxPdfPages(int maxPdfPages) {
            this.maxPdfPages = maxPdfPages;
        }

        public int getMaxImagePixels() {
            return maxImagePixels;
        }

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

        private final Llm llm = new Llm();

        public boolean isAllowDegraded() {
            return allowDegraded;
        }

        public void setAllowDegraded(boolean allowDegraded) {
            this.allowDegraded = allowDegraded;
        }

        public String getLabSpecialty() {
            return labSpecialty;
        }

        public void setLabSpecialty(String labSpecialty) {
            this.labSpecialty = labSpecialty;
        }

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public String getModelAdapter() {
            return modelAdapter;
        }

        public void setModelAdapter(String modelAdapter) {
            this.modelAdapter = modelAdapter;
        }

        public Llm getLlm() {
            return llm;
        }
    }

    /** report.interpretation.llm.*：OpenAI 兼容 chat completions。 */
    public static class Llm {

        private String baseUrl = "";

        private String apiKey = "";

        private String model = "gpt-4o-mini";

        private long connectTimeoutMs = 2_000;

        private long readTimeoutMs = 30_000;

        private String promptVersion = "prompt-v1";

        private int maxCompletionTokens = 2048;

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public long getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(long connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public long getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(long readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }

        public String getPromptVersion() {
            return promptVersion;
        }

        public void setPromptVersion(String promptVersion) {
            this.promptVersion = promptVersion;
        }

        public int getMaxCompletionTokens() {
            return maxCompletionTokens;
        }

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

        private final Http http = new Http();

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public String getSenderAdapter() {
            return senderAdapter;
        }

        public void setSenderAdapter(String senderAdapter) {
            this.senderAdapter = senderAdapter;
        }

        public Http getHttp() {
            return http;
        }

        /** report.archive.http.*：Http Sender 下游。 */
        public static class Http {

            private String baseUrl = "";

            private long connectTimeoutMs = 2_000;

            private long readTimeoutMs = 5_000;

            public String getBaseUrl() {
                return baseUrl;
            }

            public void setBaseUrl(String baseUrl) {
                this.baseUrl = baseUrl;
            }

            public long getConnectTimeoutMs() {
                return connectTimeoutMs;
            }

            public void setConnectTimeoutMs(long connectTimeoutMs) {
                this.connectTimeoutMs = connectTimeoutMs;
            }

            public long getReadTimeoutMs() {
                return readTimeoutMs;
            }

            public void setReadTimeoutMs(long readTimeoutMs) {
                this.readTimeoutMs = readTimeoutMs;
            }
        }
    }

    /** report.critical.*：危急通知。 */
    public static class Critical {

        /** 单条危急通知最大投递次数，超过后升级为 ESCALATED（人工）。 */
        private int maxNotifyAttempts = 5;

        private String escalationPolicyVersion = "ep-1";

        /** fake | http */
        private String senderAdapter = "fake";

        private final Http http = new Http();

        public int getMaxNotifyAttempts() {
            return maxNotifyAttempts;
        }

        public void setMaxNotifyAttempts(int maxNotifyAttempts) {
            this.maxNotifyAttempts = maxNotifyAttempts;
        }

        public String getEscalationPolicyVersion() {
            return escalationPolicyVersion;
        }

        public void setEscalationPolicyVersion(String escalationPolicyVersion) {
            this.escalationPolicyVersion = escalationPolicyVersion;
        }

        public String getSenderAdapter() {
            return senderAdapter;
        }

        public void setSenderAdapter(String senderAdapter) {
            this.senderAdapter = senderAdapter;
        }

        public Http getHttp() {
            return http;
        }

        /** report.critical.http.*：Http Sender 下游。 */
        public static class Http {

            private String baseUrl = "";

            private long connectTimeoutMs = 2_000;

            private long readTimeoutMs = 5_000;

            public String getBaseUrl() {
                return baseUrl;
            }

            public void setBaseUrl(String baseUrl) {
                this.baseUrl = baseUrl;
            }

            public long getConnectTimeoutMs() {
                return connectTimeoutMs;
            }

            public void setConnectTimeoutMs(long connectTimeoutMs) {
                this.connectTimeoutMs = connectTimeoutMs;
            }

            public long getReadTimeoutMs() {
                return readTimeoutMs;
            }

            public void setReadTimeoutMs(long readTimeoutMs) {
                this.readTimeoutMs = readTimeoutMs;
            }
        }
    }

    /** report.clinical-facts.*：人口学与临床目录。 */
    public static class ClinicalFacts {

        /** fake | http-identity */
        private String patientFactsAdapter = "fake";

        private final Identity identity = new Identity();

        private final Catalog catalog = new Catalog();

        public String getPatientFactsAdapter() {
            return patientFactsAdapter;
        }

        public void setPatientFactsAdapter(String patientFactsAdapter) {
            this.patientFactsAdapter = patientFactsAdapter;
        }

        public Identity getIdentity() {
            return identity;
        }

        public Catalog getCatalog() {
            return catalog;
        }
    }

    /** report.clinical-facts.identity.* */
    public static class Identity {

        private String baseUrl = "";

        private long connectTimeoutMs = 1_000;

        private long readTimeoutMs = 2_000;

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public long getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(long connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public long getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(long readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }
    }

    /** report.clinical-facts.catalog.* */
    public static class Catalog {

        /** fake | classpath | db */
        private String adapter = "fake";

        private String activeVersion = "builtin-v1";

        public String getAdapter() {
            return adapter;
        }

        public void setAdapter(String adapter) {
            this.adapter = adapter;
        }

        public String getActiveVersion() {
            return activeVersion;
        }

        public void setActiveVersion(String activeVersion) {
            this.activeVersion = activeVersion;
        }
    }

    /** report.kb.*：知识库发布治理。 */
    public static class Kb {

        /** 为 true 时仅允许 DRAFT→PUBLISHED；已是 PUBLISHED 仍可 no-op。 */
        private boolean requireDraftBeforePublish = true;

        public boolean isRequireDraftBeforePublish() {
            return requireDraftBeforePublish;
        }

        public void setRequireDraftBeforePublish(boolean requireDraftBeforePublish) {
            this.requireDraftBeforePublish = requireDraftBeforePublish;
        }
    }

    /** report.ops.*：进程内运维调度。 */
    public static class Ops {

        private final Dispatch criticalDispatch = new Dispatch();

        private final Dispatch archiveDispatch = new Dispatch();

        public Dispatch getCriticalDispatch() {
            return criticalDispatch;
        }

        public Dispatch getArchiveDispatch() {
            return archiveDispatch;
        }

        public static class Dispatch {

            private boolean enabled = false;

            private long fixedDelayMs = 30_000;

            private int limit = 100;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public long getFixedDelayMs() {
                return fixedDelayMs;
            }

            public void setFixedDelayMs(long fixedDelayMs) {
                this.fixedDelayMs = fixedDelayMs;
            }

            public int getLimit() {
                return limit;
            }

            public void setLimit(int limit) {
                this.limit = limit;
            }
        }
    }

    /** report.shadow.*：影子运行。开启后禁止 critical/archive 使用 http Sender。 */
    public static class Shadow {

        private boolean enabled = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}