# paper-reader

基于 RAG 的科研论文阅读与协作平台，采用 Java + Vue 前后端分离结构。

## 目录

- `AGENTS.md`：团队工程协作规范（来自原始 03_AGENTS.md）。
- `docs/`：工作计划、统一接口、数据库设计，原文归档。
- `frontend/`：A 负责的前端目录。
- `backend/`：Java 后端；B 负责 common、config、auth、paper、note、group。
- `deploy/`：D 负责的部署配置目录。

## 本地启动

P0 已接入注册登录、PDF 阅读、Java 解析与 RAG 问答、概览、私人笔记、课题组、评论及反馈。产品 V1 以 archive/P0-P1 为基线。Flyway V1–V3 建立 13 张核心表，V4 为阅读进度、待解问题和收藏标签增加 3 张表。每个用户对每篇论文最多一个会话。真实问答由 DeepSeek 提供，Embedding 在本机运行，Qdrant 仅监听本机。

Windows 首次使用：

```powershell
python deploy/setup-rag.py
python deploy/configure-ai.py
python deploy/local.py --build
```

当前电脑已配置本地模型和密钥，可直接运行最后一条。另开终端启动前端：

```powershell
cd frontend
npm ci
npm run dev -- --host 127.0.0.1
```

打开 http://127.0.0.1:5173 注册登录。不要设置 `VITE_USE_MOCK=true`。上传有权处理的文本层 PDF，等解析和索引均 READY 后进入 AI 助手。问答前确认外发授权；只有检索片段、问题及必要的成功历史会发送到配置的聊天服务。

启动、导入资料及验证见 [部署说明](deploy/README.md)，实现与验收边界见 [RAG 交接](docs/05_RAG实施与验收.md)。改动后重打包；脚本不会自动用最新源码替换正在运行的进程。在仓库根目录执行 `python deploy/verify.py` 可使用临时 MySQL 验证升级、个人记录隔离及备份恢复。
