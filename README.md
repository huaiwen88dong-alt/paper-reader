# paper-reader

基于 RAG 的科研论文阅读与协作平台，采用 Java + Vue 前后端分离结构。

## 目录

- `AGENTS.md`：团队工程协作规范（来自原始 03_AGENTS.md）。
- `docs/`：工作计划、统一接口、数据库设计，原文归档。
- `frontend/`：A 负责的前端目录。
- `backend/`：Java 后端；B 负责 common、config、auth、paper、note、group。
- `deploy/`：D 负责的部署配置目录。

## 本地启动

P0 已接入注册登录、PDF 阅读、Java 解析与 RAG 问答、概览、私人笔记、课题组、评论及反馈；P1（进度/问题/偏好/导出/学习模板）与 V2（多会话、批注、术语、@提醒通知、多论文比较、阅读清单、显示名修改）已实现。数据库包含 V1–V3 核心 13 张表及 V4（P1）、V5/V6（V2）迁移。真实问答由 DeepSeek 提供，Embedding 在本机运行，Qdrant 仅监听本机。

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

启动、导入资料及验证见 [部署说明](deploy/README.md)，实现与验收边界见 [RAG 交接](docs/05_RAG实施与验收.md)。改动后重打包；脚本不会自动用最新源码替换正在运行的进程。P0 代码已合入 `main` 并推送；后续改动请新建功能分支并按 AGENTS.md 走评审合并。
