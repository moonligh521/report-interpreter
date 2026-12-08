# feature-V1.0-20261208-ops-hardening Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 危急/档案 Outbox 本仓定时派发；DEAD/ESCALATED 可观测；生产 DDL 对照清单落地。

**Architecture:** 方案 1：两路独立 `@Scheduled` 调既有 `dispatchDue`；`report.ops.*` 可关；Micrometer + WARN；DDL 清单文档；无分布式锁。

**Tech Stack:** JDK 21、Spring Boot 4.1.1、Spring Scheduling、Micrometer、JUnit。

**Spec:** `docs/superpowers/specs/2026-12-08-ops-hardening-design.md`

## Global Constraints

- 禁 Map；SQL→xml；成功 `Result.code=200`（本分支少新 API）
- 不改 Outbox 状态机 / Sender / 身份门禁语义
- test 默认 `ops.*.enabled=false`；多实例靠幂等 + 文档单副本
- ops-hardening ≠ 临床放行；不打 `V1.0.0`
- JDK：`$env:JAVA_HOME` 指向 JDK 21 后再跑 Maven

---

## File map（增量）

| Path | 职责 |
| --- | --- |
| `ReportProperties.Ops` | critical/archive dispatch 配置 |
| `OpsSchedulingConfig` | `@EnableScheduling` |
| `CriticalOutboxScheduler` / `ArchiveOutboxScheduler` | 定时调 Service |
| `OutboxDispatchMetrics`（或内联 MeterRegistry） | 计数 + WARN |
| `application.yml` / `application-test.yml`（或 test resources） | enabled 默认 |
| `docs/工程/生产DDL清单.md` | 表对照 |
| `OpsHardening*Test` | OH-1～OH-4 |

---

### Task 1: Ops 配置 + 双 Scheduler

**Files:**
- Modify: `…/config/ReportProperties.java`（新增 `Ops`）
- Create: `…/config/OpsSchedulingConfig.java`（`@EnableScheduling`）
- Create: `…/infrastructure/ops/CriticalOutboxScheduler.java`
- Create: `…/infrastructure/ops/ArchiveOutboxScheduler.java`
- Modify: `application.yml`（可选 prod 默认 true）
- Create/Modify: `src/test/resources/application-test.yml`（两路 `enabled: false`）

**Interfaces:**
- `ReportProperties.Ops.Dispatch`：`boolean enabled`、`long fixedDelayMs`、`int limit`
- Scheduler：`@Scheduled(fixedDelayString = "${report.ops.critical-dispatch.fixed-delay-ms:30000}")` + 方法内读 `enabled`；limit 夹紧 1..200
- 调用：`criticalNotificationService.dispatchDue(Instant.now(), limit)`；`archiveOutboxService.dispatchDue(limit)`

- [ ] **Step 1: 属性与 yml**

```yaml
# application-test.yml
report:
  ops:
    critical-dispatch:
      enabled: false
    archive-dispatch:
      enabled: false
```

- [ ] **Step 2: Scheduler 实现**

```java
@Scheduled(fixedDelayString = "${report.ops.critical-dispatch.fixed-delay-ms:30000}")
public void pollCritical() {
    var cfg = properties.getOps().getCriticalDispatch();
    if (!cfg.isEnabled()) return;
    int limit = clamp(cfg.getLimit());
    try {
        critical.dispatchDue(Instant.now(), limit);
    } catch (RuntimeException e) {
        LOG.error("critical outbox schedule failed", e);
    }
}
```

档案路同理。确认 `CriticalNotificationService.dispatchDue(Instant, int)` 使用 defaultSender 重载（Task 危急已有）；若仅有带 Sender 重载，则注入 `@Primary` Sender。

- [ ] **Step 3: 单测 OH-3**

默认 test：`enabled=false` 时手动触发/或等 delay 不改变 PENDING（可用短 delay + Awaitility 或直接调 scheduler 方法并断言未 dispatch——优先 **直接调用 poll 方法** + mock/spy Service，或集成：开 enabled 才变）。

更稳：`@SpringBootTest` + `@DynamicPropertySource` 临时 `enabled=true`、`fixed-delay-ms=100` 做 OH-1/2；另测默认 false。

Run focused tests after Task 2 metrics if needed; Task1 至少保证 context 启动与 enabled=false。

- [ ] **Step 4: Commit**

```bash
git commit -m "feat: 增加危急与档案 Outbox 定时调度"
```

---

### Task 2: 指标与 WARN 钩子（OH-4）

**Files:**
- Create: `…/infrastructure/ops/OutboxDispatchObserver.java`（或 Scheduler 内联）
- Modify: Schedulers 在 `dispatchDue` 返回后按行 status 计数
- Test: `OpsHardeningAlertTest` / 扩展 Scheduler 测试

**Interfaces:**
- Counter name：`report.outbox.dispatch`
- Tags：`channel=critical|archive`，`status=<outbox status>`（小写或原样，全仓统一）
- 当 status 为 `DEAD` 或 `ESCALATED`：`LOG.warn("outbox terminal channel={} outboxId={} ref={} error={}", ...)`

- [ ] **Step 1: 观察者**

对 `List<?>` 返回行遍历；禁 Map 用 record/计数器。

- [ ] **Step 2: 测试**

构造/dispatch 至 DEAD 或 ESCALATED，断言 MeterRegistry counter 增加或 ListAppender 捕获 WARN。

- [ ] **Step 3: Commit**

```bash
git commit -m "feat: Outbox 调度指标与终态 WARN"
```

---

### Task 3: 生产 DDL 清单（OH-5 文档）

**Files:**
- Create: `docs/工程/生产DDL清单.md`
- Modify: `docs/工程/分支与版本.md` 或 `V1.0后续步骤清单.md` 链到该文档（合入时勾选）

- [ ] **Step 1:** 按 `schema-test.sql` 列出全部 `CREATE TABLE`（report_job … report_parse_manifest）及一行职责
- [ ] **Step 2:** 写明生产由部署执行等价 DDL；本仓无 Flyway 目录
- [ ] **Step 3: Commit**

```bash
git commit -m "docs: 增加生产 DDL 对照清单"
```

---

### Task 4: OH 集成验收 + 全量合入（OH-1/2/6）

**Files:**
- Create: `OpsHardeningScheduleIT.java`（或 `OpsHardeningTest`）
- Modify: CHANGELOG、分支文档、后续步骤清单 M2、Spec §8

- [ ] **Step 1: OH-1 / OH-2**

`@DynamicPropertySource` 打开两路 enabled + 短 delay；准备 PENDING 危急/档案；`Awaitility` 或循环调用 `poll*` 直至 ACCEPTED/SUCCESS。

- [ ] **Step 2: verify**

```powershell
$env:JAVA_HOME = "C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
mvn -B verify
```

- [ ] **Step 3: 合入推送**

```bash
git checkout feature-V1.0-20261120
git merge --no-ff feature-V1.0-20261120-ops-hardening -m "merge: 合入 ops-hardening 任务分支"
git push -u origin feature-V1.0-20261120
git push -u origin feature-V1.0-20261120-ops-hardening
```

- [ ] **Step 4: 文档标记合入**

```bash
git commit -m "docs: 标记 ops-hardening 已合入版本线"
```

---

## 完成定义

- [x] 规格终冻确认  
- [ ] Task 1～4 完成；verify 绿  
- [ ] 合入版本线；**不**宣称临床放行  

## Spec coverage

| Spec | Task |
| --- | --- |
| 双 Scheduled + ops 配置 + test 默认关 | T1 |
| Micrometer + WARN | T2 |
| 生产 DDL 清单 | T3 |
| OH-1/2/6 合入 | T4 |
| 无锁 / 无死信 API / 不打 V1.0.0 | 全程 |
