# 临床放行 · archive-his 设计

| 项 | 内容 |
| --- | --- |
| 状态 | **待你审阅终冻（方案 1 · Fake=Consumer + Http webhook + dispatch-due）** |
| 评审 | 架构 / API·配置 / 错误与验收分段确认 |
| 日期 | 2026-12-08 |
| 基线 | `feature-V1.0-20261120`（含 real-parse / clinical-facts / real-llm / kb-release / critical-channel） |
| 版本线 | `feature-V1.0-20261120` |
| 任务分支 | `feature-V1.0-20261120-archive-his` |
| 上位方案 | `docs/superpowers/specs/2026-11-18-AI报告解读企业级完整方案-design.md`（archive_outbox → clinical-record） |
| 规范 | `docs/工程/企业规范对齐.md` |
| 清单 | `docs/工程/V1.0后续步骤清单.md` M1 |
| 计划 | `docs/superpowers/plans/feature-V1.0-20261208-archive-his.md`（审阅后撰写） |

## 0. 企业级平衡原则

1. **架构不大改**：沿用 Outbox V2、`ArchiveGate`、compensate、本机 `ArchiveConsumer` 幂等落档；补可切换 Sender 与 ops 投递出口。  
2. **镜像 critical-channel**：`sender-adapter=fake|http`；internal `dispatch-due`；默认 **无** `@Scheduled`（留给 ops-hardening）。  
3. **身份主权**：非 MATCHED 不可成功投递；`force` **不可**越过身份门禁。  
4. **不做一次做满**：HIS/clinical-record 专用 SDK、双向对账 API、FHIR Server。  
5. **archive-his ≠ 临床放行**。

---

## 1. 背景与目标

现状：档案 Outbox V2、enqueue 门禁、compensate、本机 `ArchiveConsumer::deliver` 已齐；缺 Fake/Http 可配置切换与 archive `dispatch-due` HTTP（服务层 `dispatchDue` 已有）。

本分支目标：默认 Fake（本机 Consumer）+ 可配 Http webhook 投递 V2；internal 批量派发；身份与既有补偿语义不回退。

## 2. 范围

### 2.1 本分支做

- `report.archive.sender-adapter=fake|http` + Http `base-url`/timeouts。  
- Fake：`ArchiveConsumer::deliver`（写 `report_archive_record`）。  
- Http：`HttpArchiveSender` POST `ArchiveOutboxMessageV2`，`Idempotency-Key=eventId`。  
- `POST /internal/report/archive/outbox/dispatch-due`。  
- 未知 adapter / http 无 base-url → **装配期失败**。  
- 验收 AH-1～AH-6 + `mvn verify` 绿。

### 2.2 本分支明确不做

| 项 | 处理 |
| --- | --- |
| `@Scheduled` | **后置** ops-hardening |
| HIS / clinical-record SDK | **不做**（Http webhook 即可） |
| 双向对账 API / 回执存证表 | **不做** |
| 改 schemaVersion（保持 `"2"`） | **不做** |
| 打 `V1.0.0` / 合 master | **禁止** |
| ops-hardening / shadow-gate | 后续 |

---

## 3. 架构

```
解读完成 + ArchiveGate 放行
  → report_archive_outbox (PENDING, payload=V2)
  → internal dispatch-due → ArchiveSender
       ├─ fake → ArchiveConsumer.deliver → report_archive_record (幂等 eventId)
       └─ http → POST webhook (Idempotency-Key=eventId)
  → SUCCESS | FAILED → (attempts) → DEAD
  → compensate：DEAD→PENDING；FAILED 需 force；身份再校验不可越过
```

- 危急 Outbox 与档案 Outbox **状态机分离**（不变）。  
- clinical-record 仍为病情主数据权威；本仓只投递脱敏档案消息。

---

## 4. API 与配置

### 4.1 配置（`report.archive.*`）

| Key | 默认 | 说明 |
| --- | --- | --- |
| `sender-adapter` | `fake` | `fake` \| `http`；其它值启动失败 |
| `max-attempts` | `5` | 既有 |
| `http.base-url` | 空 | 仅 http；空则启动失败 |
| `http.connect-timeout-ms` | `2000` | 仅 http |
| `http.read-timeout-ms` | `5000` | 仅 http |

### 4.2 Sender

- 契约：既有 `ArchiveSender.send(ArchiveOutboxMessageV2)`。  
- Fake：委托 `ArchiveConsumer.deliver`。  
- Http：序列化 V2 JSON（禁 Map）；2xx → 接受；非 2xx / 超时 → 失败码 `HTTP_*`；**禁止**日志输出 indicators / 解读全文。  
- URI 构造保留 raw query（对齐 critical 修复）。

### 4.3 Internal API

**新增**

`POST /internal/report/archive/outbox/dispatch-due`

```json
{ "limit": 50 }
```

- `limit` 缺省 50，夹紧 1..200。  
- 调用既有 `ArchiveOutboxService.dispatchDue(limit)`（defaultSender）。  
- 响应：强类型摘要列表（如 outboxId / reportId / status / attemptCount），`Result.code=200`。

**保留**

- `GET /internal/report/archive/outbox/{id}`  
- `POST /internal/report/jobs/{id}/compensate`（身份门禁不变）

---

## 5. 错误处理

| 场景 | 行为 |
| --- | --- |
| 缺参 / 非法 limit | `PARAM_MISSING` / `PARAM_INVALID` |
| http 无 base-url；未知 adapter | **装配期** `IllegalStateException` |
| Http 下游失败 | Outbox 状态机 FAILED→DEAD；记 `lastErrorCode` |
| 非 MATCHED | 投递路径 DEAD / `IDENTITY_NOT_MATCHED`；compensate 不可 force 越过 |

---

## 6. 验收（AH）

| ID | 内容 |
| --- | --- |
| AH-1 | Fake：`dispatch-due` PENDING→SUCCESS，本地档案记录存在 |
| AH-2 | Http WireMock：2xx→SUCCESS；5xx 耗尽→DEAD |
| AH-3 | 未知 adapter / http 无 base-url → 装配失败 |
| AH-4 | 非 MATCHED 不成功；compensate+force 仍被身份拦住 |
| AH-5 | 既有档案/身份/compensate 回归不破 |
| AH-6 | `mvn -B verify` 全绿 |

---

## 7. 实施顺序

1. `ReportProperties.Archive` 扩展 + `ArchiveConfig` Fake/Http 装配  
2. `HttpArchiveSender` + WireMock 单测  
3. `dispatch-due` API + AH-1/AH-4 测试  
4. AH-2/AH-3 验收  
5. 全量 verify + 文档合入版本线  

---

## 8. 完成定义

- [ ] 本文终冻  
- [ ] 计划一致  
- [ ] AH-1～AH-6 + verify 绿  
- [ ] 合入版本线；不打 `V1.0.0`  

## 9. 后续

`ops-hardening` → `shadow-gate`
