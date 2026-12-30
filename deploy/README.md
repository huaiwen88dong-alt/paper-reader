# 数据库与 RAG 部署交接

## 完整 RAG 环境

在既有 Java/MySQL 环境上，先运行 `python deploy/setup-rag.py` 下载固定的本地多语言 E5 模型和 Qdrant 1.14.1，约 500 MB。再运行 `python deploy/configure-ai.py` 隐藏输入 DeepSeek 密钥。当前电脑已经完成这两步，无需重输密钥。

运行 `python deploy/local.py --build` 启动 MySQL 13306、Qdrant 6333/6334 和 Java 8080，均绑定本机。另在 frontend 执行 `npm ci`、`npm run dev -- --host 127.0.0.1`，浏览器打开 5173。按 Ctrl+C 停止对应终端。服务不会覆盖已有数据库；端口被占用时拒绝重复启动。

导入用户授权资料：

```powershell
python deploy/prepare-corpus.py "D:\Desktop\生化计算机\生物饵料文献"
python deploy/demo.py
python deploy/verify-rag.py
python deploy/evaluate-rag.py
```

prepare-corpus 仅复制已核实的 5 篇文献，保留全部原件，并校验哈希。demo 创建独立演示账号、上传并执行真实问答。演示账号本机凭证在 `%LOCALAPPDATA%\PaperReaderDev\demo-account-v2.json`；普通使用可自行注册账号。verify-rag 创建自己的验收账号和副本，测试私人历史、撤回、向量丢失恢复及删除。evaluate-rag 会产生模型调用费用，固定 25 个检索词转换及两组各 25 次问答；报告包含原文片段，仅留本机。

ai.json、app.json、admin.cnf、demo-account*.json 和 evaluation-*.json 都在仓库外，禁止分享/提交。删除 Qdrant 数据后，启动会将失配论文标 FAILED；点击重试索引可从 MySQL 原文重建。备份必须同时保存 MySQL、PDF 与固定模型配置；恢复后检查双 READY。具体实现、质量指标和边界见 [RAG 交接](../docs/05_RAG实施与验收.md)。

## Windows 长期本地开发（推荐）

在仓库根目录打开 PowerShell，使用 Python 3.10+、MySQL Server 8.4 和 JDK 17 或兼容版本。脚本优先使用 JAVA_HOME 和 PATH 中的 Maven，缺失时查找默认安装目录下的 IntelliJ IDEA 内置 JBR 和 Maven。MySQL 安装位置不同时设置 MYSQL_BIN 指向 bin 目录。

```powershell
python deploy/local.py --build
```

首次运行自动构建、建库、创建随机账号密码并迁移。看到 Ready 后即可通过 http://127.0.0.1:8080/api/v1 调用接口。按 Ctrl+C 关闭后端和独立数据库。以后未改 Java 或 SQL 时运行 `python deploy/local.py` 即可，改动后加 --build 重新打包。加 --check 只做启动验证并自动关闭。独立数据库监听 127.0.0.1:13306，不占用已有 3306，端口冲突时脚本会停止。前端 Vite 代理默认对接 8080，联调须关闭前端 mock。

本机数据在 `%LOCALAPPDATA%\PaperReaderDev`。data 为 MySQL 文件，pdf 为上传目录，admin.cnf 和 app.json 含本地凭证及 JWT 密钥，不分享、不提交。排错查看 mysql.log 和 backend.log。运行期间可用下面的只读查询核验库。备份时将本文后面的示例改为本实例的地址、端口和凭据。

```powershell
& 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe' "--defaults-file=$env:LOCALAPPDATA\PaperReaderDev\admin.cnf" --protocol=tcp paper_reader -e "SHOW TABLES"
```

## 手工接入已有 MySQL 服务（与长期环境二选一）

适用于 Windows、MySQL 8.4、JDK 17 或兼容版本、Maven 3.6.3+。在仓库根目录执行。已有同名库时先确认来源并备份，改用独立空库联调。不要删除旧库、强制 baseline 或直接改迁移历史。

1. 启动本机 MySQL，在管理员的 mysql 客户端执行 `source deploy/create-local.sql`（工作目录为仓库根目录）。脚本创建 paper_reader 和仅限本机的 paper_dev，保存返回的随机密码。脚本仅执行一次。开发账号兼做迁移，正式环境另设迁移账号，运行账号仅授予必要业务表读写权限。
2. PowerShell 配置当前进程，以下示例使用默认 3306 端口。若 Maven 不在 PATH，可以在 IDEA 设置同名环境变量，再运行 PaperReaderApplication。JWT 密钥要保持稳定才能在重启后继续使用旧令牌。

```powershell
$env:DB_USERNAME = 'paper_dev'
$env:DB_PASSWORD = (Get-Credential -UserName paper_dev -Message '输入刚生成的数据库密码').GetNetworkCredential().Password
$env:JWT_SECRET = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
$env:PAPER_STORAGE_DIR = Join-Path $PWD 'storage/papers'
mvn -f backend/pom.xml spring-boot:run
```

3. 默认 JDBC 地址为 `jdbc:mysql://localhost:3306/paper_reader?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true`，改端口或库名时设置 DB_URL。首次启动由 Spring Boot 自动执行 Flyway，禁止再手工导入 V1–V4。用下列语句核对 4 行成功记录和 16 张业务表。再次启动应显示 up to date。MySQL DDL 可能部分提交，失败时先查实际表结构和错误日志，再决定如何修复。已共享的脚本保持不动，修改另开下一版本。

```sql
USE paper_reader;
SELECT version, script, success FROM flyway_schema_history ORDER BY installed_rank;
SELECT COUNT(*) FROM information_schema.tables
WHERE table_schema=DATABASE() AND table_name <> 'flyway_schema_history';
```

## 后端对接

[数据字典与 ER 图](../docs/04_数据库构建文档.md) 第 3、4 节对应 [迁移目录](../backend/src/main/resources/db/migration)。前三份迁移建立 13 张核心表，第四份迁移增加阅读进度、待解问题和论文偏好。使用 InnoDB、utf8mb4、UTC DATETIME(3)，主键 BIGINT，调用 API 时传字符串 ID。除文档规定的默认值外，时间戳由服务写入。

| 版本 | 表 | 接入点 |
|---|---|---|
| V1 | users、papers、paper_pages、paper_chunks | UserMapper、PaperMapper。账号和存储键唯一，页码从 1、切片序号从 0 开始 |
| V2 | research_groups、group_members、group_papers、comments、reading_feedback | GroupMapper 和论文可见性查询。组员及发布用联合主键，撤回更新 withdrawn_at |
| V3 | conversations、messages、message_citations、notes | NoteMapper 和删除检查。每人每篇一个会话，限制重复请求和重复回答 |

- B 可直接走 `/api/v1` 注册、登录、上传、笔记、建组和发布。无预置账号。私人笔记按用户过滤，引用来源须为本人同论文的助手消息。复合外键校验评论和反馈有发布记录，成员身份、活跃发布、回复归属仍由服务校验。
- 删除由 B 的 PaperLifecycleService 协调。历史发布（含撤回）、笔记或会话任一存在均应返回 409。外键 RESTRICT 防止级联误删。C 接入后需先阻止新任务并等待在途任务退出，按论文清向量，再复查关联、事务删除切片、页面和论文，提交后清 PDF。清向量失败保留 MySQL 原文，文件清理失败查 paperFileCleanupFailed 日志。
- AI_ENABLED=true 时 IndexService 负责解析和向量处理。产品 V1 运行至 Flyway V4。verify.py 使用测试数据验证单会话约束、引用和导出隔离，真实 RAG 另用本页新增脚本验证。

## 复现联调

```powershell
mvn -f backend/pom.xml clean package
$env:MYSQL_BIN = 'C:\Program Files\MySQL\MySQL Server 8.4\bin'
python deploy/verify.py
```

默认先建 V3 测试库，注册账号后升至 V4。设置环境变量 `VERIFY_FRESH=1` 可改测空库直接安装。两种模式都验证个人记录、删除保护、单篇会话唯一性、导出隔离、服务重启和 16 张业务表及迁移历史的备份恢复。不要将此分支连接到已执行 V5 或 V6 的开发库。

使用 Python 3.10+ 标准库驱动测试，业务逻辑运行在真实 Java 进程。无需先建库。脚本用临时目录、随机本机端口和随机密码启动单独的 mysqld，生成单页 PDF，注册导师、两名学生和组外账号，建立两组。[fixture.sql](fixture.sql) 仅供该测试补入评论、回复、反馈、页面、切片、消息及引用，不要在开发库手工执行。测试结束清除临时数据，诊断日志位于 backend/target/db-test.log。

## 备份和恢复

先暂停业务写入，同时备份 PAPER_STORAGE_DIR 到受控位置，记录对应数据库版本。下面在仓库外的专用备份目录执行，选未使用的文件名和新库名。使用具备备份和恢复权限的本机账户。MySQL 客户端执行 source 时工作目录须包含该 SQL 文件。

```powershell
mysqldump -u root -p --single-transaction --no-tablespaces --set-gtid-purged=OFF --default-character-set=utf8mb4 --result-file=reader-backup.sql paper_reader
mysql -u root -p -e "CREATE DATABASE reader_restore CHARACTER SET utf8mb4"
mysql -u root -p --default-character-set=utf8mb4 reader_restore -e "source reader-backup.sql"
```

恢复到独立目录和库后，核对历史表、各表数据和 storage_key 指向的文件。配置独立 DB_URL 和文件目录再验证下载。Qdrant 需由 C 按原模型、维度和版本重建并核对点 ID，完成前禁用相关问答。备份含私有数据，禁止提交 Git。

## V1 数据库复核与测试结果

交付基线为 `archive/P0-P1`（b2d088c）。保留 Flyway V1–V4 的原始文件与单篇会话唯一约束。2026-12-30 在 MySQL 8.4.10、Java 25（编译目标 17）上分别从空库安装、从 V3 升级。两次均通过下列检查。服务重启后重新登录可读取原有数据，备份恢复后逐表比较 16 张业务表和 Flyway 历史的内容。

| 业务表 | 核查重点 |
|---|---|
| users、papers | 账号唯一性、上传归属和删除前依赖检查 |
| paper_pages、paper_chunks | 论文内页码唯一，按论文及索引版本区分片段。导出时引用的原文页和片段须属于同一篇论文 |
| research_groups、group_members、group_papers | 成员与发布关系的联合主键、并发发布、撤回和重新发布 |
| comments、reading_feedback | 通过组编号和论文编号关联发布记录，限制跨组回复并隔离反馈 |
| conversations、messages、message_citations | 同一用户同一论文最多一个会话，请求和回复去重。仅导出同一会话内成功配对的问答及其引用 |
| notes、learning_questions | 按用户和论文限制读取。省略问题页码保留原值，显式传 null 清空页码 |
| reading_progress、paper_preferences | 每人每篇一条记录，校验页码及标签，撤回后禁止新增进度 |

- 两种安装路径均从 MySQL 元数据核实 16 个主键、8 个非主键唯一约束、31 个限制删除的外键。问题列表的现有复合索引支持按用户、论文、状态过滤；不按状态过滤时可能需要额外排序，本轮未做大数据量压测。
- 并发写入首条个人记录与删除论文时，实测出现过两种结果。写入先完成时，创建返回 201，删除返回 409。删除先完成时，创建返回 404，删除返回 200。测试接受这两种合法顺序。
- 后端 118 项测试中 116 项通过，2 项模型测试跳过。联调使用合成数据，覆盖 MySQL 存储和导出逻辑。真实模型回答质量、向量重建和外部 PDF 备份恢复需另行验证。

## 2026-12-16 本机验收记录

基线 c5c7db4，加本分支数据库改动。Windows、MySQL 8.4.10、Java 25.0.4（编译目标 17）。Maven package 通过，91 项原有测试全通过，无跳过。另执行 verify.py 通过以下检查。

| 检查 | 实测结果 |
|---|---|
| 建库与重启 | create-local.sql 创建账号，paper_dev 完成三次版本迁移。重启 MySQL 和 Java 后 Flyway 无待执行脚本，重新登录仍能读取原 PDF、私人笔记和组员 |
| 权限与并发 | 外部用户读论文 404，导师看不到学生笔记。同组并发发布一次 201、一次 409。撤回后该组失去访问权，另一组仍可下载 |
| 删除 | 仅撤回历史、仅笔记、仅会话分别返回 409，PDF 保留。无关联待处理论文删除后详情 404，磁盘副本减少一份 |
| 数据约束 | 错误外键和受引用父记录删除被拒，重复请求与重复回答被拒，事务回滚无残留，跨用户转存回答返回 400 |
| 恢复 | mysqldump 导入新库，13 张表及迁移历史逐表比较数据一致。未覆盖 PDF 备份恢复及向量重建 |


## F08 本地回归

执行 verify.py 时自动使用隔离实例测试五个 F08 接口，长期库不写测试账号。2026-12-16 实测通过，包含四个账号、两组及不同论文。验证 401、非成员 404、跨组及跨论文回复拦截、已删评论不可回复、作者和导师删除、非作者学生 403、清空正文保留占位、分页和长度边界、反馈重复提交、学生列表与总数隔离、导师组内查看、撤回禁止访问及重启重发后的记录恢复。反馈和评论互相独立，不读取个人笔记。具体路径见 [后端说明](../backend/README.md)。
