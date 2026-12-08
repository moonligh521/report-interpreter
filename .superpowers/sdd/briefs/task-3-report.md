# Task 3 Report: Http 集成验收（AH-2）

**Status:** DONE  
**Branch:** `feature-V1.0-20261120-archive-his`  
**Commit:** `test: archive-his Http 投递验收`  
**Date:** 2026-12-08

## What shipped

AH-2 集成：真实 MATCHED 报告入队 PENDING 后，用构造的 `HttpArchiveSender` + WireMock 走 `ArchiveOutboxService.dispatch(outboxId, sender)`。一次 HTTP 200 → SUCCESS；连续 5xx 至 `report.archive.max-attempts` → DEAD / `HTTP_500`。未改生产代码。默认 `@Primary` Fake sender 不变。

## Files changed

| File | Change |
|------|--------|
| `ArchiveHisHttpIT.java` | WireMock 200 SUCCESS；5xx 耗尽 DEAD；Idempotency-Key=eventId |

## Behavior (as specified)

- PENDING dispatch + 200 → SUCCESS，`attemptCount=1`，`lastErrorCode=null`。
- 连续 500 至 max-attempts（默认 5）→ DEAD，`lastErrorCode=HTTP_500`，WireMock 收到 max-attempts 次 POST `/`。
- 幂等键为 payload `eventId`（非 outboxId）。
- Http 通道不写 `report_archive_record`（落地仍是 Fake consumer）。

## Tests

Command:

```powershell
$env:JAVA_HOME = "C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
mvn -B -pl report-interpreter-service -am test "-Dtest=ArchiveHisHttpIT" "-Dsurefire.failIfNoSpecifiedTests=false"
```

Result: **BUILD SUCCESS** — Tests run: **2**, Failures: 0, Errors: 0, Skipped: 0  
(JDK 21.0.13 via JAVA_HOME)

- `http200DispatchMarksOutboxSuccess`
- `repeatedHttp5xxUntilMaxAttemptsMarksDead`

## Self-review

- 镜像 `CriticalChannelHttpIT`：本地构造 Sender，不替换 `@Primary` Fake。
- 金标 `rag-alt-high.lab.txt` 保证 MATCHED 入队，避免 IDENTITY_NOT_MATCHED 短路。
- 未测 timeout / 4xx / raw query（Task 1 单测已覆盖）。
- 未测 `dispatchDue` + Http（AH-1 走 Fake）。

## Concerns

1. Http SUCCESS 不落 `report_archive_record`；生产若切 http 需下游 HIS 写库。  
2. IT 依赖完整解读链路，比 Sender 单测慢。  
3. 全量回归留给 Task 4（AH-5 / AH-6）。
