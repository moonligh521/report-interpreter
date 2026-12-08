# 报告解读

把体检单、化验单解析成指标，再按检索到的依据生成白话解读。危急值进通知 Outbox，脱敏结果进档案 Outbox。

本仓库是 [moonligh](https://moonligh.cn/) 的个人开源项目，采用 [Apache-2.0](LICENSE) 许可证。

## 三十秒看懂

1. 建单并上传报告（文本夹具、PDF、图片）。先做版面/文本抽取，质量门禁不通过就停，不假装解析成功。
2. 跑规则：身份、覆盖、参考区间、危急值。要命的指标进危急 Outbox；需要人工复核的也不硬编结论。
3. 异常指标做检索，再生成白话解读。改数、诊断口吻、无依据乱编会被 Guard 拦住。解读可走 SSE 逐段出来。
4. 解读完成后，脱敏结构化结果进档案 Outbox。危急与档案两路各自调度投递；影子模式打开时禁止 Http 真投递。

仓库里的样本是公开合成夹具。院方真实数据放到后续迭代再接入。

## 现在做到哪

**`V1.0.0` 已发布**（`master` 标签；全量 `mvn -B verify` **408** 测绿）。主链路可跑通：

- 解析：探针 / Native PDF / OCR 适配（Fake 默认，Http 可配）；页与文档质量门禁；解析 Manifest。
- 临床事实：人口学端口 + 版本化危急/参考目录；事实不全时规则 fail-closed。
- 解读：Fake 或 OpenAI 兼容 Http；Hybrid RAG；OutputGuard；追问与趋势 API。
- KB：DRAFT → PUBLISHED → RETIRED；撤回证据对外可见。
- 危急通道：Outbox 状态机、Fake/Http Sender、internal `dispatch-due` / compensate、已读确认。
- 档案通道：V2 消息、身份门禁不可 force 越过、Fake/Http Sender、internal `dispatch-due`。
- 运维：双路 `@Scheduled`、Micrometer 计数、终态 WARN、生产 DDL 对照清单。
- 影子门禁：`report.shadow.enabled` 禁 Http；公开夹具抽检与配置评审已归档。

账号与网关鉴权与系列仓协作；统一 `Result` / `ErrorCode` / 鉴权来自独立仓 `moonligh-platform`。本仓默认不写真实服务器口令。

## 系统里有谁

患者侧与内部运维都打本服务（或经网关转发）。身份、收款等仍在挂号系列服务里。

```mermaid
flowchart LR
  U[患者 / 调用方] --> G[网关]
  G --> R[报告解读<br/>解析 规则 解读 SSE]
  R --> DB[(MySQL<br/>report_interpreter)]
  R --> C[危急 Outbox<br/>Fake 或 Http]
  R --> A[档案 Outbox<br/>Fake 或 Http]
  R --> K[知识库 / 向量召回]
  R --> L[解读模型<br/>Fake 或 OpenAI 兼容]
  G --> I[身份等系列服务]
```

| 谁 | 干什么 | 端口 |
| --- | --- | --- |
| 网关 | 登录检查、限流、路由（挂号仓） | 8080 |
| 报告解读 | 建单、解析、规则、解读、SSE、双 Outbox | **18092** |
| 身份等 | 登录与就诊人引用（挂号仓） | 18082 |
| MySQL | 报告、指标、Outbox、KB、Manifest | 库名 `report_interpreter` |

账本在 MySQL。危急 Outbox 与档案 Outbox **分表、分状态机、分调度**。默认 Sender 是 Fake；生产 Http 按配置评审启用。

## 口述：从上传到解读

先记住：**解析不过门禁，就不跑规则、不编解读。** 危急通知和档案落库都走 Outbox，不是解析成功当场直连医院。

```mermaid
flowchart TD
  A[建单并上传报告] --> B[抽取文本或版面]
  B --> C{质量门禁}
  C -->|不通过| Z1[失败出口 不假装成功]
  C -->|通过| D[落指标与证据]
  D --> E[规则链<br/>身份 覆盖 参考 危急]
  E --> F{要命的指标?}
  F -->|有| G[写入危急 Outbox]
  F -->|无| H[继续]
  G --> H[触发解读]
  H --> I[检索依据 + 生成白话]
  I --> J{Guard 通过?}
  J -->|拦住| Z2[改数/越界/无依据 → 失败或重试]
  J -->|通过| K[SSE 或详情可读]
  K --> L[档案 Outbox 入队]
```

### 解析怎么走

整份报告单路抽取：文本层够用走 Native PDF；不够再走 OCR/外置抽取。页空、字太少、损坏文件会记 Manifest 并对外失败码，不会静默停在「已创建」。

### 规则与危急

人口学与危急表来自版本化目录。缺年龄/性别等必要条件时，相关规则不瞎判。命中危急写入通知 Outbox；投递失败可重试，用尽后升级人工（ESCALATED），可走补偿接口拉回。

### 解读与 Guard

异常指标先召回已发布知识片段，再生成建议；建议要能指回证据。模型可以 Fake，也可以接 OpenAI 兼容接口。**改检验数字、编诊断、无依据硬写结论**会被拦下。

### 档案怎么出去

解读完成后，脱敏结构化消息进档案 Outbox（schema V2）。身份不是 MATCHED、或规则阻断归档时，**不能**靠 force 补偿硬推成功。投递默认 Fake 落本仓记录；Http 打下游临床档案/HIS 适配。

## 口述：投递与影子

两路调度在进程内定时调 `dispatchDue`（也可走 internal API）。多实例允许重复捞单，靠 Outbox 幂等；生产建议单调度副本。

```mermaid
flowchart TD
  S[到期 Outbox] --> T{report.shadow.enabled?}
  T -->|true 且 adapter=http| U[启动失败<br/>禁止真投递]
  T -->|false 或 fake| V[Fake 落库 / Http 下游]
  V --> W[成功 或 重试 / 死信]
```

公开夹具的影子抽检与配置评审见：

- [放行结论 V1.0.0](docs/工程/影子运行/归档/V1.0.0-20261208/放行结论.md)
- [配置评审](docs/工程/影子运行/归档/V1.0.0-20261208/配置评审.md)

## 本地怎么跑

JDK 21，本机 MySQL 库 `report_interpreter`。密钥与真实地址写在不进 git 的 `config/application-local.yml`（或仓库旁同名文件）。提交进仓的配置只留本机占位。

```text
mvn -B verify
mvn -B -pl report-interpreter-service -am spring-boot:run
```

服务默认 **`18092`**。测试库用 H2 + `schema-test.sql`，随 `mvn test` / `verify` 拉起。

生产表结构对照：[生产DDL清单.md](docs/工程/生产DDL清单.md)。

## 仓库里有什么

```text
report-interpreter-api/       对外契约（DTO / 消息）
report-interpreter-service/   解析、规则、解读、Outbox、调度
docs/工程/                    分支、DDL、影子门禁与归档
docs/superpowers/specs/       最终架构方案（1.3 Final）
```

包名 `com.moonligh.report`。分层：`controller` / `service` / `domain` / `infrastructure`。SQL 只走 MyBatis XML；业务禁止用 Map 当契约。

要对照源码时，从这些地方看起：

- `ReportController` / `ReportParseService`：建单与解析
- `ReportRuleService` / 危急检测：规则与 Outbox 入队
- `ReportInterpretationService` / OutputGuard：解读与拦截
- `CriticalNotificationService` / `ArchiveOutboxService`：双路投递
- `CriticalOutboxScheduler` / `ArchiveOutboxScheduler`：定时派发
- `CriticalNotificationConfig` / `ArchiveConfig`：Fake·Http 与 shadow 闸

## 权威文档

- 完整方案：[AI报告解读企业级完整方案](docs/superpowers/specs/2026-11-18-AI报告解读企业级完整方案-design.md)
- 工程对齐：[企业规范对齐.md](docs/工程/企业规范对齐.md)、[分支与版本.md](docs/工程/分支与版本.md)
- 影子归档：[放行判定.md](docs/工程/影子运行/放行判定.md)、[归档/V1.0.0-20261208](docs/工程/影子运行/归档/V1.0.0-20261208/放行结论.md)

实现以代码为准。文档不构成医疗或法律意见。

## 还没接上的 / 后续迭代

- [x] 解析门禁、规则与危急、解读 Guard、KB 发布
- [x] 危急 / 档案 Fake·Http、调度、观测、DDL 清单
- [x] 影子门禁与公开夹具归档；标签 `V1.0.0`
- [ ] 院方真实/脱敏样本影子（有数据后再开运行编号）
- [ ] 真实短信 / 电话 / 院内 IM 多通道 fan-out
- [ ] SSE Redis 加速与多实例分布式锁
- [ ] HIS 全量对账、网关路由登记、压测与正式合规件

## 声明

本项目提供的是报告内容说明与健康信息整理，**不能替代**检验医师或临床医生的诊断、处置或报告审核。

## 系列仓库

- `moonligh-platform`：统一脚手架
- `registration-assistant`：导诊挂号助手
- `nutritionist`：问餐 / 菜品推荐
- `clinical-record`：病情主数据
- `report-interpreter`：本仓

## 参与贡献

贡献方式见 [CONTRIBUTING.md](CONTRIBUTING.md)，行为准则见 [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)。安全问题见 [SECURITY.md](SECURITY.md)，请不要把漏洞细节写进公开 Issue。

## 许可证

Copyright 2026 moonligh

本项目使用 Apache License 2.0，全文见 [LICENSE](LICENSE)。
