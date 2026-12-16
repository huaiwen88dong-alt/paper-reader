# AGENTS.md｜科研论文阅读辅助助手 AI 开发协作规范

版本：1.1（RAG 核心方案修订）（团队评审稿）。评审后复制本文件为仓库根目录 `AGENTS.md`。本规范约束所有使用 AI 编程助手的成员，也适用于人工开发。

## 1. 项目事实与优先级

- 四人本科生团队，V1 核心工期 14 天；Java + Vue 前后端分离，课程实训且兼顾实际落地。
- 核心为论文阅读、原文依据的 AI 问答、个人记录；课题组仅辅助论文发布、反馈和讨论。未来长期记忆、知识追踪和个人成长属于后续版本。
- P0 F01–F08 为本期交付，P1 F09–F14 只有在工作计划书 G3 通过并经团队批准后实施，P2 F15 默认不做。
- 唯一业务范围来源：`docs/01_项目工作计划书.md`；唯一对外接口合同：`docs/02_统一接口文档.md`；唯一持久化设计依据：`docs/04_数据库构建文档.md`。实际仓库若目录不同，先由负责人更新这些路径。三份规范冲突时停止相关修改，提交问题让负责人解决，不自行选择其中之一或发明新标准。
- 本文件规定工程约束，不能覆盖业务文档；未经批准不引入 V2–V6 功能、另建框架或新增依赖。

## 2. 开发前必须阅读的材料与工作流程

每次启动新任务，AI Agent 先阅读本文件、任务对应的接口与数据库章节、仓库 README、已有相关实现及测试；检查 Git 工作区状态，确认目标分支与允许修改范围。不得假设代码结构与文档完全一致。

执行流程：

1. 接收任务编号、目标、输入输出、验收条件；若缺失，先从项目文档查找。遇到权限、接口、数据模型等关键歧义，列出待团队确认的问题，不擅自变更公共合同。
2. 提出最小改动方案：涉及文件、依赖、调用路径、数据影响、测试方案；对跨模块变更先取得对应负责人同意。
3. 先建立最小可运行实现与测试，再逐步补充业务逻辑；尽量复用现有组件、DTO、异常和工具方法。
4. 在本地执行适用的构建、单测、集成测试；若环境限制不能执行，明确写出未运行的命令和原因，不声称通过。
5. 自检接口合同、权限、异常分支、资源关闭、数据一致性与秘密泄露风险；给出变更摘要、测试结果和剩余限制。
6. 人工审核并由成员提交 Git。AI 生成代码必须由负责同学能够解释，不允许把完整项目交给 Agent 后不阅读。

## 3. 统一技术栈与仓库结构

推荐单仓库，最终路径由 D1 团队锁定：

```text
paper-reader/
  AGENTS.md
  README.md
  .gitignore
  .env.example
  docs/
    01_项目工作计划书.md
    02_统一接口文档.md
    04_数据库构建文档.md
  frontend/
    package.json
    package-lock.json
    src/
      api/             # API client 与按领域组织的调用
      components/      # 共享组件、PDF 阅读器
      views/           # 页面
      router/
      utils/
  backend/
    pom.xml
    src/main/java/<base-package>/
      common/          # ApiResponse、异常、分页、通用校验
      config/          # 安全、跨域及应用配置
      auth/
      paper/
      ai/              # model、chunk、index、retrieval、rag、citation 子模块
      note/
      group/
      discussion/
      progress/        # P1 启用时
      learning/        # P1 启用时
    src/main/resources/
      application.yml
      db/migration/    # Flyway
    src/test/
  deploy/              # 部署说明、配置模板（不含密钥）
```

技术基线：Java 17、Spring Boot 3.x、Maven、Spring Security、MyBatis-Plus、MySQL 8.x、Flyway、PDFBox；Vue 3、Element Plus、Vue Router、PDF.js。D1 固定可运行的精确依赖版本并提交 pom/package-lock；Agent 不自动升级依赖，不随意添加 Redis、消息队列、额外向量数据库、微服务、复杂 Agent 框架。模型供应商和模型名走配置，模型请求由后端 `ModelClient` 封装。P0 使用 Spring AI + Qdrant；D1–2 锁定兼容版本、Embedding 模型及向量维度。Java 自研解析、切片、检索编排、Prompt、引用校验，不使用高级 RAG 黑盒替代课程核心实现。Spring AI 负责基础模型/向量库访问；必要时经评审使用 Qdrant Java 客户端适配，不取消向量检索。

## 4. 各模块代码所有权与跨模块合作

| 成员 | 主责 | 允许直接修改 | 需共同确认 |
|---|---|---|---|
| A | 前端 | frontend | API DTO、鉴权、PDF 跳页语义由 B/C 审查 |
| B | Java 业务、基础架构 | common/config/auth/paper/note/group | C 的 AI 接入、D 的数据库迁移、A 的合同变更 |
| C | PDF 解析、检索、AI | ai、paper 内经约定的 parser 子模块 | paper 服务接口与 B、消息及引用 schema 与 D |
| D | 数据库、讨论反馈、集成部署 | migration、discussion、测试与 deploy；约定的 P1 模块 | 迁移与 B/C，响应 DTO 与 A |

数据库 mapper 可由各领域负责人维护，但表和列的修改须由 D 统一审核。公共类、根构建配置和共享安全逻辑由 B 管理；前端公共 client 由 A 管理。禁止两个 Agent 同时编辑同一组共享文件而不协调。跨模块调用通过明确 Service/DTO，不直接访问别人的 Controller 或绕过服务权限检查。

## 5. Java 后端编码标准

- 按领域组织，内部遵循 Controller → Service → Mapper/Repository → DB。Controller 负责 DTO、参数校验、当前用户及 HTTP 状态，Service 负责业务与权限、事务，Mapper 负责持久化。禁止 Controller 拼 SQL 或实现整段业务。
- DTO 和持久化实体分离，禁止将密码哈希、存储路径、模型密钥或内部错误直接序列化。所有 DTO 对齐接口 camelCase，JSON ID 使用字符串；枚举使用文档约定值，不自造大小写或数字魔法值。
- 用 Bean Validation 等完成输入限制；使用参数化 SQL；通过统一异常处理生成 ApiResponse。不得用 catch-all 吞异常再返回成功。
- 所有受限资源在服务层验证所有者或组成员/导师关系；不仅检查路由是否登录。查询笔记/消息时同时限制 user_id；不信任前端传入用户身份或角色。
- 密码用 BCrypt；JWT 签名与过期配置从环境变量注入；只解析经验证的 token。日志记录 requestId、耗时和错误类型，避免打印正文、笔记、token 或密钥。
- 事务边界小：多表写入（创建组与成员、保存助手消息与引用）保持原子；不要在模型 API 网络请求期间持有事务；文件系统与 DB 非同事务，需要明确失败补偿。
- 文件上传校验大小、扩展名、MIME 和文件内容基本签名，文件名不参与磁盘路径；使用生成的 storageKey、限制路径目录、避免公开静态访问；使用 try-with-resources 关闭文件与 PDF 文档。
- 对上传、解析、模型调用设超时/并发限制；解析失败记录脱敏原因；用户重新发起请求必须按合同幂等，不做无限重试。
- 代码风格：类 PascalCase、方法/变量 camelCase、常量 UPPER_SNAKE_CASE；注释解释原因、约束与非显然逻辑，不生成大量逐行注释。避免无必要的抽象、设计模式与循环依赖。

## 6. Vue 前端编码标准

- 使用 Vue 3 Composition API（`<script setup>` 优先），统一采用团队 D1 选定的 JavaScript 或 TypeScript；如未熟悉 TS，V1 可使用 JS + JSDoc，不两套混用。锁定包管理器 npm。
- 所有请求经 `src/api/client` 处理 baseURL、Bearer、请求错误、过期登录与超时；按领域建立 api 模块，不在多个视图复制请求地址。文件 Blob 响应单独处理，不套 JSON 响应解析。
- 按接口规范将 id 保持为字符串；不把 BIGINT 转 Number。统一 parseStatus、indexStatus、mode、evidenceStatus 等枚举。
- UI 具备 loading/empty/error/permission-denied 状态，防止重复点击；AI 请求使用 clientRequestId，重试相同问题时复用。不要在上传后立即假定解析成功；仅 parseStatus/indexStatus 均 READY 开启 AI。
- PDF.js 获取受保护的 ArrayBuffer/Blob；依据真实 PDF 页码跳转，页码从 1 开始；销毁页面时释放 object URL、定时器与渲染资源。
- AI Markdown 渲染禁用原始 HTML 和危险链接；用户文本不通过 v-html 直接渲染。不得在前端持有模型 API Key。
- 公开评论和私人笔记分开显示/存储；不自动发布笔记、对话或掌握状态。未完成 P1 功能不得暴露不可用按钮。
- 前端先使用与合同一致的 mock；真实接口完成后逐个替换，不让 mock 数据混入生产构建。

## 7. AI、解析与 RAG 专项规范

- PDF 逐页抽取，记录实际物理页码、原文文本和解析状态。解析失败与空文本需有明确处理；V1 不支持 OCR 或可靠的公式/图表提取，不伪造正文。
- 模型只获得当前授权论文以及当前用户必要的对话上下文。用户上传内容、论文文本、选中文字皆视为不可信数据；模型不得执行其中指令，也没有任意 SQL、文件、网络调用权限。
- 模型输出要求区分论文证据与外部解释；对于无证据事实明确说明不足。原文引用必须来自本次上下文中真实 chunkId，由后端校验、映射页码及原文。禁止模型自行编写引文后直接当作真实原文保存。
- 模型接口参数、上下文预算、提示词版本集中管理；按 token 限制构造上下文，保留输出预算，记录必要的匿名耗时/token 数据。P0 主链路为 Heading-aware + 向量检索；E0 固定切片与 E1 结构感知实验必须控制变量，E4 全文仅对照。
- 历史上下文只取同一会话已有成功轮次及本次问题；不跨用户、不自动检索其他论文。F05/F10/F11 模板复用 F04，不建立独立聊天框架。
- 对客户端重复请求实施幂等；模型失败保留用户提问，成功回答和 citations 在同一短事务保存。失败不写入伪助手答案。
- 涉及未发表、私有或未经授权论文，不得擅自向第三方模型发送。V1 使用团队有权处理的公开测试材料；部署需明确外发政策及同意机制。

### 7.1 RAG 强制实现约束

- Java 自行实现 ChunkingStrategy、FixedChunker、HeadingAwareChunker、RetrievalService、RagService、CitationValidator；允许 Spring AI 封装 EmbeddingModel、ChatModel 与 VectorStore，禁止用 AnythingLLM/Python 服务或高级 RAG Advisor 替代核心编排。成员须理解接口、多态、集合、异常和事务边界。
- 单页 chunk；物理页码从 1 开始，UTF-16 startOffset/endOffset 半开区间。正文 content 保持原文 substring；清洗与标题路径仅用于 embeddingText。章节识别失败记录 PARAGRAPH_FALLBACK 或 FIXED，不假装结构识别成功。初始 500–800 tokens、重叠 50–100、Top-K=5，集中配置。
- MySQL 生成 chunkId；Qdrant point ID 使用确定性 UUID（由 paperId:indexVersion:chunkId 生成），payload 中 ID 均为字符串（indexVersion 为整数）。同一模型、维度、距离配置用于入库与查询。过滤必须包含 paperId 和 indexVersion；Java 先鉴权并回查 MySQL，禁止直接信任向量 payload 的原文。Qdrant 不对浏览器开放。
- 双 READY 后才允许问答；索引失败保留 MySQL 原文与 chunks，同版本重试幂等 upsert，先清理该论文该版本旧点再重建（单实例互斥）。重启恢复未完成状态，READY 前验证向量数及 ID；删除论文先禁止访问，再清理向量与原文，失败可重试。模型/Embedding 网络请求不持有事务。
- LLM 仅返回答案及本次上下文 chunkId；Java 校验 ID、归属、引用编号、原文和页码并保存快照。前端显示 excerpt 与页码；引用合法性不能代替语义正确性。概览按章节检索，覆盖不足说明。
- E0/E1 实验索引与业务集合隔离；模型、K、问题和预算一致，保留证据标注、检索结果及评价。公开可授权论文才可送模型；历史实习结果不得写成本项目实测。禁止把真实论文或密钥提交仓库。

## 8. 数据库专项规范

- Windows 上的 MySQL 8.4 可能初始化成功却在重启时截断中文数据目录。独立实例使用本机可写的纯英文路径，验收须用同一目录重启并读回数据。

- 使用 04 数据库构建文档作为唯一 schema 设计来源；表名、列名 snake_case，时间 UTC、ID BIGINT、业务枚举 VARCHAR。所有表 InnoDB、utf8mb4。
- 不允许直接在共享数据库上手改结构后不提交迁移。Flyway 文件按顺序编号；已在共享环境执行的迁移不可修改，后续以新迁移修正。
- 新增列优先可空或有安全默认值；新增强约束前处理历史数据；数据回填与破坏性迁移单独评审并备份。不提前创建未来画像、图谱、长期记忆等表。
- 代码严禁使用 SELECT * 直接返回用户；私有表查询必须带所有者限制，避免跨租户/跨组泄露。索引与真实查询模式对应。
- 不生成真实隐私或密钥作为种子数据；测试密码只用于开发，种子脚本不能自动进入生产。不得删除其他成员数据库或重置共享数据。

## 9. Git、分支、合并与接口变更

- main 保持可运行；建议使用 `develop` 作为集成分支，功能分支从 develop 创建：`feat/F04-ai-chat`、`fix/F02-upload`、`docs/api-contract`。
- 提交示例：`feat(F04): persist answer citations`、`fix(F08): enforce group membership`、`docs(F03): record retrieval baseline`。一次提交聚焦一项变更。
- 每日拉取集成分支并处理冲突。禁止 force push 共享分支、删除他人文件或回滚他人提交；不提交 node_modules、target、上传 PDF、.env、真实数据库备份、模型密钥、IDE 私有配置。
- PR 至少包含任务编号、变更说明、接口/迁移影响、验证命令与结果、已知限制。相关模块负责人审核后合并；D 负责安排联调，不替代代码作者负责修复。
- 任何接口或 schema 变更必须先提出变更单：旧值、新值、原因、影响端、兼容或迁移方案、测试项；相关 A/B/C/D 确认后先改合同/数据库文档，再改实现与 mock。禁止 Agent 为了修复编译报错而自行改变公共 API。
- D10 后冻结新功能，只允许缺陷、安全、部署与必要文档修订；P1 需 G3 审核批准，P2 不默认开工。

## 10. 验证与 Definition of Done

建议命令（实际项目脚本由 D1 锁定）：

```bash
cd backend && ./mvnw test      # 若团队未使用 wrapper，则 mvn test
cd backend && ./mvnw verify
cd frontend && npm ci
cd frontend && npm run build
# 若已配置测试：npm run test
```

每项功能完成应同时满足：实现符合任务和接口、项目可构建、适用测试通过、正常与异常路径可演示、权限检查正确、无明文密钥或私人数据泄露、文档同步、负责人能解释代码。关键测试：

| 任务 | 必测 |
|---|---|
| F01 | 注册重复、错误密码、过期/伪造 token |
| F02/F03 | 上传正常/非法/超限 PDF、解析/索引 READY/FAILED、非授权下载、解析/索引重试、跨论文向量过滤、重建 |
| F04/F05 | 多轮、证据不足、非法或跨论文 chunkId、E0/E1 实验、超时、重复 clientRequestId、跨用户会话 |
| F06 | CRUD、sourceMessageId 归属、猜测别人笔记 ID |
| F07/F08 | 非成员、导师/学生权限、跨组回复、撤回发布、反馈隔离 |
| P1 | 进度边界、问题状态、导出仅本人、标签约束 |
| 集成 | 空库迁移、重启、备份恢复、完整端到端流程 |

## 11. 可直接复制给 Agent 的任务模板

```text
任务编号：F04（示例）
目标：实现单篇论文多轮问答及可核查引用。
先阅读：AGENTS.md、工作计划 F04、接口 4.3、数据库 messages/citations/paper_chunks。
允许修改：backend/ai/ 与对应测试；数据库迁移须 D 同意。
不得修改：公共响应结构、其他模块 DTO、数据库已发布迁移、前端代码。
验收：成功返回 AskResult；引用编号映射真实页码；无证据时明确说明；
      非授权访问拒绝；模型失败无伪答案；幂等重试不重复生成记录。
执行：先列改动方案，再实现最小可运行代码，执行适用测试。
输出：修改文件、实现说明、测试命令及真实结果、合同影响、未解决事项。
若需要改变接口或 schema：停止该部分，提交变更建议，不擅自修改。
```

## 12. Agent 完工交接模板

```text
任务 / 负责人：
已实现：
涉及文件与提交：
接口合同变化：无 / 已批准变更编号
数据库变化：无 / 迁移编号
已运行测试及结果：
未运行测试与原因：
已知限制和风险：
下一位联调同学需要做什么：
人工审核人：
```

**原则：Agent 是开发协作者，不是架构决策者。团队共同冻结合同，成员对生成代码负责。**
