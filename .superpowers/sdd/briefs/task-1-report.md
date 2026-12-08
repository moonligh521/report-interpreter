# Task 1 Report: 配置与 Fake/Http 装配（archive-his）

**Status:** DONE  
**Branch:** `feature-V1.0-20261120-archive-his`  
**Commit:** (see git after commit) — `feat: 装配档案 Outbox Fake/Http Sender`  
**Date:** 2026-12-08

## What shipped

档案 Outbox 按 `report.archive.sender-adapter` 装配 `@Primary ArchiveSender`：默认 **fake** 委托 `ArchiveConsumer::deliver`（非 no-op）；**http** 走 `HttpArchiveSender` POST `ArchiveOutboxMessageV2`。未知 adapter 与 http 且 `base-url` 空白在装配期 `IllegalStateException`。未实现 `dispatch-due`（Task 2）。

## Files changed

| File | Change |
|------|--------|
| `ReportProperties.Archive` | `senderAdapter=fake` + nested `Http`（baseUrl=""、connect 2000、read 5000） |
| `ArchiveConfig.java` | `archiveHttpClient`、`httpArchiveSender`、`@Primary archiveSender` |
| `HttpArchiveSender.java` | POST JSON V2；`Idempotency-Key=eventId`；2xx / `HTTP_*`；raw query URI |
| `HttpArchiveSenderTest.java` | AH-2 单元：2xx、500、timeout、Idempotency-Key、`%26` query、Instant 指标 |
| `ArchiveConfigTest.java` | AH-3：默认 fake、未知 adapter、http 无/有 base-url |

## Behavior (as specified)

- Fake = `consumer::deliver`（MATCHED 才落地，与既有 consumer 一致）。
- Http：body 强类型 `ArchiveOutboxMessageV2`（无 Map）；日志仅 eventId / reportId / status / errorCode。
- URI 空 path 补 `/` 时用 `getRawQuery()`，保留 `%26`。
- `HttpClient` bean 名 `archiveHttpClient`，不与 `criticalNotifyHttpClient` 冲突。

## Tests

Command:

```powershell
$env:JAVA_HOME = "C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
mvn -B -pl report-interpreter-service -am test "-Dtest=HttpArchiveSenderTest,ArchiveConfigTest,ArchiveCompensateIT,ArchiveSchemaV2Test,ArchiveBlockedByIdentityTest" "-Dsurefire.failIfNoSpecifiedTests=false"
```

Result: **BUILD SUCCESS** — Tests run: **20**, Failures: 0, Errors: 0, Skipped: 0  
(JDK 21.0.13 via JAVA_HOME)

## Self-review

- 无 `Map`；无 `dispatch-due` controller。
- Fake 不是空实现。
- 镜像 Critical 装配：未知 adapter 禁止 silent Fake；http 校验 base-url。
- 裸 `ObjectMapper` 无法序列化 `IndicatorDto.reportTime`（无 jsr310）；Sender 对 `Instant` 注册 ISO 字符串 serializer，并有单测覆盖。`PayloadJson.findAndRegisterModules()` 同样失败。
- 日志无 outboxId 字段（V2 仅 eventId），以 eventId 作为幂等键与日志主键。

## Concerns

1. `application.yml` 未声明 `report.archive.sender-adapter` / `http.*`（依赖 Java 默认值）。  
2. AH-2 全链路 PENDING→SUCCESS / 耗尽 DEAD 留给 Task 3 集成。  
3. `HttpArchiveSender` 与 `archiveSender` 均为 `ArchiveSender` 候选，依赖 `@Primary`。
