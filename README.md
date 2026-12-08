# paper-reader

基于 RAG 的科研论文阅读与协作平台，采用 Java + Vue 前后端分离结构。

## 目录

- `AGENTS.md`：团队工程协作规范（来自原始 03_AGENTS.md）。
- `docs/`：工作计划、统一接口、数据库设计，原文归档。
- `frontend/`：A 负责的前端目录。
- `backend/`：Java 后端；B 负责 common、config、auth、paper、note、group。
- `deploy/`：D 负责的部署配置目录。

## 当前状态

后端已加入 Spring Boot 工程骨架、公共响应、异常处理和安全配置；业务接口和数据库迁移尚未实现。启动与分层说明见 backend/README.md。
后端暂按 `com.paperreader` 组织包路径，模块内采用 controller → service → mapper 分层，dto 与 entity 分离。
`.gitkeep` 用于让 Git 保留空目录，添加实际文件后可删除。

## 后续启动与部署准备

1. 团队确认 Java 17、Spring Boot 3.x 与 Spring AI 的兼容精确版本及基础包名。
2. B 已添加后端工程与公共基座，接下来实现 F01 注册登录及 JWT 鉴权。
3. A 初始化 Vue 3 工程并提交 package-lock.json；C 接入解析及 RAG；D 提供 Flyway 迁移与部署配置。
4. 配置 MySQL、Qdrant、文件存储和服务端环境变量；密钥不得提交。
5. 工程初始化后补充真实启动、构建及部署命令。

B 的实现顺序建议：基础设施 → F01 注册登录 → F02 上传及文件权限 → F06 私人笔记 → F07 课题组。
接口以 docs/02_统一接口文档.md 为准，数据库结构以 docs/04_数据库构建文档.md 为准。
