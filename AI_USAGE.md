# AI_USAGE.md — AI 工具使用与验证记录

## 一、用了哪些 AI 工具

| 工具 | 用途 |
|---|---|
| Qoder IDE 内置 AI Agent（本仓库开发全程） | 方案讨论、代码生成（后端规则引擎/获取层/编排/前端页面）、单测与 e2e 脚本编写、代码审查 |
| 阿里云 DashScope · qwen-plus（产品内集成） | 体检报告中的"AI 接入建议"（OpenAI 兼容协议 `/compatible-mode/v1/chat/completions`） |

产品内 AI 调用方式：后端将**已打码**的体检摘要（总分、维度得分、Top30 发现）作为 user prompt，
system prompt 约束输出为中文 Markdown 三段式（总体评价/主要风险/接入建议，≤300 字）；
无 Key 或调用失败时自动降级为规则化建议（`AiAdvice.source = RULE_FALLBACK / DISABLED`），报告永远完整。

## 二、如何验证 AI 输出

1. **单元测试（11 例，`mvnw test` 全绿）**：覆盖密钥命中与打码、`.env.example` 与占位符口令豁免、
   GitHub Actions `/home/runner` 路径豁免、健康 README 不扣分、评分封顶逻辑、URL 多形态解析。
   规则类代码全部以"测试先跑、真仓再验"的方式验收。
2. **端到端真仓验证（`e2e.ps1`）**：对 `spring-projects/spring-petclinic`（健康仓，期望高分）与
   `octocat/Hello-World`（空壳仓，期望低分且命中完整性缺陷）跑完整链路，人工核对评分、维度、
   风险清单与仓库实际情况是否一致；同时核对 AI 建议是否"只谈报告里存在的风险"。
3. **产品内 AI 建议的人工核对**：每次 e2e 输出 qwen-plus 原文，逐条对照报告 JSON 检查有无编造。

## 三、「AI 答错但被我/我们发现」的记录

1. **`IntStream.count()` 类型错误（编译期发现）**
   AI 生成的 `ReadmeRule.depth()` 直接 `return path.chars().filter(...).count();`，
   而 `count()` 返回 `long`、方法签名是 `int`。`mvnw test` 编译报
   "不兼容的类型: 从 long 转换到 int 可能会有损失"，发现后加显式 `(int)` 强转修复。
2. **README 章节正则过严导致误报（e2e 发现）**
   AI 第一版章节正则要求标题**精确等于**关键词（如 `## Installation`）。e2e 跑 spring-petclinic 时，
   其 README 明明有 "Running Pet Clinic locally" 章节却被报"缺少安装/运行说明"，完整性被扣 4 分
   （36/40）。发现后将正则改为"关键词开头 + 允许后续文本"，复验后 petclinic 完整性恢复 40/40、总分 90→94。
3. **qwen-plus 把"满分"读成"风险"（产品内 AI 答错，e2e 发现）**
   Hello-World 的报告中敏感信息维度为满分 25/25（即无风险），但 qwen-plus 的建议里写出
   "敏感信息高属泄露……存在硬编码字样风险，需紧接排查"——编造了报告中不存在的风险。
   处置：在 system prompt 增加硬约束"维度得分等于满分表示该维度未发现问题，禁止将其描述为风险；
   主要风险只能来自发现列表中的条目"，并复跑 e2e 确认建议只引用真实发现。
   （该条同时说明：产品内 AI 输出必须有规则兜底与 prompt 约束双保险。）

## 四、提示词摘录

产品内 system prompt（`AiAdviceService`）：

> 你是资深平台工程专家，负责评估代码仓库的接入就绪度。请基于体检结果用中文 Markdown 输出，
> 不超过 300 字，包含三部分：## 总体评价、## 主要风险、## 接入建议。不要复述分数计算过程，
> 不要编造报告中不存在的文件。重要：维度得分等于满分表示该维度未发现问题，禁止将其描述为风险；
> 主要风险只能来自发现列表中的条目。

开发期给 Qoder Agent 的任务提示词要点：先讨论方案再动手；按"获取层→规则层→评分→编排→前端→测试"
顺序交付；所有密钥片段必须打码；AI Key 不入库；每完成一层用真仓 e2e 验证一次。
