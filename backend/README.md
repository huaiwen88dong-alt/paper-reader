# Java 后端

当前已接入用户认证、论文、笔记和课题组接口。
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

## F02/F03 重试与删除联调

在 `/api/v1/papers/{paperId}` 下，上传者可通过 `POST parse-retry` 和
`POST index-retry` 重试失败阶段。成功返回 PENDING，客户端继续轮询 parse-status。
索引重试不增加版本号。删除使用 `DELETE /api/v1/papers/{paperId}`。

C 接入时提供一个实现 `paper.service.PaperProcessing` 的 Spring Bean。

- `enqueue` 应在有界执行器接收任务后返回，拒绝时抛异常。解析从原 PDF 开始，
  完成后继续索引。单独重建索引时，复用原版本切片，按论文和版本清理旧点。
  消费者按论文互斥并原子认领 PENDING，重启时恢复未完成任务。
- `removeVectors` 等待本论文在途操作退出，只清理指定论文的所有版本，
  确认清理完成后返回。超时或失败必须抛异常。B 在网络调用前关闭 READY，
  调用后复查关联记录，数据库提交后再清理 PDF。若磁盘清理失败，按
  `paperFileCleanupFailed` 日志中的存储键人工核对并清理孤立文件。
- 未注册此 Bean 时，重试和需要清理向量的删除返回 50001，保留数据库原文。
  未启动处理且无切片、无业务关联的待处理上传仍可删除。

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


## F02 列表、详情和文件读取

- GET /api/v1/papers?q=关键词&scope=all&page=1&pageSize=20：默认查询本人及有效组授权论文，scope=owned仅本人；按创建时间、ID倒序，最大每页100。
- GET /api/v1/papers/{paperId}：论文详情；没有权限或不存在返回404。
- GET /api/v1/papers/{paperId}/file：PDF二进制响应，inline显示，前端携带Bearer后获取Blob，可用于PDF.js和下载；不套JSON。

三个接口均需Bearer token，并在服务层检查当前用户。SQL通过有效group_papers及group_members判断组授权，用EXISTS避免重复论文。
真实MySQL联调需要D提供users、papers、group_papers、group_members等相关表；模拟Mapper测试不验证实际SQL，因此撤回发布、非组员、跨组及去重须在数据库准备后补集成验证。
新增PaperReadTest覆盖搜索分页参数、空列表、无授权、文件读取、文件缺失及目录越界。未改变API合同或数据库迁移。


## 论文信息修改与状态查询

PATCH /api/v1/papers/{paperId}，JSON 可传 title、authors、abstractText、keywords，只有上传者可修改。
省略字段保持原值；显式null返回400，清空可选文本可传空字符串；空对象不修改。
标题不得为空白且最长300；其余长度与接口文档一致。不替换文件、不修改解析或索引状态。
GET /api/v1/papers/{paperId}/parse-status，返回 parseStatus、pageCount、parseError、indexStatus、indexError、indexVersion。
有论文访问权限才可查询；状态只读，不触发解析。前端可每2–3秒轮询，离开页面停止。
新增UpdatePaperRequest及PaperStatusResponse；修改仍由原Controller/Service/Mapper完成。
PaperReadTest新增状态权限、非上传者拒绝修改、部分更新及参数检查；实际SQL需待D建表后集成验证。


## F06 私人笔记

POST /api/v1/papers/{paperId}/notes：JSON content必填，type默认GENERAL，可传title、pageNo、sourceMessageId。
GET /api/v1/papers/{paperId}/notes?page=1&pageSize=20：仅本人，按创建时间及ID倒序，最大100条/页。
PATCH /api/v1/notes/{noteId}：可改type、title、content、pageNo；省略保持不变，显式null暂拒绝；来源消息不可改。
DELETE /api/v1/notes/{noteId}：删除自己的笔记，成功200、data为null。

均需Bearer。创建需当前论文访问权；历史读取、修改和删除仅检查笔记归属，组撤回后仍可管理私人记录。
页码需已知PDF页数且在范围内；未解析时可不传页码。sourceMessageId须属于本人同论文ASSISTANT消息。
P0接受GENERAL/QUESTION/INSIGHT；READING_CARD属P2暂不开放。不自动将私人笔记公开。
数据库迁移由D提供notes及相关表；此处不自动建表。新增NoteServiceTest使用模拟Mapper，无需数据库。
真实联调还需验证SQL、生成ID、外键及跨用户隔离。未实现或修改前端。


## F07 课题组基础功能

- POST /api/v1/groups：JSON name、description?；201返回Group，创建者为该组MENTOR。
- GET /api/v1/groups：page/pageSize，返回本人加入的组，创建时间和ID倒序。
- GET /api/v1/groups/{groupId}：仅成员可读，返回myRole。
- GET /api/v1/groups/{groupId}/members：仅成员可读，分页返回成员，加入时间及用户ID升序。
- POST /api/v1/groups/{groupId}/members：导师传username、role?；默认且仅支持STUDENT，201；重复409、账号不存在404。

均需Bearer。非组员访问隐藏为404，组内学生添加成员返回403。组角色不代表全局教师身份。
创建组与创建导师成员关系放在同一事务；添加成员由数据库复合主键兜底处理并发重复。
复用已有UserMapper，新增GroupServiceTest覆盖权限、重复成员、参数及事务代理回滚。
测试中事务回滚使用模拟事务管理器，不代表真实MySQL数据回滚已验证；仍需D提供research_groups及group_members迁移后集成测试。
本阶段未实现组论文发布和撤回，不提供删除组、移除成员。数据库迁移及接口合同不变。


## F07 组内论文发布

POST /api/v1/groups/{groupId}/papers，JSON {"paperId":"4"}；201返回GroupPaper。
GET /api/v1/groups/{groupId}/papers?q=关键词&page=1&pageSize=20；仅成员可查，只返回有效发布，发布时间及论文ID倒序。
DELETE /api/v1/groups/{groupId}/papers/{paperId}；导师撤回，200、data:null。已撤回重复请求成功，不存在的发布返回404。

仅组内导师能发布或撤回，发布限本人上传论文；有效发布重复提交409，撤回后允许重新发布。
发布和撤回使用事务及组行锁协调并发；撤回保留group_papers历史，不删除论文、笔记或会话。
现有PaperMapper的授权SQL只承认withdrawn_at为NULL的发布；撤回一组不影响上传者和其他仍有授权的组。
GroupPaperTest使用模拟Mapper验证规则；真实MySQL并发、撤回后的文件权限及SQL过滤仍待D建表后集成验证。
本实现分页逐条通过PaperService读取论文，存在每页多次查询；课程规模先保持服务边界，后续按实际性能优化。
