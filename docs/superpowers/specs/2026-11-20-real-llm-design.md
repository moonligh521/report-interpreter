# 临床放行 · real-llm 设计

| 项 | 内容 |
| --- | --- |
| 状态 | **已终冻（方案 A · OpenAI 兼容）** |
| 评审 | 架构 / 数据流 / 错误与配置分段确认 |
| 日期 | 2026-11-20 |
| 基线 | `feature-V1.0-20261120`（含 real-parse、clinical-facts） |
| 版本线 | `feature-V1.0-20261120` |
| 任务分支 | `feature-V1.0-20261120-real-llm` |
| 上位方案 | `docs/superpowers/specs/2026-11-18-AI报告解读企业级完整方案-design.md` §8 |
| 规范 | `docs/工程/企业规范对齐.md` |
| 前序 | `real-parse` / `clinical-facts` |
| 计划 | `docs/superpowers/plans/feature-V1.0-20261120-real-llm.md` |

## 0. 企业级平衡原则

1. **架构不大改**：沿用 `InterpretationModel` + Guard/Validator/RAG；只加 Http OpenAI 兼容适配。  
2. **Fake 先闭环**：verify 默认 Fake；契约与失败语义不绑死某一厂商。  
3. **Java 锁定数值与危急**：模型只出草稿；改数/改危急/下诊断由 Validator 拦。  
4. **不做一次做满**：多厂商 SDK、token 流式进 SSE、kb-release、换 RAG 底座——本分支不做。  
5. **real-llm ≠ 临床放行**：本分支只证明可切换真实 LLM 出草稿且 Guard 主权不变。

---

## 1. 背景与目标

现状：`FakeInterpretationModel` 确定性模板驱动 Guard 回归；无真实 HTTP 模型适配。

本分支目标：可配 `http-openai` 调用 OpenAI 兼容 `POST /v1/chat/completions`，将 JSON 草稿映射为 `DraftBlock[]`；失败不外发、不回滚危急；P0～clinical-facts 回归不回退。

## 2. 范围

### 2.1 本分支做

- `HttpOpenAiInterpretationModel`（OpenAI 兼容 chat completions）。  
- 配置：`report.interpretation.model-adapter` = `fake` | `http-openai`；`llm.*`。  
- 请求携带钉死 `promptVersion` + 结构化事实摘要 + 允许的 evidence id（禁整份 PDF/原文灌进 prompt）。  
- 响应：assistant 内容为 **JSON 草稿数组** → 强类型 `DraftBlock`（禁 Map）。  
- WireMock：200 / 超时 / 5xx / 坏 JSON / 非法块。  
- 装配切换；默认 Fake；全量 `mvn verify` 绿。

### 2.2 本分支明确不做

| 项 | 处理 |
| --- | --- |
| 自研 native-json 第二协议 | **不做**；仅 OpenAI 兼容 |
| 多厂商专用 SDK | **不做** |
| Token 流式推入 SSE | **不做**；仍块级 Guard 后推送 |
| kb-release / critical-channel / archive-his / shadow-gate | 后续 |
| 新平台 ErrorCode | **默认不做**；复用 4104 / 4107 |

### 2.3 仍禁止

`Map` 契约；SQL 非 XML；模型绕过 Guard 外发；LLM 失败回滚危急 DETECTED；无依据下诊断。

---

## 3. 架构

```text
解读入口（钉死 kb/rule/prompt/parser 版本）
  → Hybrid RAG → InterpretationContext
  → InterpretationModel.generate(ctx, attempt)
       ├─ FakeInterpretationModel          （默认 verify）
       └─ HttpOpenAiInterpretationModel    （可配）
            → POST {baseUrl}/v1/chat/completions
            → 解析 JSON drafts → List<DraftBlock>
  → InterpretationOutputGuard（块级 + 报告级）
       → VALID → SSE / 落可见内容
       → RETRYABLE → 有限重试
       → 降级 / ERROR（既有策略）
```

危急事件独立于本链；LLM/Guard 失败不得回滚已 `DETECTED`。

---

## 4. 数据流

1. 组装 `InterpretationContext`（事实、规则结论、KB 证据、钉死版本）。  
2. Http 适配构建 messages：system（角色边界 + 输出 JSON schema 说明）+ user（事实摘要、evidenceIds、`promptVersion`）。  
3. 调用 chat completions；`response_format` 或 prompt 约束为 JSON object/array。  
4. 解析为 `List<DraftBlock>`；字段对齐既有 record。  
5. Guard 校验；仅通过内容外发。

---

## 5. 响应契约（草稿 JSON）

Assistant 内容解析为目标形状（示例语义，禁自由 Map 扩展）：

```text
DraftsResponse
  drafts: DraftBlock[]
    blockId, claimType, indicatorCode, claimedStatus,
    claimedValue?, claimedUnit?, text, evidenceIds[]
```

- 缺必填 / 未知 enum / 非数组 → `CONTRACT` 失败。  
- `evidenceIds` 必须 ⊆ 上下文已召回集合（或空）；越权引用由 Validator/Guard 拒绝。

---

## 6. 错误与配置

### 6.1 错误

| 场景 | 对外/编排 | 对内 |
| --- | --- | --- |
| 超时 / 5xx / 网络 | 本轮失败 → 重试/降级；耗尽 → **4107**（或既有解读失败路径） | TIMEOUT / HTTP_5xx |
| 坏 JSON / 契约 | 同上 | BAD_JSON / CONTRACT |
| 改数、改危急、诊断词 | **4107** / CONFLICT / SAFETY | 块级原因 |
| KB 空且不允许降级 | **4104**（既有） | — |
| `http-openai` 缺 baseUrl | 启动失败或配置错 | — |

不映射 4102。

### 6.2 配置

```yaml
report:
  interpretation:
    model-adapter: fake          # fake | http-openai
    allow-degraded: true
    max-attempts: 2
    llm:
      base-url: ""
      api-key: ""
      model: "gpt-4o-mini"
      connect-timeout-ms: 2000
      read-timeout-ms: 30000
      prompt-version: "prompt-v1"
      max-completion-tokens: 2048
```

api-key 仅配置/环境变量；日志脱敏。

---

## 7. 与既有组件衔接

| 组件 | 变化 |
| --- | --- |
| `InterpretationModel` | 不变；新增 Http 实现 |
| `FakeInterpretationModel` | 保留为默认 `@Primary`（或按配置切换） |
| `InterpretationConfig` / `ReportProperties.Interpretation` | 装配 + `llm` 子配置 |
| Guard / Validator / RAG | **行为不改**（补 Http 契约测） |
| 追问 `ReportQuestionService` | 共用同一 Model Bean |

---

## 8. 验收（RL）

| ID | 内容 |
| --- | --- |
| RL-1 | Fake 默认；既有解读/Guard 回归不回退 |
| RL-2 | Http 200 合法 JSON → DraftBlock → Guard 可走通（WireMock） |
| RL-3 | 超时/5xx/坏 JSON/非法块 → 不外发假成功 |
| RL-4 | 模型改数/改危急 → Validator 拒绝（4107 路径） |
| RL-5 | `promptVersion` 进请求可审计；禁 Map；verify 不连真网 |
| RL-6 | `mvn -B verify` 全绿 |

## 9. 实施顺序

1. 扩展 `ReportProperties.Interpretation.llm` + 装配开关  
2. 冻结草稿 JSON 契约单测  
3. `HttpOpenAiInterpretationModel` + WireMock（RL-2/RL-3）  
4. 改数/危急对抗用例（RL-4）  
5. 全量回归（RL-1/RL-5/RL-6）  

**先契约与 Fake 装配确认，再 Http。**

## 10. 完成定义

- [x] 本文终冻（分段确认）  
- [x] 计划与本文顺序一致  
- [x] RL-1～RL-6 + `mvn -B verify` 全绿（351）  
- [x] 合入 `feature-V1.0-20261120`；**不**打 `V1.0.0`；不宣称临床放行  

## 11. 后续

`kb-release` → `critical-channel` → `archive-his` → `ops-hardening` → `shadow-gate`
