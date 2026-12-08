# Task 2 实施报告：指标与 WARN 钩子（OH-4）

## 状态

已完成 Task 2，未实现 Task 3/4，未改变 Outbox 状态机、Sender 语义、SQL 或 API。

## 实现

- 新增 `OutboxDispatchObserver` Spring Bean，并注入危急/档案两个 Scheduler。
- 每条 `dispatchDue` 返回行递增 `report.outbox.dispatch`：
  - `channel=critical|archive`
  - `status=<小写枚举名>`
- 危急 `ESCALATED` 和档案 `DEAD` 输出指定格式 WARN。
- 危急 WARN 通过事件仓储解析 `reportId`；档案 WARN 使用 `eventId`。
- 未使用 `Map` / `HashMap` 聚合。

## 测试

按 TDD 完成 observer 和 scheduler wiring：

- RED：observer 类缺失；scheduler 三参数构造器缺失。
- GREEN：`OutboxDispatchObserverTest`、`OutboxSchedulersTest` 通过。
- 最终验证（JDK 21）：
  - `mvn -pl report-interpreter-service -am "-Dtest=OutboxDispatchObserverTest,OutboxSchedulersTest,ReportInterpreterApplicationTest" "-Dsurefire.failIfNoSpecifiedTests=false" test`
  - 结果：7 tests，0 failures，0 errors，BUILD SUCCESS。
- IDE lint：修改的 5 个 Java 文件无诊断。
- `git diff --check`：通过。

## 自审

- 指标名称、tag key/value、终态判断、WARN 模板和业务引用均符合 brief。
- 非终态 `ACCEPTED` / `SUCCESS` 只计数、不告警；测试已覆盖。
- disabled 默认值未修改；禁用时 service/observer 均无调用。
- dispatch 抛异常时 observer 不调用，原有 scheduler 异常隔离保持不变。

## 关注点

原实现因危急 Outbox 行不含 `reportId` 而在 `ESCALATED` 时查询事件；该关注点已由下述 review finding 修复取代。

## Important review finding 修复（2026-12-08）

- 危急 `ESCALATED` WARN 的 `ref` 改用 Outbox 行内 `eventId`，移除二次事件仓储查询与 `orElseThrow`。
- `OutboxDispatchObserver` 不再依赖 `CriticalEventStore`；事件缺失不会阻止 WARN，也不会中断后续行计数。
- 回归测试不再 mock 事件仓储，并验证 `ESCALATED` 后的行仍会被计数。
- 测试命令（JDK 21）：
  - `$env:JAVA_HOME="C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"; $env:Path="$env:JAVA_HOME\bin;"+$env:Path; mvn -pl report-interpreter-service -am "-Dtest=OutboxDispatchObserverTest,OutboxSchedulersTest" "-Dsurefire.failIfNoSpecifiedTests=false" test`
  - 结果：6 tests，0 failures，0 errors，BUILD SUCCESS。
