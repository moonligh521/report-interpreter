# 生产 DDL 清单

本文以测试环境基线 [`schema-test.sql`](../../report-interpreter-service/src/test/resources/schema-test.sql) 为对照，列出生产部署必须提供的等价表结构。

> 生产环境由部署流程在本仓之外执行与 `schema-test.sql` 等价的 DDL；本仓没有 Flyway 目录，也不在应用启动时承担生产建表或迁移。

## 表清单

| 表名 | 职责 |
| --- | --- |
| `report_job` | 保存报告处理任务、患者归属、幂等键及任务状态。 |
| `report_parse_result` | 保存报告各解析版本的结构化结果、置信度与激活状态。 |
| `report_indicator` | 保存解析出的指标原值、标准化值、参考区间及各阶段置信度。 |
| `report_source_evidence` | 保存指标对应的原文、页码及版面区域证据。 |
| `report_rule_execution` | 记录参考区间、危急值与适用性规则的逐次执行结果和上下文。 |
| `report_critical_event` | 保存危急值检测事件、级别、状态及幂等信息。 |
| `report_critical_notification_outbox` | 保存危急通知投递任务、重试、送达、确认与升级策略状态。 |
| `report_question` | 保存针对报告的问答请求、关注指标及响应结果。 |
| `report_correction` | 保存人工纠正补丁、审核人及新旧解析版本关系。 |
| `report_review_task` | 保存需人工复核的任务、原因、优先级及处理状态。 |
| `report_rule_summary` | 汇总报告规则判定、身份与覆盖状态以及归档门禁结论。 |
| `report_kb_document` | 保存知识库文档元数据、版本、权威等级及生效区间。 |
| `report_kb_chunk` | 保存知识库文档切片及其指标、专科和来源信息。 |
| `report_kb_review_event` | 记录知识库文档发布、退役等审核状态变更。 |
| `report_interpretation` | 保存报告解读主记录及所用知识、规则、提示和解析版本。 |
| `report_interpretation_block` | 保存解读内容块、声明类型、证据引用及校验状态。 |
| `report_interpretation_evidence` | 保存解读引用的知识文档证据、摘要和链接。 |
| `report_event` | 保存报告任务的有序领域事件及事件载荷。 |
| `report_archive_outbox` | 保存档案下游投递任务、载荷、状态和重试信息。 |
| `report_archive_record` | 保存已归档事件与报告、解读、患者及指标数量的对账记录。 |
| `report_parse_manifest` | 保存解析引擎清单、页级质量统计、产物引用及失败明细。 |

生产 DDL 变更时，应同步核对本清单与 `schema-test.sql`，确保表、约束和字段语义保持等价。
