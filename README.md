# Git 仓库接入体检（Repo Health Check）

输入一个公开 GitHub 仓库链接，自动分析并可视化输出 **接入就绪度评分** 与 **主要风险清单**。

48 小时实战题作品 · Spring Boot 3.2 + Java 21 + 原生静态页（零前端构建、零 CDN 依赖）。

## 功能

- **完整性**：README（存在性 / 内容量 / 安装运行章节）、依赖清单（17 种生态 + Node 锁文件检查）、启动脚本（Makefile / Docker / Procfile / mvnw / npm scripts 等）
- **跨平台性**：Windows 专用脚本识别（`.bat` / `.cmd` / `.ps1` / `.vbs`）
- **硬编码路径**：`C:\` 盘符路径、UNC 路径、`/Users/xxx`、`/home/xxx`、`/root/`（GitHub Actions 的 `/home/runner` 自动豁免）
- **密钥与敏感信息**：`.env` 入库、私钥/证书文件、`sk-` / `LTAI` / `AKID` / `AKIA` / `gh*_` / `Bearer` / 键值对口令；报告中所有命中片段**自动打码**
- **可视化报告**：总分仪表盘、四维雷达图、维度得分条、完整性检查单、可过滤风险清单
- **AI 接入建议（加分项）**：阿里云 DashScope（qwen-plus，OpenAI 兼容协议）生成整改建议；无 Key / 调用失败自动降级为规则化建议

## 快速开始

```bash
# 需要 JDK 21
mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
# 打开 http://localhost:8080
```

可选环境变量：

| 变量 | 作用 |
|---|---|
| `GITHUB_TOKEN` | 提升 GitHub API 限流额度（未认证 60 次/小时） |
| `DASHSCOPE_API_KEY` | AI 建议密钥；也可写在 `application-local.properties`（已 gitignore，不入库） |

未配置 AI Key 时工具完全可用，AI 建议栏显示规则化兜底建议。

## API

```
POST /api/analyze   {"repoUrl": "https://github.com/owner/repo"}  -> {"taskId": "..."}
GET  /api/tasks/{id} -> {status: PENDING|RUNNING|DONE|FAILED, stage, report, error}
```

分析为异步任务，前端轮询展示进度阶段（元数据 → 下载归档 → 规则分析 → AI 建议）。

## 架构

```
用户输入 URL
   └─ RepoUrlParser（多形态链接归一化）
       └─ AnalysisService（异步任务 + 报告缓存）
           ├─ GitHubClient：REST 取默认分支/最新 commit（2 次配额）
           │                codeload.github.com 一次下载 tar.gz 全量文件（不占配额）
           │                解压限流：条目数/总字节/单文件三重上限 + zip-slip 防护
           ├─ 规则引擎：6 条 AnalysisRule 实现（四类检测）
           ├─ ScoringService：可解释扣分制评分
           └─ AiAdviceService：DashScope 建议，失败降级规则建议
```

## 评分模型（可解释扣分制）

| 维度 | 权重 | 扣分示例 |
|---|---|---|
| 文档与配置完整性 | 40 | README 缺失 -15 / 过短 -8 / 缺运行章节 -4；依赖清单缺失 -15 / 无锁文件 -3；启动入口缺失 -10 |
| 跨平台性 | 15 | 每个 Windows 专用脚本 -3 |
| 硬编码路径 | 20 | 每处盘符/用户目录路径 -4，/root -2 |
| 密钥与敏感信息 | 25 | .env/私钥入库 -15，明文 Key -12，Bearer/键值对口令 -8 |

维度得分 = max(0, 权重 − 累计扣分)，总分 = 四维之和。
**存在危急级敏感信息时总分封顶 45**（直接判 D 级：高风险·不建议直接接入）。
等级：A ≥85 具备接入条件 / B ≥70 小幅整改后可接入 / C ≥50 建议先整改 / D <50 高风险。

## 更新跟踪设计（题目第 5 条）

- **怎么发现更新**：每份报告绑定 `owner/repo@commitSha`（报告页与 JSON 均标注）。后台定时（或用户点击"刷新"时）调用 `GET /repos/{o}/{r}/commits?sha={branch}&per_page=1` 比对 HEAD SHA，与报告 SHA 不一致即判定有更新。
- **怎么避免全量重算**：报告以 `owner/repo@commitSha` 为键缓存（当前为内存 Map，可平移到 Redis/SQLite）。SHA 未变直接返回缓存；SHA 变化时用 `GET /repos/{o}/{r}/compare/{old}...{new}` 取变更文件列表，**仅对变更文件重跑内容类规则**（硬编码路径/敏感信息），文件清单类规则（完整性/Windows 脚本）用"旧清单 ± diff"增量维护，最后重算评分。
- **报告如何标注所基于的 commit**：报告 JSON 与页面元信息栏含 `commitSha`、`commitDate`、`analyzedAt`、`reportVersion` 四个字段，任何结论都可追溯到具体快照。
- **失败或限流时怎么兜底**：① REST 限流（403/429）→ 降级为 codeload 归档 + main/master 分支猜测，SHA 标注为 unknown 并注明原因；② 归档下载失败/超限 → 任务 FAILED 并给出可读错误；③ 增量更新失败 → 保留并展示上一次成功报告，页面标注"数据截至 {commitSha}，检查于 {analyzedAt}"，不做半新不旧的混合报告。

## 安全说明

- 报告中所有密钥片段打码（前 4 后 4 位）输出；
- AI 建议只接收**已打码**的体检摘要，原始文件内容不出本机；
- AI Key 仅存于环境变量或 gitignore 的 `application-local.properties`，**不入库**（本工具自己的敏感信息规则同样适用于本仓库）。

## 测试

```bash
mvnw test
```

- 单测 11 例：规则命中/打码/占位符豁免/CI 路径豁免/评分封顶/URL 解析（见 `src/test/java`）
- 端到端：`e2e.ps1` 对 spring-petclinic（健康仓）与 octocat/Hello-World（空壳仓）真仓验证，输出评分、维度、风险与 AI 建议
- AI 使用与验证记录见 [AI_USAGE.md](AI_USAGE.md)
