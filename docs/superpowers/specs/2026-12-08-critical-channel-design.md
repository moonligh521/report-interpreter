# 临床放行 · critical-channel 设计

| 项 | 内容 |
| --- | --- |
| 状态 | **待你审阅终冻（方案 1 · Fake/Http + internal dispatch/compensate）** |
| 评审 | 架构 / API·数据 / 错误与验收分段确认 |
| 日期 | 2026-12-08 |
| 基线 | `feature-V1.0-20261120`（含 real-parse / clinical-facts / real-llm / kb-release） |
| 版本线 | `feature-V1.0-20261120` |
| 任务分支 | `feature-V1.0-20261120-critical-channel` |
| 上位方案 | `docs/superpowers/specs/2026-11-18-AI报告解读企业级完整方案-design.md` §7.5–7.6 |
| 规范 | `docs/工程/企业规范对齐.md` |
| 计划 | `docs/superpowers/plans/feature-V1.0-20261208-critical-channel.md`（审阅后撰写） |

## 0. 企业级平衡原则

1. **架构不大改**：沿用 `CriticalNotificationManager` 状态机、双表 Outbox、患者 ACK；补可切换 Sender 与 ops 投递出口。  
2. **对齐档案 Outbox**：internal `dispatch-due` + `compensate`；默认 **无** `@Scheduled`（调度留给 ops-hardening）。  
3. **历史不改写**：`escalationPolicyVersion` 在 register 时钉死；配置变更不回写旧行。  
4. **不做一次做满**：多通道 fan-out、医院危急制度工单、真实短信/电话 SDK。  
5. **critical-channel ≠ 临床放行**。

---

## 1. 背景与目标

现状：危急检测、通知状态机、重试/升级、患者 ACK、SSE `CRITICAL_ALERT` 已齐；缺生产可装配的 `CriticalNotificationSender`、批量 `dispatch-due` 出口、危急 compensate、以及设计要求的 `escalationPolicyVersion`。

本分支目标：Fake 默认 + 可配 Http webhook 投递；internal 调度/补偿闭环；Outbox 钉死升级策略版本；既有危急安全语义不回退。

## 2. 范围

### 2.1 本分支做

- `CriticalNotificationSender`：`Fake`（默认）/ `Http`（可配）。  
- 配置：`report.critical.sender-adapter`、`escalation-policy-version`、Http `base-url`/timeout；保留 `max-notify-attempts`。  
- 表增量：`report_critical_notification_outbox.escalation_policy_version`。  
- internal API：`dispatch-due`、`compensate`（策略见 §4）。  
- 通道字段本版仍 `IN_APP`（Http 为投递适配，非多通道拆行）。  
- 验收测 CC-1～CC-6 + `mvn verify` 绿。

### 2.2 本分支明确不做

| 项 | 处理 |
| --- | --- |
| `@Scheduled` 轮询 | **后置** ops-hardening |
| SMS / 电话 / 院内 IM fan-out | **不做** |
| 医院危急制度 / 护士站闭环 | **不做**（患者 ACK ≠ 制度完成，保持） |
| 新平台 ErrorCode | **默认不做** |
| archive-his / shadow-gate | 后续 |
| 打 `V1.0.0` | **禁止** |

---

## 3. 架构

```
规则命中 → report_critical_event(DETECTED)
         → report_critical_notification_outbox(PENDING|PENDING_REVIEW, policyVersion钉死)
         → internal dispatch-due → CriticalNotificationSender(Fake|Http)
         → ACCEPTED | FAILED→RETRYING→ESCALATED
         → 患者 ACK：ACCEPTED→ACKNOWLEDGED
         → compensate：ESCALATED→PENDING（FAILED/RETRYING 需 force）
```

- SSE 仍非唯一通道；断线从 DB 恢复。  
- LLM / RAG / Guard 失败 **不得** 回滚已 `DETECTED` 事件。  
- 危急 Outbox 与档案 Outbox **状态机分离**。

装配：与 real-llm / archive 同类——`ConditionalOnMissingBean` 或 `sender-adapter` 选择 Fake / Http；测试可注入 lambda/WireMock。

---

## 4. API 与数据

### 4.1 表

`report_critical_notification_outbox` 新增：

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `escalation_policy_version` | `VARCHAR(32) NOT NULL` | register 时钉死 |

本仓更新 `schema-test.sql` + Row/Mapper XML；生产 DDL 随部署脚本。

### 4.2 配置（`report.critical.*`）

| Key | 默认 | 说明 |
| --- | --- | --- |
| `sender-adapter` | `fake` | `fake` \| `http` |
| `escalation-policy-version` | `ep-1` | 写入新 Outbox |
| `max-notify-attempts` | `5` | 既有 |
| `http.base-url` | （空） | 仅 http |
| `http.connect-timeout` / `read-timeout` | 合理默认 | 仅 http |

### 4.3 Internal API（internal-token）

**批量投递**

`POST /internal/report/critical/notifications/dispatch-due`

```json
{ "limit": 50 }
```

调用既有 `dispatchDue(now, limit, defaultSender)`；返回已处理 Outbox 摘要列表（强类型，禁 Map）。

**补偿**

`POST /internal/report/critical/notifications/{outboxId}/compensate`

```json
{ "force": false }
```

| 当前状态 | 行为 |
| --- | --- |
| `ESCALATED` | → `PENDING`，`attemptCount=0` |
| `FAILED` / `RETRYING` | 仅 `force=true` 时同上 |
| `PENDING` | 原样返回（幂等） |
| `ACCEPTED` / `ACKNOWLEDGED` / `SENDING` | 拒绝 |
| `PENDING_REVIEW` | 拒绝（须先走复核 release） |

成功响应 `Result.code=200`。

### 4.4 Sender 契约

- 输入：`CriticalNotificationMessage`（含 `idempotencyKey`、channel、level 等既有字段）。  
- Fake：恒成功（可测失败变体时测内替换）。  
- Http：`POST {base-url}` JSON；**2xx = ACCEPTED**；其余 / 超时 = 失败并写 `lastErrorCode`。  
- 实现须按 `idempotencyKey` 幂等；日志不落患者标识与报告全文。

---

## 5. 错误处理

| 场景 | 码 |
| --- | --- |
| 缺参 | `PARAM_MISSING` |
| outbox 不存在 / 归属或状态非法补偿 | `PARAM_INVALID` |
| Http 下游失败 | 不升业务码外抛为成功路径上的状态迁移；记 `lastErrorCode` |
| 未配置 base-url 却选 http | **装配期失败**（应用起不来）；禁止 silent Fake 回落 |

---

## 6. 验收（CC）

| ID | 内容 |
| --- | --- |
| CC-1 | Fake 默认：`dispatch-due` 可将 `PENDING` → `ACCEPTED` |
| CC-2 | Http（WireMock）：2xx→ACCEPTED；5xx→重试；耗尽→ESCALATED |
| CC-3 | 新 Outbox 钉死 `escalationPolicyVersion`；改配置不改写历史行 |
| CC-4 | compensate：ESCALATED→PENDING；FAILED 需 force；ACCEPTED 拒绝 |
| CC-5 | ACK / 与档案 Outbox 独立 / 危急不因解读失败回滚 — 回归不破 |
| CC-6 | `mvn -B verify` 全绿 |

---

## 7. 实施顺序

1. 表字段 + Row/Mapper；register 钉死 policyVersion  
2. Fake/Http Sender 装配与配置  
3. internal `dispatch-due` / `compensate`  
4. CC-1～CC-5 测试  
5. 全量 verify + 文档合入版本线  

---

## 8. 完成定义

- [ ] 本文终冻  
- [ ] 计划一致  
- [ ] CC-1～CC-6 + verify 绿  
- [ ] 合入版本线；不打 `V1.0.0`  

## 9. 后续

`archive-his` → `ops-hardening` → `shadow-gate`
