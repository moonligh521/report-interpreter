# feature-V1.0-20261208-critical-channel Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 危急通知可装配 Fake/Http Sender，经 internal `dispatch-due` / `compensate` 投递与拉回；Outbox 钉死 `escalationPolicyVersion`。

**Architecture:** 方案 1：沿用 `CriticalNotificationManager` 状态机；默认 Fake Sender；可配 Http webhook；无 `@Scheduled`；补偿对齐档案 Outbox（ESCALATED≈DEAD）。

**Tech Stack:** JDK 21、Spring Boot 4.1.1、MyBatis XML、JUnit/MockMvc、WireMock、`java.net.http.HttpClient`。

**Spec:** `docs/superpowers/specs/2026-12-08-critical-channel-design.md`

## Global Constraints

- 禁 Map；SQL→xml；成功 `Result.code=200`；仅 internal-token
- SSE 非投递通道；LLM/RAG/Guard 失败不回滚 `DETECTED`
- 危急 Outbox ≠ 档案 Outbox；患者 ACK ≠ 医院制度完成
- critical-channel ≠ 临床放行；不打 `V1.0.0`
- JDK：`$env:JAVA_HOME` 指向 JDK 21 后再跑 Maven

---

## File map（增量）

| Path | 职责 |
| --- | --- |
| `schema-test.sql` + Row/Mapper XML | `escalation_policy_version` |
| `NotificationStatus` | 允许补偿迁移 `ESCALATED/FAILED/RETRYING → PENDING` |
| `CriticalNotificationManager` | register 钉死 policy；`compensate` |
| `ReportProperties.Critical` | sender-adapter / policy / http |
| `FakeCriticalNotificationSender` / `HttpCriticalNotificationSender` | 通道适配 |
| `CriticalNotificationConfig` | 装配 Fake\|Http |
| `CriticalNotificationService` | defaultSender + dispatchDue/compensate API 边界 |
| `InternalCriticalNotificationController` | dispatch-due / compensate |
| api req/res | `CriticalDispatchDueReq` / `CriticalCompensateReq` / 摘要 Res |
| `CriticalChannel*Test` | CC-1～CC-5 |

---

### Task 1: Outbox 钉死 escalationPolicyVersion + 补偿状态迁移

**Files:**
- Modify: `report-interpreter-service/src/test/resources/schema-test.sql`
- Modify: `…/persistence/CriticalNotificationOutboxRow.java`
- Modify: `…/resources/mapper/ReportCriticalNotificationOutboxMapper.xml`
- Modify: `…/domain/critical/NotificationStatus.java`
- Modify: `…/domain/critical/CriticalNotificationManager.java`
- Modify: `…/config/RuleConfig.java`
- Modify: `…/config/ReportProperties.java`（Critical 增加 `escalationPolicyVersion`）
- Modify call sites: `RuleMappersXmlTest.java`, `JobCompletedVsArchiveTest.java`, `NotificationRetryTest.java`
- Test: extend `NotificationRetryTest`（或新建 `CriticalPolicyVersionTest`）

**Interfaces:**
- Produces: `CriticalNotificationOutboxRow(..., String escalationPolicyVersion)`
- Produces: `CriticalNotificationManager(store, maxAttempts, escalationPolicyVersion)`
- Produces: `compensate(outboxId, force) → CriticalNotificationOutboxRow`

- [ ] **Step 1: 扩展 schema / Row / Mapper**

`schema-test.sql` 表 `report_critical_notification_outbox` 增加：

```sql
escalation_policy_version VARCHAR(32) NOT NULL
```

Row 末尾增加字段 `String escalationPolicyVersion`。  
Mapper `cols` / `insert` 纳入该列；`updateStatus` **不**改写该列（钉死）。

- [ ] **Step 2: 状态机允许补偿迁移**

```java
case FAILED -> Set.of(RETRYING, ESCALATED, PENDING);
case RETRYING -> Set.of(SENDING, ESCALATED, PENDING);
case ESCALATED -> Set.of(PENDING);
```

更新 `NotificationRetryTest.stateMachineAllowsOnlyDefinedTransitions`：删除「ESCALATED.next() 为空」断言，改为 `canTransitionTo(PENDING)`。

- [ ] **Step 3: Manager register 钉死 + compensate**

`ReportProperties.Critical`：

```java
private String escalationPolicyVersion = "ep-1";
// getter/setter
```

`RuleConfig`：

```java
return new CriticalNotificationManager(
        store,
        properties.getCritical().getMaxNotifyAttempts(),
        properties.getCritical().getEscalationPolicyVersion());
```

`register` 构造 Outbox 时写入 `this.escalationPolicyVersion`。  
`save(...)` 复制 `row.escalationPolicyVersion()`，永不覆盖。

```java
public CriticalNotificationOutboxRow compensate(String outboxId, boolean force) {
    CriticalNotificationOutboxRow row = require(outboxId);
    NotificationStatus current = NotificationStatus.valueOf(row.notificationStatus());
    return switch (current) {
        case PENDING -> row;
        case ESCALATED -> save(row, NotificationStatus.PENDING, 0, null, row.lastErrorCode(),
                row.deliveredAt(), row.acknowledgedAt());
        case FAILED, RETRYING -> {
            if (!force) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "仍在重试中，需 force 才能补偿");
            }
            yield save(row, NotificationStatus.PENDING, 0, null, row.lastErrorCode(),
                    row.deliveredAt(), row.acknowledgedAt());
        }
        case ACCEPTED, ACKNOWLEDGED, SENDING, PENDING_REVIEW, DETECTED ->
                throw new BusinessException(ErrorCode.PARAM_INVALID, "当前状态不可补偿: " + current);
    };
}
```

- [ ] **Step 4: 单测**

断言：新 register 的 `escalationPolicyVersion` == 配置值；`save` 后字段不变；`compensate(ESCALATED)` → PENDING attempt=0；FAILED 无 force 抛错。

Run:

```powershell
$env:JAVA_HOME = "C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
mvn -B -pl report-interpreter-service -am test "-Dtest=NotificationRetryTest,RuleMappersXmlTest,JobCompletedVsArchiveTest" "-Dsurefire.failIfNoSpecifiedTests=false"
```

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git commit -m "feat: 危急 Outbox 钉死 escalationPolicyVersion 并支持补偿迁移"
```

---

### Task 2: Fake / Http Sender 装配

**Files:**
- Create: `…/infrastructure/critical/FakeCriticalNotificationSender.java`
- Create: `…/infrastructure/critical/HttpCriticalNotificationSender.java`
- Create: `…/config/CriticalNotificationConfig.java`
- Modify: `ReportProperties.Critical`（senderAdapter + nested Http）
- Test: `…/HttpCriticalNotificationSenderTest.java`（WireMock，CC-2 单元层）

**Interfaces:**
- Consumes: `CriticalNotificationSender`, `CriticalNotificationMessage`, `DeliveryResult`
- Produces: `@Bean CriticalNotificationSender` 按 `report.critical.sender-adapter`

- [ ] **Step 1: 配置字段**

```java
private String senderAdapter = "fake"; // fake | http
private final Http http = new Http();
// Http: baseUrl, connectTimeoutMs=2000, readTimeoutMs=5000
```

- [ ] **Step 2: Fake**

```java
public final class FakeCriticalNotificationSender implements CriticalNotificationSender {
    @Override
    public DeliveryResult send(CriticalNotificationMessage message) {
        return DeliveryResult.ok();
    }
}
```

- [ ] **Step 3: Http**

使用 `HttpClient` POST `baseUrl`，body 为强类型 JSON（可用 record 序列化：outboxId/eventId/reportId/canonicalCode/criticalLevel/deliveryChannel/idempotencyKey）。  
Header：`Idempotency-Key: {idempotencyKey}`。  
2xx → `DeliveryResult.ok()`；否则 / 异常 → `DeliveryResult.failed("HTTP_" + code)` 或 `HTTP_TIMEOUT` / `HTTP_ERROR`。  
日志只打 outboxId / status / errorCode，不打患者数据。

装配期：`sender-adapter=http` 且 `base-url` 空白 → `IllegalStateException`（对齐 LLM 配置）。

- [ ] **Step 4: Config**

```java
@Configuration
public class CriticalNotificationConfig {
    @Bean
    public FakeCriticalNotificationSender fakeCriticalNotificationSender() { ... }

    @Bean
    public HttpClient criticalNotifyHttpClient(ReportProperties properties) { ... }

    @Bean
    public HttpCriticalNotificationSender httpCriticalNotificationSender(...) { ... }

    @Bean
    @Primary
    public CriticalNotificationSender criticalNotificationSender(
            ReportProperties properties,
            FakeCriticalNotificationSender fake,
            HttpCriticalNotificationSender http) {
        if ("http".equalsIgnoreCase(properties.getCritical().getSenderAdapter())) {
            // base-url 校验
            return http;
        }
        return fake;
    }
}
```

- [ ] **Step 5: WireMock 单测**

2xx → ok；500 → failed；验证请求含 idempotencyKey。

Run: `mvn -B -pl report-interpreter-service -am test "-Dtest=HttpCriticalNotificationSenderTest"`

- [ ] **Step 6: Commit**

```bash
git commit -m "feat: 装配危急通知 Fake/Http Sender"
```

---

### Task 3: internal dispatch-due / compensate API

**Files:**
- Create: `report-interpreter-api/.../req/CriticalDispatchDueReq.java`
- Create: `report-interpreter-api/.../req/CriticalCompensateReq.java`
- Create: `report-interpreter-api/.../res/CriticalNotificationOutboxRes.java`
- Create: `report-interpreter-api/.../res/CriticalDispatchDueRes.java`
- Modify: `CriticalNotificationService.java`
- Create: `…/controller/InternalCriticalNotificationController.java`
- Test: `CriticalChannelDispatchTest.java`（CC-1/CC-4）

**Interfaces:**
- `CriticalDispatchDueReq(Integer limit)` — null/缺省按 50，上限可夹到合理值（如 1..200）
- `CriticalCompensateReq(boolean force)`
- `CriticalNotificationOutboxRes(outboxId, eventId, notificationStatus, deliveryChannel, attemptCount, escalationPolicyVersion, lastErrorCode)`
- `CriticalDispatchDueRes(List<CriticalNotificationOutboxRes> items)`

- [ ] **Step 1: Service 注入 defaultSender**

```java
private final CriticalNotificationSender defaultSender;

@Transactional
public List<CriticalNotificationOutboxRow> dispatchDue(Instant now, int limit) {
    return manager.dispatchDue(now, limit, defaultSender);
}

@Transactional
public CriticalNotificationOutboxRow compensate(String outboxId, boolean force) {
    return manager.compensate(outboxId, force);
}
```

保留带 `sender` 参数的重载供测试。

- [ ] **Step 2: Controller**

```java
@RestController
@RequestMapping("/internal/report/critical/notifications")
public class InternalCriticalNotificationController {
    @PostMapping("/dispatch-due")
    public Result<CriticalDispatchDueRes> dispatchDue(@RequestBody(required = false) CriticalDispatchDueReq req) { ... }

    @PostMapping("/{outboxId}/compensate")
    public Result<CriticalNotificationOutboxRes> compensate(
            @PathVariable String outboxId, @RequestBody CriticalCompensateReq req) { ... }
}
```

- [ ] **Step 3: MockMvc 测试（CC-1 / CC-4）**

1. 注册 deliverable 危急（或走真实规则金标报告）→ Outbox PENDING  
2. `POST .../dispatch-due` + internal header → code=200，status=ACCEPTED  
3. 人为到 ESCALATED（多次 DOWN dispatch）→ compensate → PENDING；FAILED 无 force → PARAM_INVALID；ACCEPTED → PARAM_INVALID  

Run: `mvn -B -pl report-interpreter-service -am test "-Dtest=CriticalChannelDispatchTest,CriticalAckTest,NotificationRetryTest"`

- [ ] **Step 4: Commit**

```bash
git commit -m "feat: 危急通知 internal dispatch-due 与 compensate"
```

---

### Task 4: CC-2 / CC-3 集成验收

**Files:**
- Create: `CriticalChannelHttpIT.java` 或扩展 Task2/3 测试
- Create: `CriticalPolicyPinTest.java`（若 Task1 未覆盖配置变更不改写）

- [ ] **Step 1: CC-2**

用 `@DynamicPropertySource` 或测内直接 `HttpCriticalNotificationSender` + WireMock：  
一次 200 → ACCEPTED；连续 5xx 至 `maxNotifyAttempts` → ESCALATED。

- [ ] **Step 2: CC-3**

register 后改 `ReportProperties` 内存值（或第二 Manager 实例不同 version）→ 旧行 policy 不变；新行用新 version。

- [ ] **Step 3: Commit**

```bash
git commit -m "test: critical-channel Http 与 policy 钉死验收"
```

---

### Task 5: 全量回归合入（CC-5 / CC-6）

- [x] **Step 1: verify**

```powershell
$env:JAVA_HOME = "C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
mvn -B verify
```

Expected: BUILD SUCCESS；记录 Tests run 总数。

- [x] **Step 2: 文档**

- `CHANGELOG.md` Unreleased：critical-channel 一条  
- `docs/工程/分支与版本.md`：管线标记 kb-release 后 critical-channel 已合入 + 测数  
- Spec §8：勾选计划一致 / verify / 合入  

- [ ] **Step 3: 合入并推送**

```bash
git checkout feature-V1.0-20261120
git merge --no-ff feature-V1.0-20261120-critical-channel -m "merge: 合入 critical-channel 任务分支"
git push -u origin feature-V1.0-20261120
git push -u origin feature-V1.0-20261120-critical-channel
```

- [ ] **Step 4: Commit 文档（若在版本线）**

```bash
git commit -m "docs: 标记 critical-channel 已合入版本线"
```

---

## 完成定义

- [x] 规格终冻确认  
- [x] Task 1～5 完成；verify 绿（370）  
- [ ] 合入版本线；**不**宣称临床放行  

## Spec coverage（自检）

| Spec | Task |
| --- | --- |
| Fake/Http Sender + 装配期 base-url | T2 |
| escalation_policy_version 钉死 | T1 / T4 |
| dispatch-due / compensate 策略 | T1 / T3 |
| CC-1～CC-4 | T3 / T4 |
| CC-5～CC-6 回归合入 | T5 |
| 无 @Scheduled / 无 fan-out / 不打 V1.0.0 | 全程约束 |
