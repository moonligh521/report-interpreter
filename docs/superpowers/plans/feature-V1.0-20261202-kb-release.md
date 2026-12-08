# feature-V1.0-20261202-kb-release Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** KB 文档经 internal publish/retire 审定发布；审计可追溯；撤回后不可检索；历史解读可标依据已撤回。

**Architecture:** 方案 A：状态机 DRAFT→PUBLISHED→RETIRED；`report_kb_review_event`；HybridRecall 行为不变（只认 PUBLISHED）；详情 `evidenceWithdrawn`。

**Tech Stack:** JDK 21、Spring Boot 4.1.1、MyBatis XML、JUnit/MockMvc。

**Spec:** `docs/superpowers/specs/2026-12-02-kb-release-design.md`

## Global Constraints

- 禁 Map；SQL→xml；成功 `code=200`；仅 internal-token
- 撤回不改写历史解读正文 / 钉死 kbVersion
- kb-release ≠ 临床放行；不打 `V1.0.0`

---

## File map（增量）

| Path | 职责 |
| --- | --- |
| `schema-test.sql` + 生产 DDL 说明 | `report_kb_review_event` |
| `KbReviewEventRow` / Mapper XML / Store | 审计读写 |
| `KbReleaseService` | publish / retire 状态机 |
| `InternalKbController` | 新端点 |
| api req/res | `KbPublishReq` / `KbRetireReq` / 响应 |
| 解读详情装配 | `evidenceWithdrawn` |
| `KbRelease*Test` | KR-1～KR-5 |

---

### Task 1: 审计表与 Store

- [x] 表结构 + Mapper XML + 单测插入/按 docId 列表
- [x] Commit: `feat: 增加 KB 审核事件表`

### Task 2: publish / retire API

- [x] 状态机与校验；Controller + Service
- [x] KR-3 非法跃迁 / 缺字段
- [x] Commit: `feat: 实现 KB publish/retire 内部接口`

### Task 3: 检索可见性（KR-1/2）

- [x] DRAFT 不可召回；publish 后可；retire 后不可
- [x] Commit: `test: KB 发布撤回检索门禁`

### Task 4: evidenceWithdrawn（KR-5）

- [x] 详情/视图：钉死 evidence 文档已 RETIRED → true
- [x] 正文与版本钉死不变
- [x] Commit: `feat: 解读详情标记依据已撤回`

### Task 5: 全量回归（KR-6）

- [x] `mvn -B verify` 全绿；更新 CHANGELOG / 分支文档
- [x] 合入 `feature-V1.0-20261120` 并推送
- [x] Commit: `test: kb-release 回归与文档状态`

---

## 完成定义

- [x] 规格终冻确认  
- [x] Task 1～5 完成；verify 绿（356）  
- [x] 合入版本线；**不**宣称临床放行  
