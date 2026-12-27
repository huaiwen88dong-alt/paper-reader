# Java 后端

当前已接入用户认证、论文、笔记、课题组、讨论反馈及真实 RAG。
Java 源码目标版本为 17；Spring Boot 3.5.16、Spring AI 1.1.5。完整路径和限制见 [RAG 交接](../docs/05_RAG实施与验收.md)。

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
  ai/                              Java 解析、切片、索引、检索、模型、引用及会话
  discussion/                      D 的评论和阅读反馈接口
```

B 的每个业务模块划分为 controller、service、service/impl、mapper、entity、dto/request、dto/response。
package-info.java 说明该层用途，业务类在实现对应功能时添加，避免空 Controller 被误认为可用接口。
调用方向：Controller → Service → Mapper；Entity 对应数据库，DTO 对应前后端数据。

## F02/F03 重试与删除联调

在 `/api/v1/papers/{paperId}` 下，上传者可通过 `POST parse-retry` 和
`POST index-retry` 重试失败阶段。成功返回 PENDING，客户端继续轮询 parse-status。
索引重试不增加版本号。删除使用 `DELETE /api/v1/papers/{paperId}`。

`ai.index.IndexService` 已实现 `paper.service.PaperProcessing`，通过 `AI_ENABLED=true` 启用。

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

先按 [数据库交接说明](../deploy/README.md) 创建 MySQL 空库，配置 DB_USERNAME、DB_PASSWORD、JWT_SECRET 和固定的 PAPER_STORAGE_DIR。启动 PaperReaderApplication 后，Flyway 自动运行 db/migration 下的脚本。默认服务端口 8080。无需预置账号。

在 backend 目录执行 mvn test 可运行原有测试。真实 MySQL、重启和备份恢复测试见交接说明。

## F01 注册登录

注册：POST /api/v1/auth/register，JSON 为 username、password、displayName，成功 201，仅返回用户信息，不自动登录。
登录：POST /api/v1/auth/login，JSON 为 username、password，成功返回 token。
用户：GET /api/v1/users/me，请求头 Authorization: Bearer <token>。
密码按 UTF-8 校验 8–72 字节；账号转小写，重复注册 409；无效凭证 401。

## PDF 上传（F02/F03）

POST /api/v1/papers，需 Authorization: Bearer <token>，请求体选择 multipart/form-data。
file 为 PDF 文件，title 必填；authors、abstractText、keywords 可选。
限制20 MiB，扩展名.pdf、MIME application/pdf及%PDF-签名须同时符合；允许签名前有限 ASCII 空白以兼容实际资料，其他前缀拒绝。之后由 PDFBox 完整解析。
PAPER_STORAGE_DIR 配置非公开文件目录，默认相对于工作目录的 storage/papers，不对外提供静态访问。
返回201及 Paper 数据；不包含 storageKey。入库失败尝试删除文件，清理失败记录日志供人工处理。

AI_ENABLED=true 时上传触发异步解析与索引；仅双 READY 允许问答。禁用 AI 的业务测试模式不启动模型，上传保持 PENDING。

测试使用模拟Mapper和临时目录，不需要真实数据库。
真实联调顺序：注册→登录→带token上传。SQL迁移仍由D维护。


## F02 列表、详情和文件读取

- GET /api/v1/papers?q=关键词&scope=all&page=1&pageSize=20：默认查询本人及有效组授权论文，scope=owned仅本人；按创建时间、ID倒序，最大每页100。
- GET /api/v1/papers/{paperId}：论文详情；没有权限或不存在返回404。
- GET /api/v1/papers/{paperId}/file：PDF二进制响应，inline显示，前端携带Bearer后获取Blob，可用于PDF.js和下载；不套JSON。

三个接口均需Bearer token，并在服务层检查当前用户。SQL通过有效group_papers及group_members判断组授权，用EXISTS避免重复论文。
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


## F07 课题组基础功能

- POST /api/v1/groups：JSON name、description?；201返回Group，创建者为该组MENTOR。
- GET /api/v1/groups：page/pageSize，返回本人加入的组，创建时间和ID倒序。
- GET /api/v1/groups/{groupId}：仅成员可读，返回myRole。
- GET /api/v1/groups/{groupId}/members：仅成员可读，分页返回成员，加入时间及用户ID升序。
- POST /api/v1/groups/{groupId}/members：导师传username、role?；默认且仅支持STUDENT，201；重复409、账号不存在404。

均需Bearer。非组员访问隐藏为404，组内学生添加成员返回403。组角色不代表全局教师身份。
创建组与创建导师成员关系放在同一事务；添加成员由数据库复合主键兜底处理并发重复。
复用已有UserMapper，新增GroupServiceTest覆盖权限、重复成员、参数及事务代理回滚。


## F07 组内论文发布

POST /api/v1/groups/{groupId}/papers，JSON {"paperId":"4"}；201返回GroupPaper。
GET /api/v1/groups/{groupId}/papers?q=关键词&page=1&pageSize=20；仅成员可查，只返回有效发布，发布时间及论文ID倒序。
DELETE /api/v1/groups/{groupId}/papers/{paperId}；导师撤回，200、data:null。已撤回重复请求成功，不存在的发布返回404。

仅组内导师能发布或撤回，发布限本人上传论文；有效发布重复提交409，撤回后允许重新发布。
发布和撤回使用事务及组行锁协调并发；撤回保留group_papers历史，不删除论文、笔记或会话。
现有PaperMapper的授权SQL只承认withdrawn_at为NULL的发布；撤回一组不影响上传者和其他仍有授权的组。
本实现分页逐条通过PaperService读取论文，存在每页多次查询；课程规模先保持服务边界，后续按实际性能优化。

## F08 评论与阅读反馈

带登录令牌调用。发布路径为 `/api/v1/groups/{groupId}/papers/{paperId}`。用户身份取自 JWT，组角色按当前组查询。路径和响应中的 ID 使用十进制字符串。

| 方法 | 地址 | 请求与响应 |
|---|---|---|
| GET | 发布路径 + /comments | page、pageSize 可选，按时间和 ID 升序，已删评论保留空正文占位 |
| POST | 发布路径 + /comments | `{"content":"讨论内容","parentId":"12"}`，根评论省略 parentId，最多 2000 字符，返回 201 |
| DELETE | /api/v1/comments/{commentId} | 仅作者或本组导师，成功返回 200 和空 data |
| POST | 发布路径 + /feedback | `{"content":"阅读反馈"}`，最多 4000 字符，可重复提交，返回 201 |
| GET | 发布路径 + /feedback | 按时间和 ID 降序，导师看该组该论文全部，学生仅看自己的反馈及条数 |

分页默认 1、20，每页最多 100 条。请求参数非法返回 400。未登录返回 401，其他学生删除他人评论返回 403。未发布、已撤回、非成员或无效回复对象返回 404。写入时锁定活跃发布，回复时检查并锁定同组同论文的未删父评论。撤回不清除历史。
