# paper-reader

基于 RAG 的科研论文阅读与协作平台，采用 Java + Vue 前后端分离结构。

## 目录

- `AGENTS.md`：团队工程协作规范（来自原始 03_AGENTS.md）。
- `docs/`：工作计划、统一接口、数据库设计，原文归档。
- `frontend/`：A 负责的前端目录。
- `backend/`：Java 后端；B 负责 common、config、auth、paper、note、group。
- `deploy/`：D 负责的部署配置目录。

## 本地启动

后端已实现注册登录、论文上传与读取、私人笔记、课题组、评论与阅读反馈。Windows 在仓库根目录运行 `python deploy/local.py --build` 即可构建并启动独立开发库和后端。手动接入已有服务时请按 [数据库建库、启动与验收说明](deploy/README.md) 创建 MySQL 空库并配置环境变量，启动后 Flyway 自动建立 13 张业务表。接口说明见 [后端 README](backend/README.md)。解析与向量索引仍待 C 接入。
