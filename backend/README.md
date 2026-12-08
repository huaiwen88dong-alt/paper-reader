# 后端骨架

基础包暂定 com.paperreader；当前仅建立目录，未锁定构建依赖。

- common：统一响应、分页、异常、通用校验。
- config：安全、跨域与应用配置。
- auth/paper/note/group：B 的业务模块，已预留 controller、service、mapper、entity、dto。
- ai：C 的模型、切片、索引、检索、RAG 和引用模块。
- discussion：D 的讨论反馈模块。
- src/main/resources/db/migration：D 维护的 Flyway 迁移。
- src/test/java：后端测试。

不提前创建 P1/P2 模块；没有数据库迁移时不要假设数据库已可用。
