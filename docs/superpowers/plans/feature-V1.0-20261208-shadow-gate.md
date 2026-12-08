# feature-V1.0-20261208-shadow-gate Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 影子运行门禁文档包 + `report.shadow.enabled` 禁止 Http 侧效；自动验收后合入版本线，不打 `V1.0.0`。

**Architecture:** 方案 1：文档门禁为主；装配层 fail-closed（shadow + http → 启动失败）；仓内 golden 夹具可自动验收；无影子旁路管道。

**Tech Stack:** JDK 21、Spring Boot 4.1.1、JUnit、既有 Fake/Http Sender 装配。

**Spec:** `docs/superpowers/specs/2026-12-08-shadow-gate-design.md`

## Global Constraints

- 禁 Map；SQL→xml；本分支无新 API
- 不改 Outbox 状态机 / Sender 语义（仅装配闸）；身份门禁不变
- `shadow.enabled=true` 时 critical/archive **禁止** `sender-adapter=http`（启动失败，禁止静默降级）
- shadow-gate ≠ 临床放行；不打 `V1.0.0`；不合 `master`
- **不使用 CodeRabbit**
- JDK：`$env:JAVA_HOME` 指向 JDK 21 后再跑 Maven

---

## File map（增量）

| Path | 职责 |
| --- | --- |
| `ReportProperties.Shadow` | `enabled` |
| `CriticalNotificationConfig` / `ArchiveConfig` | shadow+http 启动失败 |
| `application.yml`（可选注释/默认 false） | 文档化默认 |
| `docs/工程/影子运行/*.md` | 样本/抽检/记录/放行 |
| `ShadowGateConfigTest` / `ShadowGateSampleIT` | SG-1～SG-3 |
| CHANGELOG / 清单 / 分支文档 / Spec §8 | 合入标记 |

---

### Task 1: Shadow 配置闸（SG-1 / SG-2）

**Files:**
- Modify: `report-interpreter-service/src/main/java/com/moonligh/report/config/ReportProperties.java`（新增 `Shadow`）
- Modify: `…/config/CriticalNotificationConfig.java`
- Modify: `…/config/ArchiveConfig.java`
- Modify: `application.yml`（可选 `report.shadow.enabled: false`）
- Test: `…/ShadowGateConfigTest.java`（或等价）

**Interfaces:**
- `ReportProperties.Shadow`：`boolean enabled`（默认 `false`）
- 装配：若 `shadow.enabled` 且 adapter 忽略大小写为 `http` → `IllegalStateException`，消息含 `report.shadow.enabled` 与 channel 名
- `fake` 在 shadow 下仍可选中

- [ ] **Step 1: 失败测 SG-1**

用 `@SpringBootTest` + `@DynamicPropertySource`：`report.shadow.enabled=true`，`report.critical.sender-adapter=http`（可给假 base-url），断言上下文启动失败；档案路同理可单测或参数化。

- [ ] **Step 2: 通过测 SG-2**

`shadow.enabled=true` + 两路 `fake` → 上下文启动；可选断言 Primary Sender 为 Fake / consumer 委托。

- [ ] **Step 3: 最小实现**

属性 + 两处 Config 闸；跑聚焦测绿。

- [ ] **Step 4: Commit**

```bash
git commit -m "feat: shadow.enabled 禁止危急与档案 Http Sender"
```

---

### Task 2: 影子运行文档包（SG-4 / SG-6）

**Files:**
- Create: `docs/工程/影子运行/样本清单.md`
- Create: `docs/工程/影子运行/临床抽检表.md`
- Create: `docs/工程/影子运行/运行记录模板.md`
- Create: `docs/工程/影子运行/放行判定.md`
- Modify: `docs/工程/V1.0后续步骤清单.md`（链到目录；合入前可不勾完成）

**Interfaces:**
- 样本清单至少列出：`rules-critical-k.lab.txt`、`rag-alt-high.lab.txt`、一条非危急（如 `lab-panel-basic.lab.txt` 或 `rag-mixed.lab.txt`）
- 放行判定写明：抽检未归档 = 不放行；自动绿 ≠ 临床放行；另需人工批准才可 `V1.0.0`

- [ ] **Step 1: 写四份文档并互链**
- [ ] **Step 2: Commit**

```bash
git commit -m "docs: 增加影子运行门禁文档包"
```

---

### Task 3: 样本自动覆盖（SG-3）

**Files:**
- Create: `report-interpreter-service/src/test/java/com/moonligh/report/ShadowGateSampleIT.java`
- 或扩展现有 IT，明确引用样本清单三条路径

**Interfaces:**
- 危急 K → 产生 critical outbox / 事件
- 档案 MATCHED（`rag-alt-high`）→ 可入队或 SUCCESS（Fake）
- 非危急解读 → interpretation 完成且无强制危急路径依赖

优先复用 `InterpretationTestSupport` / 既有断言风格；`shadow` 默认 false 即可（本任务证夹具路径，不证 Http 闸）。

- [ ] **Step 1: 写 IT（可先失败再补夹具触发）**
- [ ] **Step 2: 绿后 Commit**

```bash
git commit -m "test: shadow-gate 样本夹具自动覆盖"
```

---

### Task 4: 全量合入（SG-5）

**Files:**
- Modify: `CHANGELOG.md`、`docs/工程/分支与版本.md`、`docs/工程/V1.0后续步骤清单.md`、Spec §8

- [ ] **Step 1: verify**

```powershell
$env:JAVA_HOME = "C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
mvn -B verify
```

- [ ] **Step 2: 合入推送**

```bash
git checkout feature-V1.0-20261120
git merge --no-ff feature-V1.0-20261120-shadow-gate -m "merge: 合入 shadow-gate 任务分支"
git push -u origin feature-V1.0-20261120
git push -u origin feature-V1.0-20261120-shadow-gate
```

- [ ] **Step 3: 文档标记合入**

```bash
git commit -m "docs: 标记 shadow-gate 已合入版本线"
```

**禁止：** 打 `V1.0.0`、合 `master`、宣称临床放行。

---

## 完成定义

- [x] 规格终冻确认  
- [ ] Task 1～4 完成；verify 绿  
- [ ] 合入版本线；**不**宣称临床放行；**不**打 `V1.0.0`  

## Spec coverage

| Spec | Task |
| --- | --- |
| shadow 配置闸 SG-1/2 | T1 |
| 影子运行文档 SG-4/6 | T2 |
| 样本自动覆盖 SG-3 | T3 |
| verify + 合入 SG-5 | T4 |
| 无旁路表 / 无静默降级 / 无 CodeRabbit | 全程 |
