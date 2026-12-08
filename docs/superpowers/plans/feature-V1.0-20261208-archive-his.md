# feature-V1.0-20261208-archive-his Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 档案 Outbox 可装配 Fake（本机 Consumer）/ Http webhook Sender，经 internal `dispatch-due` 批量投递；身份门禁与 compensate 语义不回退。

**Architecture:** 方案 1：镜像 critical-channel；`sender-adapter=fake|http`；Fake=`ArchiveConsumer::deliver`；Http POST `ArchiveOutboxMessageV2`；无 `@Scheduled`。

**Tech Stack:** JDK 21、Spring Boot 4.1.1、MyBatis XML、JUnit/MockMvc、WireMock、`java.net.http.HttpClient`。

**Spec:** `docs/superpowers/specs/2026-12-08-archive-his-design.md`

## Global Constraints

- 禁 Map；SQL→xml；成功 `Result.code=200`；仅 internal-token
- schemaVersion 保持 `"2"`；非 MATCHED 不可成功投递；`force` 不可越过身份
- 档案 Outbox ≠ 危急 Outbox；clinical-record 仍为病情主数据权威
- archive-his ≠ 临床放行；不打 `V1.0.0`
- JDK：`$env:JAVA_HOME` 指向 JDK 21 后再跑 Maven

---

## File map（增量）

| Path | 职责 |
| --- | --- |
| `ReportProperties.Archive` | sender-adapter + nested Http |
| `ArchiveConfig` | Fake\|Http 装配（未知/空 URL 启动失败） |
| `HttpArchiveSender` | webhook POST V2 |
| `InternalArchiveController` | 增加 dispatch-due |
| api req/res | `ArchiveDispatchDueReq` / `ArchiveDispatchDueRes`（或复用摘要 Res） |
| `ArchiveHis*Test` / `HttpArchiveSenderTest` / `ArchiveConfigTest` | AH-1～AH-5 |

---

### Task 1: 配置与 Fake/Http 装配

**Files:**
- Modify: `report-interpreter-service/src/main/java/com/moonligh/report/config/ReportProperties.java`（`Archive`）
- Modify: `report-interpreter-service/src/main/java/com/moonligh/report/config/ArchiveConfig.java`
- Create: `…/infrastructure/archive/HttpArchiveSender.java`
- Test: `…/ArchiveConfigTest.java`、`…/HttpArchiveSenderTest.java`

**Interfaces:**
- Produces: `@Primary ArchiveSender` 按 `report.archive.sender-adapter`
- Fake = `archiveConsumer::deliver`（或包装 bean 名 `fakeArchiveSender`）
- Http = `HttpArchiveSender`

- [ ] **Step 1: 扩展 `ReportProperties.Archive`**

```java
private String senderAdapter = "fake"; // fake | http
private final Http http = new Http();
// Http: baseUrl="", connectTimeoutMs=2000, readTimeoutMs=5000
```

- [ ] **Step 2: `HttpArchiveSender`**

对齐 `HttpCriticalNotificationSender`：
- POST `baseUrl`，body = `ArchiveOutboxMessageV2`（Jackson 强类型，禁 Map）
- Header：`Idempotency-Key: {eventId}`、`Content-Type: application/json`
- 2xx → `ArchiveDeliveryResult` 成功；否则 / 超时 → 失败（errorCode `HTTP_*`）
- 日志只打 outbox/event/reportId/status，**不**打 indicators
- URI：空 path 补 `/` 时保留 **raw** query（`%26` 不解码）

查阅既有 `ArchiveDeliveryResult` / `ArchiveSender` 签名，按现有类型返回，勿另造 Map。

- [ ] **Step 3: 改 `ArchiveConfig`**

```java
@Bean
@Primary
public ArchiveSender archiveSender(
        ReportProperties properties,
        ArchiveConsumer consumer,
        HttpArchiveSender http) {
    String adapter = properties.getArchive().getSenderAdapter();
    if ("http".equalsIgnoreCase(adapter)) {
        // base-url blank → IllegalStateException
        return http;
    }
    if ("fake".equalsIgnoreCase(adapter)) {
        return consumer::deliver;
    }
    throw new IllegalStateException("unsupported report.archive.sender-adapter: " + adapter);
}
```

命名 `HttpClient` bean 避免与 critical 冲突（如 `archiveHttpClient`）。

- [ ] **Step 4: 测试 AH-2 单元层 + AH-3**

- WireMock：2xx 成功；500 失败；断言 Idempotency-Key=eventId；raw query 保留  
- `ArchiveConfigTest`：默认 fake；http 无 base-url 抛；未知 adapter 抛  

Run:

```powershell
$env:JAVA_HOME = "C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
mvn -B -pl report-interpreter-service -am test "-Dtest=HttpArchiveSenderTest,ArchiveConfigTest,ArchiveCompensateIT,ArchiveSchemaV2Test,ArchiveBlockedByIdentityTest" "-Dsurefire.failIfNoSpecifiedTests=false"
```

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git commit -m "feat: 装配档案 Outbox Fake/Http Sender"
```

---

### Task 2: internal dispatch-due API（AH-1 / AH-4）

**Files:**
- Create: `report-interpreter-api/.../req/ArchiveDispatchDueReq.java`（`Integer limit`）
- Create: `report-interpreter-api/.../res/ArchiveDispatchDueRes.java` + 条目 Res（强类型）
- Modify: `InternalArchiveController.java`
- Modify: `ArchiveOutboxService.java`（如需默认 limit 夹紧）
- Test: `ArchiveHisDispatchTest.java`

**Interfaces:**
- `POST /internal/report/archive/outbox/dispatch-due`
- `ArchiveDispatchDueReq(Integer limit)` — null→50，夹紧 1..200
- 响应含 processed items：`outboxId, reportId, status, attemptCount`

- [ ] **Step 1: Controller**

```java
@PostMapping("/outbox/dispatch-due")
public Result<ArchiveDispatchDueRes> dispatchDue(
        @RequestBody(required = false) ArchiveDispatchDueReq req) {
    int limit = clamp(req == null ? null : req.limit());
    return Result.ok(toRes(archive.dispatchDue(limit)));
}
```

- [ ] **Step 2: MockMvc AH-1**

金标可归档报告 → enqueue 后 PENDING → `dispatch-due` + internal token → SUCCESS + 本地 `report_archive_record` 存在。

- [ ] **Step 3: AH-4 回归抽检**

非 MATCHED / compensate+force 身份拦截：复用或轻量调用既有 `ArchiveBlockedByIdentityTest` 场景；本测试至少断言 dispatch-due 路径不把非 MATCHED 变成 SUCCESS。

Run:

```powershell
mvn -B -pl report-interpreter-service -am test "-Dtest=ArchiveHisDispatchTest,ArchiveBlockedByIdentityTest,CompensateApiTest,ArchiveCompensateIT" "-Dsurefire.failIfNoSpecifiedTests=false"
```

- [ ] **Step 4: Commit**

```bash
git commit -m "feat: 档案 Outbox internal dispatch-due"
```

---

### Task 3: Http 集成验收（AH-2）

**Files:**
- Create: `ArchiveHisHttpIT.java`（或扩展 Task1 测试）

- [ ] **Step 1:** 注入/构造 `HttpArchiveSender` + WireMock：一条 PENDING outbox dispatch → 200 SUCCESS；连续失败至 max-attempts → DEAD  
- [ ] **Step 2:** Commit

```bash
git commit -m "test: archive-his Http 投递验收"
```

---

### Task 4: 全量回归合入（AH-5 / AH-6）

- [x] **Step 1: verify**

```powershell
$env:JAVA_HOME = "C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
mvn -B verify
```

记录 Tests run 总数。

- [x] **Step 2: 文档**

- `CHANGELOG.md` Unreleased 增加 archive-his  
- `docs/工程/分支与版本.md` 管线标记 + 状态段  
- `docs/工程/V1.0后续步骤清单.md` 勾选 M1  
- Spec §8 勾选完成  

- [ ] **Step 3: 合入推送**

```bash
git checkout feature-V1.0-20261120
git merge --no-ff feature-V1.0-20261120-archive-his -m "merge: 合入 archive-his 任务分支"
git push -u origin feature-V1.0-20261120
git push -u origin feature-V1.0-20261120-archive-his
```

- [ ] **Step 4: Commit 文档（若需要）**

```bash
git commit -m "docs: 标记 archive-his 已合入版本线"
```

---

## 完成定义

- [x] 规格终冻确认  
- [x] Task 1～4 完成；verify 绿  
- [ ] 合入版本线；**不**宣称临床放行  

## Spec coverage（自检）

| Spec | Task |
| --- | --- |
| Fake=Consumer / Http Sender / 装配失败 | T1 |
| dispatch-due API | T2 |
| AH-1 / AH-4 | T2 |
| AH-2 / AH-3 | T1 / T3 |
| AH-5 / AH-6 合入 | T4 |
| 无 @Scheduled / 无 SDK / 不打 V1.0.0 | 全程约束 |
