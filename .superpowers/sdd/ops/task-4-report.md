# Task 4 完成报告：OH 集成验收 + 全量合入（OH-1/2/6）

## 状态

已完成 Task 4。ops-hardening 已通过全量验收，合入并推送
`feature-V1.0-20261120`；任务分支也已推送。未打 `V1.0.0`，未合入 `master`，
不宣称临床放行。

## 集成验收

- 新增 `OpsHardeningScheduleIT`，使用 `@SpringBootTest`、
  `@DynamicPropertySource` 开启危急/档案两路调度。
- 未引入 Awaitility；测试直接调用 `CriticalOutboxScheduler.pollCritical()` 与
  `ArchiveOutboxScheduler.pollArchive()`。
- OH-1：使用 `rules-critical-k.lab.txt` 生成危急 PENDING，轮询后断言
  `ACCEPTED`。
- OH-2：使用 `rag-alt-high.lab.txt` 的 MATCHED 路径生成档案 PENDING，轮询后断言
  `SUCCESS`。
- 聚焦验证：2 tests，0 failures，0 errors，BUILD SUCCESS。

## 全量验证

JDK：
`C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1`

命令：

```powershell
mvn -B verify
```

结果：

- Tests run: **398**
- Failures: **0**
- Errors: **0**
- Skipped: **0**
- Reactor 三模块全部 SUCCESS，BUILD SUCCESS。
- 合入版本线并完成 M2 文档提交后再次执行同一命令，仍为 398 tests、
  0 failures、0 errors、BUILD SUCCESS。

## 提交与合入

- `b1346eb test: ops-hardening 调度集成验收`
- `dc624dc docs: 记录 ops-hardening 全量验收通过`
- `30249aa merge: 合入 ops-hardening 任务分支`
- `3f5b618 docs: 标记 ops-hardening 已合入版本线`

## 文档状态

- `CHANGELOG.md` Unreleased 已加入 ops-hardening，并保留“不等于临床放行”说明。
- Spec §8 的 OH-1～OH-6、verify 与合入项均已勾选。
- `docs/工程/V1.0后续步骤清单.md` 已将 M2 标记为已合入，基线更新为
  398 tests，下一里程碑为 M3 shadow-gate。
- `docs/工程/分支与版本.md` 已加入 ops-hardening 合入状态。

## 推送证据

- `feature-V1.0-20261120`：远端由 `e29ba00` 推进到合并提交 `30249aa`，
  再推进到文档提交 `3f5b618`。
- `feature-V1.0-20261120-ops-hardening`：新建远端分支并推送至 `dc624dc`。

## 关注事项

- M2 完成不代表临床放行；shadow-gate 与人工批准仍未完成。
- 未创建或推送 `V1.0.0` 标签，未操作 `master`。
- 生产多实例仍按规格约定单调度副本；SSE live tail / Redis 明确后置。
- 工作区原有未跟踪的 `.superpowers/sdd` 协作文件未纳入提交；本报告作为协调产物留在工作区。

## Important Finding 修复（2026-12-08）

- 将危急通知与档案调度的测试固定延迟从 1 小时缩短为 100ms。
- 危急通知与档案断言均改为最多 10 次的有界轮询：每次调用对应的
  `pollCritical()` / `pollArchive()` 后重新读取状态，分别在
  `ACCEPTED` / `SUCCESS` 时终止并断言。
- 未新增 Awaitility 依赖。

JDK 21 聚焦验证：

```powershell
$env:JAVA_HOME="C:\Users\m1860\.jdks\jdk-21.0.13.0.2+1"
$env:Path="$env:JAVA_HOME\bin;"+$env:Path
mvn -B -pl report-interpreter-service -am "-Dtest=OpsHardeningScheduleIT" `
  "-Dsurefire.failIfNoSpecifiedTests=false" test
```

结果：`OpsHardeningScheduleIT` 共 2 tests，0 failures，0 errors，
0 skipped；三模块 reactor 均为 SUCCESS，BUILD SUCCESS。
