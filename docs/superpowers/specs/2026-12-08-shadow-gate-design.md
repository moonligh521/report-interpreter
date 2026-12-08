# 临床放行 · shadow-gate 设计

| 项 | 内容 |
| --- | --- |
| 状态 | **已终冻（方案 1 · 门禁包 + 薄配置闸）** |
| 评审 | 架构 / 配置·装配·文档 / 验收分段确认 |
| 日期 | 2026-12-08 |
| 基线 | `feature-V1.0-20261120`（含 ops-hardening，tip `636a320`，verify 398） |
| 版本线 | `feature-V1.0-20261120` |
| 任务分支 | `feature-V1.0-20261120-shadow-gate` |
| 上位方案 | `docs/superpowers/specs/2026-11-18-AI报告解读企业级完整方案-design.md` |
| 清单 | `docs/工程/V1.0后续步骤清单.md` M3 |
| 计划 | `docs/superpowers/plans/feature-V1.0-20261208-shadow-gate.md` |
| 评审工具 | **不使用 CodeRabbit**（本项目后续一律跳过） |

## 0. 企业级平衡原则

1. **门禁优先**：样本清单 + 临床抽检 + 放行判定是本里程碑主产物；代码闸只防误投递。  
2. **fail-closed**：`shadow.enabled=true` 时禁止 critical/archive 使用 `http` Sender。  
3. **CI 可证伪**：仓内 golden 夹具可自动验收；真实脱敏包不入库，仅文档约定。  
4. **不做一次做满**：无影子旁路管道、无影子表、无双写比对。  
5. **shadow-gate ≠ 临床放行**；通过后仍须人工批准才可评估 `V1.0.0` / 合 `master`。

---

## 1. 背景与目标

delivery-gate 遗留「真实患者小样本影子运行 + 临床专家抽检」为放行门槛。M1–M2 已补齐档案 Http、双调度与观测；仍缺可归档的影子门禁与误投递配置闸。

本分支目标：落地影子运行文档包；增加 `report.shadow.enabled`；shadow 开且 Http adapter → 启动失败；自动验收 + 文档门禁；合入版本线且不发版。

## 2. 范围

### 2.1 本分支做

- `ReportProperties.Shadow`：`enabled`（默认 `false`）。  
- `CriticalNotificationConfig` / `ArchiveConfig`：shadow + `sender-adapter=http` → `IllegalStateException`（启动失败）。  
- `docs/工程/影子运行/`：样本清单、临床抽检表、运行记录模板、放行判定。  
- 验收 SG-1～SG-6；`mvn -B verify` 绿；合入并推送。

### 2.2 本分支明确不做

| 项 | 处理 |
| --- | --- |
| 真实患者 / 脱敏包入库 | **不做**（文档约定院外路径） |
| shadow 下 Http 静默降级为 Fake | **不做**（必须 fail-closed） |
| 影子旁路表 / 双写比对 | **不做** |
| 改 Outbox 状态机 / 调度语义 | **不做** |
| 打 `V1.0.0` / 合 `master` | **禁止**（另需人工批准） |
| CodeRabbit 评审 | **不做** |

---

## 3. 架构

```
解读主链 / Outbox 入队 / dispatchDue / @Scheduled
        │
        ▼
Sender 装配（CriticalNotificationConfig / ArchiveConfig）
        │
        ├─ shadow.enabled=false → 现有 fake|http 规则不变
        └─ shadow.enabled=true  → 仅允许 fake；http → 启动失败
```

文档门禁与代码闸正交：自动测证明配置闸与夹具路径；临床抽检归档决定「是否建议进入发版评估」。

---

## 4. 配置与装配

### 4.1 配置

```yaml
report:
  shadow:
    enabled: false   # 默认关；生产影子环境显式 true，且 sender-adapter 必须 fake
```

- 属性类：`ReportProperties` 新增 `Shadow`，字段 `boolean enabled`（默认 `false`）。  
- 与 `report.critical.sender-adapter` / `report.archive.sender-adapter` 并存，不取代之。

### 4.2 装配规则

在 `@Primary` Sender 选择逻辑中（创建 Http 分支之前或之中）增加：

- 若 `properties.getShadow().isEnabled()` 且 adapter 为 `http` →  
  `throw new IllegalStateException("report.shadow.enabled forbids http sender-adapter for critical|archive")`  
- `fake` 在 shadow 下允许（危急 Fake / 档案 `ArchiveConsumer::deliver`）。  
- 未知 adapter 仍按现有逻辑拒绝（禁止 silent Fake 回落）。

### 4.3 API / 数据

- 无新 HTTP API。  
- 无新表、无改 `schema-test.sql`。  
- 禁 Map；SQL→xml 约束不适用本分支增量。

---

## 5. 文档结构（`docs/工程/影子运行/`）

| 文件 | 职责 |
| --- | --- |
| `样本清单.md` | golden 夹具 → 场景映射（至少：危急 K、档案 MATCHED、非危急解读） |
| `临床抽检表.md` | 专家勾选项（解读质量、危急判定、KB 引用、安全禁令等） |
| `运行记录模板.md` | 环境、commit、操作者、结果、异常 |
| `放行判定.md` | 通过条件；失败即不放行；通过 ≠ 自动发版 |

清单与 `分支与版本.md` 在合入时勾选 M3；放行判定须写明「抽检未归档 = 不放行」。

---

## 6. 验收

| ID | 内容 |
| --- | --- |
| SG-1 | `shadow.enabled=true` + critical 或 archive `http` → 应用上下文启动失败 |
| SG-2 | `shadow.enabled=true` + 两路 `fake` → 可启动；Fake 投递路径可用 |
| SG-3 | 样本清单核心夹具有自动测覆盖或显式 IT 引用（危急 K、档案 MATCHED、非危急解读） |
| SG-4 | 四份影子运行文档落盘并互链 |
| SG-5 | `mvn -B verify` 全绿；合入 `feature-V1.0-20261120` 并推送；不打 `V1.0.0` |
| SG-6 | 放行判定文档明确：自动绿 ≠ 临床放行；另需人工批准发版 |

---

## 7. 风险与缓解

| 风险 | 缓解 |
| --- | --- |
| 生产误开 Http + shadow | 启动失败，无法带病运行 |
| 真实脱敏包缺失 | 文档约定；不阻塞 CI |
| 被误认为已临床放行 | CHANGELOG / 清单 / 放行判定反复声明 |

---

## 8. 完成定义

- [x] 本文终冻  
- [x] 计划一致  
- [x] SG-1～SG-6 + verify 绿（408 tests）
- [x] 合入版本线；不打 `V1.0.0`

## 9. 下一步

工程门禁已合入 `feature-V1.0-20261120`（无 CodeRabbit）。发版评估不自动触发：抽检未归档 = 不放行；`V1.0.0` 与合 `master` 须人工批准。
