# 临床放行 · kb-release 设计

| 项 | 内容 |
| --- | --- |
| 状态 | **已终冻（方案 A · internal-token）** |
| 评审 | 架构 / 数据流 / 错误与配置分段确认 |
| 日期 | 2026-12-02 |
| 基线 | `feature-V1.0-20261120`（含 real-parse / clinical-facts / real-llm） |
| 版本线 | `feature-V1.0-20261120` |
| 任务分支 | `feature-V1.0-20261120-kb-release` |
| 上位方案 | `docs/superpowers/specs/2026-11-18-AI报告解读企业级完整方案-design.md` §8.1 |
| 规范 | `docs/工程/企业规范对齐.md` |
| 计划 | `docs/superpowers/plans/feature-V1.0-20261202-kb-release.md` |

## 0. 企业级平衡原则

1. **架构不大改**：沿用 `report_kb_document` / chunk、HybridRecall「仅 PUBLISHED+生效期」；补发布闸门与审计。  
2. **审定与灌库分离**：`reseed` 灌夹具；**生产发布须 `publish`**，不靠改 JSON 冒充审核。  
3. **历史不改写**：撤回不改已落解读正文与钉死 `kbVersion`；仅标记 `evidenceWithdrawn`。  
4. **不做一次做满**：CMS UI、staff 角色、向量索引实装、多环境同步。  
5. **kb-release ≠ 临床放行**。

---

## 1. 背景与目标

现状：仅有 classpath `reseed`；状态字段已有 DRAFT/PUBLISHED/RETIRED，但无显式发布/撤回 API 与审核审计。

本分支目标：internal 发布/撤回闭环 + 审计可追溯 + 撤回后检索不可见 + 历史解读可标依据已撤回。

## 2. 范围

### 2.1 本分支做

- 状态机：`DRAFT → PUBLISHED → RETIRED`（非法跃迁拒绝）。  
- `POST /internal/report/kb/documents/{docId}/publish`  
- `POST /internal/report/kb/documents/{docId}/retire`  
- 审计表 `report_kb_review_event`（或等价）。  
- 解读视图：`evidenceWithdrawn`（钉死 evidence 对应文档现为 RETIRED）。  
- 验收测 + `mvn verify` 绿。

### 2.2 本分支明确不做

| 项 | 处理 |
| --- | --- |
| staff JWT / KB_PUBLISHER 角色 | **后置**；本版仅 internal-token |
| CMS / 编辑 UI | **不做** |
| 向量索引创建 / 缓存总线 | **不做**（检索已按 status 过滤） |
| 新平台 ErrorCode | **默认不做** |
| critical-channel / archive-his / shadow-gate | 后续 |

### 2.3 仍禁止

`Map` 契约；SQL 非 XML；成功非 `code=200`；撤回改写历史解读正文。

---

## 3. 架构

```text
reseed (classpath) → upsert 文档/分片（可为 DRAFT）
  → publish(docId, reviewedBy, reviewNote)
       → 校验 DRAFT + 就绪 → PUBLISHED + 审计 PUBLISH
  → HybridRecall 仅 PUBLISHED ∩ 生效期
  → retire(docId, reviewedBy, reviewNote[, reason])
       → PUBLISHED → RETIRED + 审计 RETIRE
  → 历史解读详情：evidence 文档已 RETIRED → evidenceWithdrawn=true
```

鉴权：与 `/internal/report/kb/reseed` 相同（internal-token）。

---

## 4. 数据流

见已确认评审：publish / retire / 历史标记。  
幂等：对已是目标状态的操作 → 成功 no-op（仍可记审计或跳过，实现择一并测死）。

## 5. 持久化

### 5.1 文档

沿用 `report_kb_document.status`；可选冗余最近审核人/时间（非必须，以事件表为准）。

### 5.2 审计表 `report_kb_review_event`

```text
eventId, docId, action(PUBLISH|RETIRE), fromStatus, toStatus,
reviewedBy, reviewNote, reason?, createdAt
```

Mapper XML；禁 Map。

## 6. 错误与配置

| 场景 | 码 |
| --- | --- |
| 文档不存在 | PARAM_INVALID |
| 非法跃迁 | PARAM_INVALID |
| 缺审核字段 | PARAM_MISSING |
| 未就绪（无分片/无生效期） | PARAM_INVALID |
| KB 空且不允许降级 | 4104（既有） |

可选配置：`report.kb.require-draft-before-publish`（默认 true；测试可关）。

## 7. 验收（KR）

| ID | 内容 |
| --- | --- |
| KR-1 | DRAFT 不可召回；publish 后可召回 |
| KR-2 | retire 后不可召回 |
| KR-3 | 非法跃迁 / 缺审核人失败 |
| KR-4 | 审计事件可按 docId 查询 |
| KR-5 | 历史解读 `evidenceWithdrawn`；正文与 kbVersion 不改写 |
| KR-6 | `mvn -B verify` 全绿 |

## 8. 实施顺序

1. 审计表 + Mapper/Store  
2. publish / retire 领域服务 + Controller  
3. HybridRecall 回归（KR-1/2）  
4. evidenceWithdrawn 接线（KR-5）  
5. 全量回归  

## 9. 完成定义

- [x] 本文终冻  
- [x] 计划一致  
- [x] KR-1～KR-6 + verify 绿（356）  
- [x] 合入版本线；不打 `V1.0.0`  

## 10. 后续

`critical-channel` → `archive-his` → `ops-hardening` → `shadow-gate`
