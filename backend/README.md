# Java 后端

当前为 Spring Boot 工程骨架，尚未实现注册登录等业务接口。
Java 源码目标版本为 17；Spring Boot 固定为 3.5.16。后续 Spring AI 版本由 C 集成时共同验证。

## 分层职责

```text
src/main/java/com/paperreader/
  PaperReaderApplication.java       启动入口
  common/
    response/                      统一 ApiResponse
    page/                          分页参数和结果
    exception/                     业务异常和统一异常处理
    web/                           requestId 过滤器
  config/                          Spring Security 配置
  auth/                            注册、登录、当前用户（B）
  paper/                           论文管理（B）
  note/                            私人笔记（B）
  group/                           课题组（B）
  ai/                              C 的解析与 AI 预留目录
  discussion/                      D 的讨论反馈预留目录
```

B 的每个业务模块划分为 controller、service、service/impl、mapper、entity、dto/request、dto/response。
package-info.java 说明该层用途，业务类在实现对应功能时添加，避免空 Controller 被误认为可用接口。
调用方向：Controller → Service → Mapper；Entity 对应数据库，DTO 对应前后端数据。

## 启动与验证

安装 JDK 17 或更高版本、Maven 3.6.3 或更高版本，在 backend 目录执行：

```powershell
mvn test
mvn spring-boot:run
```

IDEA 也可导入 backend/pom.xml，选择 JDK 后运行 PaperReaderApplication。
默认端口 8080，可通过 SERVER_PORT 环境变量修改。
当前不连接数据库，不需要 MySQL 即可启动；MyBatis-Plus、MySQL 和 Flyway 待用户模块对接 D 的迁移时加入。

安全骨架仅放行 POST /api/v1/auth/register 和 POST /api/v1/auth/login；这两个接口尚无实现。
其他请求返回合同约定的 JSON 401，尚未接入 JWT，不能进行真实登录。
当前同源访问；跨域白名单将在 A 确认开发地址后配置。
不提供临时默认用户、默认密码或内存模拟登录。

## 下一步

实现 F01：请求和响应 DTO → 用户 Entity/Mapper → AuthService → Controller → JWT 校验与测试。
users 表按 docs/04_数据库构建文档.md，由 D 提供迁移；本次未创建或修改迁移。
