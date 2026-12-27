# P0 RAG 实施与验收

## 范围与兼容性

实现 F02/F03 的解析索引、F04 多轮问答、F05 概览及 CR-01 私人会话目录。复用原 PaperService、PaperLifecycleService、鉴权、响应结构和 V1–V3；没有新增表或修改已发布迁移。前端保留原布局、PDF 阅读器、笔记和课题组实现。P1/P2 继续不开放。

## 调用路径

上传 → PaperProcessing.enqueue → PDFBox 逐物理页抽取 → MySQL paper_pages → HeadingAwareChunker → MySQL paper_chunks → 本地 E5 → Qdrant → 双 READY。

提问 → 会话归属及论文权限 → 登记 USER/PROCESSING → 取当前用户成功历史 → 英文论文的中文问题转换为英文检索词 → 本地向量检索 → MySQL 回查与 substring 校验 → 上下文预算 → DeepSeek JSON 回答 → CitationValidator → 短事务写 ASSISTANT、引用快照和 SUCCEEDED。

失败保留 USER，不保存虚假助手回答。同一 clientRequestId 内容一致才允许重试，成功重复请求返回原记录；同会话并发被拒。全局同时最多两次问答；模型网络请求不持有数据库事务。重启将中断的 PROCESSING 标为 FAILED，恢复未完成解析索引，并检查 READY 索引。

## 具体决策

- Spring AI 1.1.5，PDFBox 3.0.6，Qdrant 1.14.1。模型、分词器来自固定的 multilingual-e5-small 版本；384 维，Cosine。
- 切片目标 600 估算 tokens，重叠 75，单页、不跨章节重叠。原文不清洗，UTF-16 半开区间必须精确回指页面。未识别标题时标记 PARAGRAPH_FALLBACK；标题规则是启发式，未实现 OCR、可靠公式识别或完整版面分析。
- PDFBox 保留内容流顺序。实测按全页坐标排序会将双栏交错。内容流本身混乱的 PDF 仍可能有阅读顺序问题。
- Embedding 使用真实分词器约束 480 tokens 的窗口，避免直接截断。长切片按窗口聚合后归一化；仅用于向量化的文本压缩空白。旧字符窗口编码有显著语义稀释，已标记为旧编码；重试索引时保留 chunkId 和引用快照重新编码。
- 本地小模型中文查询英文论文的跨语言召回偏低。使用同一聊天服务生成英文检索词；不生成答案、扩充知识或改变原始问题。E0/E1 共享同一份转换结果。中文论文直接检索中文问题。
- 问答 Top-K=5；概览按五类主题及识别到的章节分别检索，按总预算截取，必须说明覆盖不足。检索与返回均限当前论文、当前版本；不信任 Qdrant payload 的正文。
- 输入预算保守估算为 12000 tokens，保留 4000 输出及提示词余量。模型强制 JSON，拒绝截断、非法编号和未知 chunkId。引用合法只表示可追溯，不能证明答案的语义正确性。
- 正文、密钥、完整模型输出不写应用日志；日志仅含耗时、token 数和错误类型。模型调用每次读超时 45 秒；解析在页面边界检查 60 秒预算，单页底层解析无法强制即时中断。

## 数据与材料

5 篇已核对元数据的文献：Guo 2025、Taniguchi 2025、Ghaderpour 2020、Hill 2020、Shah 2018。后者线上发表于 2017，卷期年份为 2018。标题保留原题；复制命名为“第一作者_年份_原题.pdf”，Windows 不允许的标点替换为 ` - `。原目录不修改，副本逐文件校验 SHA-256。

论文、模型、数据库和密钥存放在 `%LOCALAPPDATA%/PaperReaderDev`；不提交真实 PDF、私有历史或凭证。`deploy/corpus.json` 仅记录书目信息。旧调试账号及历史仍保留；当前演示账号信息在 `demo-account-v2.json`，不应分享或用于生产。

## 复现验收

```powershell
mvn -f backend/pom.xml package
python deploy/verify.py
# 启动 local.py 后运行：
python deploy/demo.py
python deploy/verify-rag.py
python deploy/evaluate-rag.py
# 前端目录：
npm run build
```

`verify.py` 使用独立临时 MySQL 验证既有业务、约束、备份恢复和重启；它的 AI 数据由 fixture 构造，不能当作真实问答证据。`demo.py` 与 `verify-rag.py` 才验证真实解析、Embedding、Qdrant 和模型。

E0/E1 最低样本为 5 篇、25 问，其中 20 道有答案、5 道无答案。问题集中在摘要，证据锚点由开发时定位，尚需人工复核，不能据此宣称覆盖整篇复杂推理能力。隔离集合与临时数据库自动清理；逐题检索、原文锚点、回答、token 与耗时保存在本机 evaluation-*.json。无答案题不进入检索命中率分母。回答正确率及引用语义支持率的人工评分字段保留为空，不能用 JSON/引用格式通过率替代。

## 交接限制

这是一套单实例课程部署；任务互斥和恢复不支持多副本。云部署前必须单独配置数据库、Qdrant 网络隔离和凭据、HTTPS、备份以及材料外发政策。前端同意框适用于课程演示，不能替代正式部署的服务端授权审计。

负责人需复核新增 AI 类、数据库短事务、失败重试与实验原始记录，再提交 Git。后续验收记录以实际运行日志及本机报告为准；未人工评分的质量指标不宣称达标。
