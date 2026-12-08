# feature-V1.0-20261120-real-llm Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 可配 OpenAI 兼容 HTTP 解读模型出草稿；默认 Fake；Guard 主权与 fail-closed 不变。

**Architecture:** 方案 A：`HttpOpenAiInterpretationModel` → `/v1/chat/completions`；JSON → `DraftBlock[]`；超时/5xx/契约失败不外发；不回滚危急。

**Tech Stack:** JDK 21、Spring Boot 4.1.1、Java HttpClient、WireMock、既有 Guard/Validator。

**Spec:** `docs/superpowers/specs/2026-11-20-real-llm-design.md`

## Global Constraints

- 禁 Map；SQL→xml；成功 `code=200`
- 模型只出草稿；改数/改危急 → 4107；不映射 4102；不回滚危急 DETECTED
- verify 默认 Fake，不连真 LLM
- real-llm ≠ 临床放行；不打 `V1.0.0`

---

## File map（增量）

| Path | 职责 |
| --- | --- |
| `ReportProperties.Interpretation` + `Llm` | `model-adapter` / llm 超时与密钥 |
| `config/InterpretationModelConfig.java`（或扩 InterpretationConfig） | Fake vs Http 装配 |
| `infrastructure/model/HttpOpenAiInterpretationModel.java` | OpenAI 兼容适配 |
| `infrastructure/model/LlmDraftsResponse.java` 等 | 强类型解析 DTO |
| `HttpOpenAiInterpretationModelTest.java` | WireMock RL-2/RL-3 |
| `RealLlmAcceptanceTest.java`（可选） | RL 命名验收 |
| `application.yml` / `application-test.yml` | 默认 fake |

---

### Task 1: 配置与装配开关

- [x] `model-adapter` + `llm.*` 属性；测试默认 fake
- [x] Bean：`InterpretationModel` 按配置选 Fake / Http（Http 可先空壳抛「未实现」仅在切到 http 时）
- [x] Commit: `feat: 增加 interpretation model-adapter 配置`

### Task 2: 冻结草稿 JSON 契约

- [x] 单测：合法 JSON ↔ `List<DraftBlock>`；缺字段/未知 enum 失败；禁 Map
- [x] 解析工具类（供 Http 适配复用）
- [x] Commit: `feat: 冻结 LLM 草稿 JSON 契约`

### Task 3: HttpOpenAiInterpretationModel

- [x] messages 含 `promptVersion`、事实摘要、evidenceIds
- [x] WireMock 200 → DraftBlock
- [x] 超时 / 5xx / 坏 JSON → 受检失败（供 Guard 消费，不静默空成功）
- [x] Commit: `feat: 增加 OpenAI 兼容 InterpretationModel`

### Task 4: 对抗与 Guard 路径（RL-4）

- [x] WireMock 返回改数/改危急草稿 → Validator/Guard 拒绝（4107 路径）
- [x] Commit: `test: real-llm 改数危急对抗`

### Task 5: 全量回归（RL-1/5/6）

- [x] RL 命名测试齐；`mvn -B verify` 全绿
- [x] 更新分支文档、CHANGELOG Unreleased
- [x] 合入 `feature-V1.0-20261120` 并推送（不打 V1.0.0）
- [x] Commit: `test: real-llm 回归与文档状态`

---

## 完成定义

- [x] 规格终冻确认  
- [x] Task 1～5 完成；verify 绿（351）  
- [x] 合入版本线；**不**宣称临床放行  

## 执行入口

实现时用 **subagent-driven-development** 或 **executing-plans**，按 Task 勾选推进。
