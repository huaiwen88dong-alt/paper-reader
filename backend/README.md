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


## F01 登录实现（当前分支）

已实现 POST /api/v1/auth/login、GET /api/v1/users/me；注册仍未实现。
登录 body 示例：`{"username":"student","password":"你的密码"}`。
成功返回 data.token、data.expiresIn、data.user；后续请求添加 Authorization: Bearer <token>。
用户名统一小写；密码用 BCrypt 验证，不返回 passwordHash。

本节替代前文“尚未接入数据库/JWT”的骨架状态说明。
启动前在 IDEA 运行配置的环境变量中设置 DB_USERNAME、DB_PASSWORD、JWT_SECRET。
JWT_SECRET 使用自行生成的随机密钥，至少 32 个 UTF-8 字节，不要提交；可选 JWT_EXPIRES_IN，默认 28800 秒。
DB_URL 默认连接本机 paper_reader 数据库，远程数据库需显式配置。
当前无自动建表：请 D 提供符合数据库文档 4.1 的 users 表及测试账号（password_hash 必须为 BCrypt 哈希）。
不修改 D 的迁移目录，不提供默认账号。数据库和环境变量未配置前不能沿用之前的无数据库启动方式。

验证命令：backend 目录执行 mvn test。已添加无凭证、伪造 token、未知用户登录测试；本次执行因 Maven Central 域名解析失败未运行成功。
真实 MySQL 登录、错误密码、过期 token 和前端联调仍需继续验证，当前不作为已验收功能。


## 当前 F01 状态（替代前面的阶段说明）

注册、登录、当前用户已实现，尚待构建及真实 MySQL 联调验收。
AuthService 是具体业务类，不再拆接口和实现类。
注册：POST /api/v1/auth/register，JSON 为 username、password、displayName，成功 201，仅返回用户信息，不自动登录。
登录：POST /api/v1/auth/login，JSON 为 username、password，成功返回 token。
用户：GET /api/v1/users/me，请求头 Authorization: Bearer <token>。
密码按 UTF-8 校验 8–72 字节；账号转小写，重复注册 409；无效凭证 401。

操作顺序：
1. IDEA 重新加载 Maven。
2. 请 D 提供 paper_reader 库和 users 表（用户名须有唯一约束），无需等其余表完成，也无需预置账号。
3. IDEA 运行配置设置 DB_USERNAME、DB_PASSWORD、JWT_SECRET（随机且至少32字节），远程库另设 DB_URL。
4. 运行 PaperReaderApplication；在 Apifox 注册账号，再登录，再带 token 查询当前用户。
5. 测试错误密码、重复注册及未登录请求，确认无密码信息返回，再交给 A 联调。

自动化测试使用模拟 Mapper，不需要真实数据库；覆盖注册登录到当前用户、重复账号、错误密码、无凭证、伪造和过期 token。
执行 backend 下 mvn test；本次运行结果以交接消息为准。
未新增或修改数据库迁移，接口合同不变，未开发前端。


## PDF 上传（F02，部分实现）

POST /api/v1/papers，需 Authorization: Bearer <token>，请求体选择 multipart/form-data。
file 为 PDF 文件，title 必填；authors、abstractText、keywords 可选。
限制20 MiB，扩展名.pdf、MIME application/pdf、开头%PDF-须同时符合；这只是基本签名校验，完整解析交给C。
PAPER_STORAGE_DIR 配置非公开文件目录，默认相对于工作目录的 storage/papers，不对外提供静态访问。
返回201及 Paper 数据；不包含 storageKey。入库失败尝试删除文件，清理失败记录日志供人工处理。

目前仅实现文件上传、论文记录保存，未触发C的解析服务，parseStatus/indexStatus均为PENDING；不能作为完整F02/F03验收。
下一步与C约定上传后的解析触发方式；与D对接papers表（无需更改现有schema）。
当前未实现列表、详情、下载、删除。测试使用模拟Mapper和临时目录，不需要真实数据库。
真实联调顺序：注册→登录→带token上传。SQL迁移仍由D维护。
