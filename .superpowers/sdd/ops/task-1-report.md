# Task 1 实施报告：Ops 配置 + 双 Scheduler

## 结果

状态：DONE

已新增进程内双路 Outbox 调度，危急通知与档案调度分别受
`report.ops.critical-dispatch.enabled` 和 `report.ops.archive-dispatch.enabled`
控制。未修改 Outbox 状态机、Sender、身份门禁、API、SQL 或 DDL。

## 实现内容

- `ReportProperties` 新增 `Ops` 与 `Ops.Dispatch`：
  - `enabled`，代码安全默认值为 `false`
  - `fixedDelayMs`，默认 `30000`
  - `limit`，默认 `100`
- 新增 `OpsSchedulingConfig`，通过 `@EnableScheduling` 开启 Spring 调度。
- 新增 `CriticalOutboxScheduler`：
  - 固定延迟配置键为 `report.ops.critical-dispatch.fixed-delay-ms`
  - 启用时调用 `CriticalNotificationService.dispatchDue(Instant.now(), limit)`
  - `limit` 夹紧到 `1..200`
  - 捕获运行时异常，避免调度线程退出
- 新增 `ArchiveOutboxScheduler`：
  - 固定延迟配置键为 `report.ops.archive-dispatch.fixed-delay-ms`
  - 启用时调用 `ArchiveOutboxService.dispatchDue(limit)`
  - `limit` 夹紧到 `1..200`
  - 捕获运行时异常，避免调度线程退出
- `application.yml` 为两路调度配置 `enabled: true`、`fixed-delay-ms: 30000`、
  `limit: 100`。
- `application-test.yml` 明确将两路 `enabled` 设为 `false`。

## 测试

采用测试先行：

1. 先新增 Scheduler 单元测试并运行，因 Scheduler 与 `getOps()` 尚不存在而按预期失败。
2. 完成最小实现后，单元测试通过。
3. 扩展上下文启动测试，确认 Scheduler Bean 可装配且 test profile 两路默认禁用。

覆盖内容：

- 两路禁用时手动触发 poll 方法均不调用 Service。
- 危急调度下界夹紧为 `1`。
- 档案调度上界夹紧为 `200`。
- 调度调用抛出运行时异常时不向调度框架传播。
- Spring test context 正常启动，且两路 test 配置均为禁用。

验证命令（JDK 21.0.13）：

`mvn -pl report-interpreter-service -am "-Dtest=OutboxSchedulersTest,ReportInterpreterApplicationTest,NotificationRetryTest,CriticalChannelDispatchTest,ArchiveHisDispatchTest,OutboxIdempotencyTest,ArchiveOutboxTxTest" "-Dsurefire.failIfNoSpecifiedTests=false" test`

结果：`Tests run: 26, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS`。

IDE lint：修改文件无诊断。

## 自审

CodeRabbit 审查了本任务 8 个相关的未提交实现与测试文件，未发现问题。
人工范围核对确认未进入 Task 2 指标/WARN、Task 3 DDL/文档或 Task 4 集成测试范围。

## 提交

提交信息：`feat: 增加危急与档案 Outbox 定时调度`
