# 临床放行 · ops-hardening 设计

| 项 | 内容 |
| --- | --- |
| 状态 | **待你审阅终冻（方案 1 · 双 @Scheduled + 指标/日志 + DDL 清单）** |
| 评审 | 架构 / 配置·观测·DDL / 错误与验收分段确认 |
| 日期 | 2026-12-08 |
| 基线 | `feature-V1.0-20261120`（含 critical-channel / archive-his） |
| 版本线 | `feature-V1.0-20261120` |
| 任务分支 | `feature-V1.0-20261120-ops-hardening` |
| 上位方案 | `docs/superpowers/specs/2026-11-18-AI报告解读企业级完整方案-design.md` |
| 清单 | `docs/工程/V1.0后续步骤清单.md` M2 |
| 计划 | `docs/superpowers/plans/feature-V1.0-20261208-ops-hardening.md`（审阅后撰写） |

## 0. 企业级平衡原则

1. **复用既有投递**：定时只调危急/档案已有 `dispatchDue`；不改 Sender/状态机语义。  
2. **可关可配**：`report.ops.*.enabled`；test 默认关，避免污染单测。  
3. **多实例务实**：允许重复轮询，靠 Outbox 幂等；文档约定生产单调度副本。  
4. **不做一次做满**：分布式锁、死信查询 API、SSE Redis、完整工单。  
5. **ops-hardening ≠ 临床放行**。

---

## 1. 背景与目标

现状：双 Outbox 已有 internal `dispatch-due` / compensate / Fake·Http Sender；无人值守轮询、DEAD/ESCALATED 可观测性、生产 DDL 对照清单仍缺。

本分支目标：本仓 `@Scheduled` 轮询双路；Micrometer + WARN 钩子；生产 DDL 清单文档。

## 2. 范围

### 2.1 本分支做

- `@EnableScheduling` + 危急/档案两路独立调度器。  
- `report.ops.critical-dispatch` / `archive-dispatch`：`enabled`、`fixed-delay-ms`、`limit`。  
- 调度结果计数；DEAD / ESCALATED → WARN（无患者全文）。  
- `docs/工程/生产DDL清单.md`（对照 `schema-test.sql`）。  
- 验收 OH-1～OH-6 + `mvn verify` 绿。

### 2.2 本分支明确不做

| 项 | 处理 |
| --- | --- |
| DB/Redis 分布式锁 | **不做**（文档约定单副本） |
| DEAD/ESCALATED 列表 API | **不做** |
| SSE live tail / Redis | **不做** |
| Flyway 全量迁移工程化 | **不做**（仅清单；可注后续） |
| shadow-gate / 打 `V1.0.0` | **禁止** |

---

## 3. 架构

```
@Scheduled (critical, fixedDelay)
  → CriticalNotificationService.dispatchDue(now, limit)
  → 计数字段 / 若 ESCALATED → WARN

@Scheduled (archive, fixedDelay)
  → ArchiveOutboxService.dispatchDue(limit)
  → 计数 / 若 DEAD → WARN
```

- 不新增业务状态；不替代 internal HTTP `dispatch-due`（外部 cron 仍可用）。  
- 调度异常：本轮记 ERROR，不抛穿线程，下一 delay 继续。

---

## 4. 配置 / 观测 / DDL

### 4.1 `report.ops.*`

| Key | 默认 | 说明 |
| --- | --- | --- |
| `critical-dispatch.enabled` | prod/`application.yml`：`true`；`test`：`false` | |
| `critical-dispatch.fixed-delay-ms` | `30000` | 上次结束→下次 |
| `critical-dispatch.limit` | `50` | 夹紧 1..200 |
| `archive-dispatch.enabled` | 同上 | |
| `archive-dispatch.fixed-delay-ms` | `30000` | |
| `archive-dispatch.limit` | `50` | |

### 4.2 观测

- Micrometer counters（名称可定为 `report.outbox.dispatch`），tags：`channel=critical|archive`，`result=success|failed|dead|escalated|noop`（按实现可得字段归并）。  
- DEAD / ESCALATED：`WARN` 日志字段至少含 channel、outboxId、关联 id（eventId 或 reportId）、lastErrorCode。  
- 禁止日志输出 indicators / 解读正文 / 证件号。

### 4.3 DDL 清单

`docs/工程/生产DDL清单.md`：

- 列出 `schema-test.sql` 中全部业务表及用途一行说明。  
- 写明：生产须由部署方执行等价 DDL；本仓测试 schema 非迁移工具。  
- 可选：指出与 Flyway 的后续衔接，**本分支不落地**迁移目录。

---

## 5. 错误处理

| 场景 | 行为 |
| --- | --- |
| `enabled=false` | 不调度 |
| limit 越界 | **夹紧**到 1..200 |
| 单轮 `dispatchDue` 抛错 | ERROR 日志；吞掉；下一轮继续 |
| Sender/门禁失败 | 既有 Outbox 状态机处理；调度层不改写 |

---

## 6. 验收（OH）

| ID | 内容 |
| --- | --- |
| OH-1 | 危急调度 enabled 时 PENDING→ACCEPTED（Fake） |
| OH-2 | 档案调度 enabled 时 PENDING→SUCCESS（Fake） |
| OH-3 | test 默认 enabled=false 不自动派发 |
| OH-4 | DEAD/ESCALATED 有 WARN 和/或 counter |
| OH-5 | DDL 清单完整；既有回归不破 |
| OH-6 | `mvn -B verify` 全绿 |

---

## 7. 实施顺序

1. `ReportProperties.Ops` + test/`application` 默认  
2. 双 Scheduler + `@EnableScheduling`  
3. 指标与 WARN 钩子  
4. 生产 DDL 清单文档  
5. OH 测试 + verify + 合入  

---

## 8. 完成定义

- [ ] 本文终冻  
- [ ] 计划一致  
- [ ] OH-1～OH-6 + verify 绿  
- [ ] 合入版本线；不打 `V1.0.0`  

## 9. 后续

`shadow-gate`（放行门槛）→ 人工批准后才可评估 `V1.0.0` / 合 `master`
