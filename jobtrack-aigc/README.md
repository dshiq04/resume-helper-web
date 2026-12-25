# jobtrack-aigc

履途 ResumeTrail 的 AI 应用模块，技术栈：**Python 3.11 + FastAPI + LangChain（OpenAI 默认，Anthropic 可选）+ LangGraph + langchain-redis + SQLAlchemy 2.x 异步（MySQL / PostgreSQL）+ PyJWT + redis.asyncio**。

当前已完成：基础工程骨架、环境文件、FastAPI 健康检查接口、LangChain 模型工厂、LangGraph 示例工作流、langchain-redis 会话/向量存储、文档解析与文本切分、全局异常处理器与文件日志、GET/POST/PUT/DELETE 方法拦截器、Accept-Language 多语言报错、PyJWT 鉴权 + Redis 会话 + SQLAlchemy 持久化的认证基础流程（参照 Java 项目 1:1 实现）。

## 目录结构

```text
jobtrack-aigc/
├── app/
│   ├── main.py                     # FastAPI 入口、CORS、lifespan
│   ├── core/
│   │   ├── config.py               # pydantic-settings 配置（按 APP_ENV 加载 env 文件）
│   │   ├── logging.py              # 日志初始化（控制台 + logs 目录滚动文件）
│   │   ├── exception_handlers.py   # 全局异常处理器
│   │   ├── interceptors.py         # RequestTrace / Language / GET-DELETE 频次 / 写请求幂等
│   │   ├── exceptions.py           # BusinessException / ErrorCodes
│   │   ├── i18n.py                 # Accept-Language 解析 + properties 翻译
│   │   ├── security.py             # PyJWT 签发校验 + Redis 会话 + 登录失败锁定
│   │   ├── redis.py                # redis.asyncio 客户端
│   │   ├── snowflake.py            # 字符串雪花 ID 生成
│   │   └── context.py              # requestId / language 上下文变量
│   ├── api/
│   │   ├── router.py               # /api/aigc 前缀路由汇总
│   │   ├── deps.py                 # FastAPI Security（HTTPBearer）+ JWT/Redis 会话校验依赖
│   │   ├── response.py             # Result 统一响应构造
│   │   └── routes/
│   │       ├── health.py           # GET /api/aigc/health 测试接口
│   │       └── auth.py             # /api/aigc/auth/** 登录注册、当前用户、退出、协议
│   ├── schemas/
│   │   ├── base.py                 # CamelModel（snake_case 字段，camelCase JSON）
│   │   ├── common.py               # Result<T>
│   │   ├── auth.py                 # LoginRequest / RegisterRequest / UserVO 等
│   │   └── health.py               # 健康检查响应模型
│   ├── models/system.py            # SQLAlchemy ORM：sys_user / sys_tenant / permission / profile 等
│   ├── services/auth_service.py    # 认证与账号业务（参照 Java AuthServiceImpl）
│   ├── i18n/messages_*.properties  # zh-CN(默认回退) / zh-TW / en / ja / ko / ru 报错文案
│   ├── db/
│   │   ├── base.py                 # ORM Base
│   │   └── session.py              # 异步引擎 / 会话 / 连通性检查 / 关闭
│   ├── llm/
│   │   ├── factory.py              # 聊天模型统一工厂（默认 openai，可切 anthropic）
│   │   ├── openai.py               # ChatOpenAI 工厂
│   │   ├── anthropic.py            # ChatAnthropic 工厂
│   │   └── embeddings.py           # OpenAIEmbeddings 工厂
│   ├── memory/redis_store.py       # langchain-redis：会话历史 / 向量存储 / 检索
│   ├── rag/
│   │   ├── splitter.py             # langchain-text-splitters 文本切分
│   │   └── documents.py            # PDF/DOCX/Excel/CSV/TXT/MD 文档解析
│   └── graph/basic_graph.py        # LangGraph 基础工作流示例
├── env/
│   ├── .env.example                # 环境变量模板
│   ├── .env.dev                    # 开发环境
│   ├── .env.test                   # 测试环境
│   └── .env.prod                   # 生产环境
├── tests/                          # 健康检查、模型切换、Redis 配置、文档解析测试
├── requirements.txt
├── requirements-dev.txt
├── pytest.ini
├── Dockerfile
└── .dockerignore
```

## 环境文件

- 通过进程环境变量 `APP_ENV` 选择环境，默认 `dev`，加载 `env/.env.{APP_ENV}`。
- 本地临时覆盖可创建 `jobtrack-aigc/.env`（已加入 `.gitignore`），只写要覆盖的变量。
- 优先级：进程环境变量 > `.env` > `env/.env.{APP_ENV}`。

| 环境 | 配置文件 | 监听 | 数据库（默认 MySQL，可切 PostgreSQL） | 接口文档 |
| --- | --- | --- | --- | --- |
| dev | `env/.env.dev` | `127.0.0.1:18090` | `jobtrack` | 开启 |
| test | `env/.env.test` | `0.0.0.0:18091` | `jobtrack_test` | 开启 |
| prod | `env/.env.prod` | `0.0.0.0:18090` | 容器服务名 `mysql` / `jobtrack` | 关闭 |

### 待填写项

三个环境文件中以下字段已留空，拿到信息后填写即可：

- MySQL：`DB_TYPE=mysql`、`DB_HOST`、`DB_PORT`、`DB_NAME`、`DB_USERNAME`、`DB_PASSWORD`
- PostgreSQL：改为 `DB_TYPE=postgresql`、`DB_PORT=5432`（文件内均附注释示例），驱动已内置 `asyncpg`
- OpenAI（默认 LLM 与 Embedding）：`OPENAI_API_KEY`、`OPENAI_BASE_URL`（OpenAI 兼容接口均可）、`OPENAI_MODEL`、`EMBEDDING_MODEL`
- Anthropic（可选）：`LLM_PROVIDER=anthropic` 时填写 `ANTHROPIC_API_KEY`、`ANTHROPIC_BASE_URL`、`ANTHROPIC_MODEL`
- Redis（langchain-redis + redis.asyncio）：`REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`、`REDIS_DB`，或直接填写 `REDIS_URL`
- JWT / 安全：`JWT_SECRET`、`JWT_TTL_HOURS`、`AUTH_REDIS_KEY_PREFIX`、`OAUTH_JWK_FILE`、`OAUTH_JWKS_URI`、`LOGIN_MAX_FAILURES`、`LOGIN_LOCK_MINUTES`、`IDEMPOTENCY_TTL_SECONDS`、`REQUEST_ID_FREQ_MAX_REQUESTS`、`REQUEST_ID_FREQ_TTL_SECONDS`
  - `JWT_SECRET` 需与 Java 主后端 `app.jwt.secret` 一致；`AUTH_REDIS_KEY_PREFIX` 默认 `jobtrack:`，需与 Java `redis.key-prefix` 一致；Redis `REDIS_DB` 也需与主后端一致，登录会话与 OAuth 会话才能共享。
  - `OAUTH_JWK_FILE` 指向 Java 授权服务器使用的 `oauth2-jwk.json`；留空时自动读取仓库内 `jobtrack-web/data/keys/oauth2-jwk.json` 与历史 `data/keys/oauth2-jwk.json`。容器化或分开部署时请挂载同一份密钥文件并配置该环境变量；也可以配置 `OAUTH_JWKS_URI=http://<主后端地址>:18080/oauth2/jwks`，由 AIGC 直接拉取并缓存 Spring Boot 授权服务器的公钥（推荐，密钥轮换时自动刷新）。
- 日志：`LOG_DIR`（默认 `logs`，写入 `jobtrack-aigc/logs/jobtrack-aigc.log` 与 `jobtrack-aigc-error.log`）

也可直接填写完整连接串 `DATABASE_URL` / `REDIS_URL`，优先级高于分项配置。
注意：`RedisChatMessageHistory` 与 `RedisVectorStore` 依赖 Redis Stack（RedisJSON + RediSearch 模块）；登录会话、幂等与限流只使用普通 Redis 命令。

## 本地启动（Windows，全局 Python）

```powershell
cd E:\testforhome\resume-helper\resume-helper-web\jobtrack-aigc

# 首次使用：把依赖安装到全局 Python（已安装可跳过）
python -m pip install -r requirements.txt

# 启动（默认 dev 环境，监听 127.0.0.1:18090）
python -m app.main
```

等价写法：

```powershell
python -m uvicorn app.main:app --host 127.0.0.1 --port 18090 --reload
```

```bash
# 切换环境示例
# PowerShell: $env:APP_ENV="test"; python -m app.main
# Git Bash:   APP_ENV=prod python -m app.main
```

> 说明：`requirements.txt` 仅包含 ASCII 注释，避免 Windows 下旧版 pip 按 GBK 解码 UTF-8 中文注释时报错。
> 如确实需要隔离环境，也可以使用 `.venv` 虚拟环境安装同一份依赖。

## 测试接口

```bash
curl http://127.0.0.1:18090/api/aigc/health
```

返回示例（所有接口与全局异常统一返回 `Result<T>`）：

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "status": "ok",
    "service": "jobtrack-aigc",
    "version": "0.1.0",
    "env": "dev",
    "timestamp": "2026-12-23 02:45:48"
  }
}
```

- 对应 Java `Result<T>`：`code` / `message` / `errorCode`（失败时可选）/ `data`（失败时不返回）。
- 空值裁剪组件：所有响应序列化时递归移除值为 `null` 的字段（对应 Jackson `non_null`），不返回空对象属性。
- 时间格式统一为 `yyyy-MM-dd HH:mm:ss`（如 `2026-12-23 02:45:48`），使用服务器系统时区，不带毫秒与时区偏移。

- 该接口不依赖数据库与 OpenAI，未填写凭据时也可启动验证。
- 接口文档（dev / test）：<http://127.0.0.1:18090/docs>
- Swagger UI 右上角 Authorize 已参照 Java `OpenApiConfig` 配置 3 个方案：
  - `bearer-jwt`：填写登录返回的 JWT（Swagger 自动加 `Bearer ` 前缀）
  - `request-id`：填写 UUID，所有请求自动携带 `X-Request-Id`
  - `accept-language`：填写 `zh-CN` / `zh-TW` / `en` / `ja` / `ko` / `ru`，所有请求自动携带 `Accept-Language`

## 单元测试

```powershell
python -m pip install -r requirements-dev.txt
python -m pytest
```

## Docker

```bash
# 在 jobtrack-aigc 目录下构建
docker build -t jobtrack-aigc .
docker run -d --name jobtrack-aigc -p 18090:18090 --env-file env/.env.prod jobtrack-aigc
```

生产环境建议通过部署环境变量注入 `DB_*`、`OPENAI_API_KEY` 等真实密钥，不要提交到仓库。

## 统一异常、日志、国际化与拦截器

- **全局异常处理器** `app/core/exception_handlers.py`：统一捕获 `BusinessException`、请求参数校验异常、HTTP 404/405、SQLAlchemy 异常与未处理异常，全部返回 `{"code": ..., "message": ..., "errorCode": ...}`（失败不返回 `data`，无错误码时省略 `errorCode`），HTTP 状态码与 `code` 一致。
- **日志**：写入 `jobtrack-aigc/logs/jobtrack-aigc.log`（全级别，50MB 滚动 30 份）和 `jobtrack-aigc-error.log`（ERROR），日志格式包含 `[requestId] [language]`；每次请求由 `RequestTraceMiddleware` 生成/透传 `X-Request-Id` 并回写响应头。
- **多语言报错**：解析请求头 `Accept-Language`（`zh-CN` 默认、`zh-TW`、`en`、`ja`、`ko`、`ru`），翻译文件位于 `app/i18n/messages_<locale>.properties`（沿用 Java 项目的 properties 文案，zh-CN 与 Java 一致回退中文原文）。
- **方法拦截器** `app/core/interceptors.py`：
  - `GET` / `DELETE` 携带 `X-Request-Id` 时在 Redis 按 10 分钟窗口计数，达到 5 次返回 429（`too_many_requests`），超过 64 字符的标识放行。
  - `POST` / `PUT` / `PATCH` / `DELETE` 携带 `X-Request-Id` 时在 Redis 做 10 分钟幂等占位，重复提交返回 409；标识超过 64 字符返回 400；请求失败（>=400）自动释放标识。
  - 未携带 `X-Request-Id` 的请求保持兼容直接放行；Redis 不可用时记录告警并放行。

## 认证流程（参照 Java 项目 1:1）

接口前缀为 `/api/aigc/auth`（主后端仍为 `/api/auth`，独立端口部署避免冲突；如需与前端 1:1 可调整路由前缀）。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/aigc/auth/status` | 探测登录态（可选 JWT） |
| POST | `/api/aigc/auth/login` | 登录，校验密码 / 启用状态 / 封禁 / 登录锁定，签发 JWT 并写 Redis 会话 |
| POST | `/api/aigc/auth/register` | 注册：创建租户、用户、权限、协议记录、联系方式，直接返回登录态 |
| GET | `/api/aigc/auth/me` | 当前登录用户（需 `Authorization: Bearer <token>`） |
| PUT | `/api/aigc/auth/me` | 修改昵称 |
| POST | `/api/aigc/auth/logout` | 退出当前会话（删除 Redis 会话，token 立即失效） |
| GET | `/api/aigc/auth/online` | 本人在线状态 |
| GET / POST | `/api/aigc/auth/agreement` | 查询 / 补签用户协议 |

实现要点：

- **JWT / 令牌校验（与 Java 端保持一致）**：
  - 登录 JWT：PyJWT HS256，使用与 Java 相同的 `JWT_SECRET`，payload 与 Java `JwtService` 一致（`sub`、`tenantId`、`username`、`displayName`、`role`、`sid`、`iat`、`exp`），拒绝 `mfa=true` 的票据当访问令牌。
  - OAuth 2.1 单点登录令牌：RS256 验签，读取与 Java 相同的 JWK 文件（`OAUTH_JWK_FILE`，默认自动查找 `jobtrack-web/data/keys/oauth2-jwk.json` 及历史 `data/keys/oauth2-jwk.json`，支持多密钥验签）；校验 `oauth_sid` / `sid` / `jti` / `exp`，并在 Redis 核对 `{prefix}oauth2:sso:<oauth_sid>` 会话与令牌剩余有效期。
  - 登录会话、OAuth 会话、封禁与维护状态使用与 Java 相同的 Redis 前缀（`AUTH_REDIS_KEY_PREFIX`，默认 `jobtrack:`），两端签发的登录会话互相认可；令牌被 Java 端退出、踢出、注销或进入维护后，AIGC 端会按相同规则拒绝。
- **请求校验**：`fastapi.security.HTTPBearer` 依赖（`app/api/deps.py`）解析 `Authorization: Bearer`，先按登录 HS256 JWT 解析，失败后再按 OAuth 2.1 RS256 JWT 解析（与 Java `JwtAuthenticationFilter` 顺序一致）；校验签名/有效期与 Redis 会话，封禁用户返回 403，维护期间非管理员/TESTER 返回 503；未登录返回 401（`Not signed in` / `用户未登录`），并提供 `require_roles` / `require_permission` 依赖工厂。
- **Redis 会话**：使用 `redis.asyncio` 操作 `session:<sid>`、`user:<userId>:sessions`、`tenant:<tenantId>:online`，与 Java `SessionService` 键结构一致（登录会话前缀取 `AUTH_REDIS_KEY_PREFIX`，AIGC 模块自身缓存/会话历史等仍使用 `REDIS_KEY_PREFIX`）。
- **作为单点登录资源服务接入 Spring Boot OAuth 2.1 授权服务器**：
  1. 用户在 Spring Boot 授权服务器完成登录与授权，目前浏览器扩展或任意 OAuth 2.1 客户端通过 Authorization Code + PKCE 获得：
     ```json
     {
       "access_token": "eyJhbGciOiJSUzI1NiIsImtpZCI6...",
       "token_type": "Bearer",
       "expires_in": 604800,
       "refresh_token": "...",
       "scope": "dashboard applications resumes job_fairs shares statistics trash"
     }
     ```
  2. AIGC 配置：
     - `JWT_SECRET` 与 Spring Boot `app.jwt.secret` 一致（兼容普通登录 JWT）
     - `AUTH_REDIS_KEY_PREFIX=jobtrack:` 且 `REDIS_DB` 与主后端一致（共享登录会话与 OAuth 会话）
     - `OAUTH_JWKS_URI=http://<springboot-host>:18080/oauth2/jwks`（推荐，AIGC 自动拉取并缓存 Spring Boot 公钥）或 `OAUTH_JWK_FILE` 指向同一个 `oauth2-jwk.json`
  3. 调用 AIGC 接口时在请求头携带：
     ```http
     Authorization: Bearer <access_token>
     Content-Type: application/json
     ```
     AIGC 会用 Spring Boot 的 JWKS 验签 RS256、检查 `exp`、`oauth_sid`/`sid`/`jti`，再核对 Redis 中的 OAuth 会话和登录会话；未退出、未过期、未被封禁且不在维护中即放行并执行对应 AIGC 接口。
  4. access_token 过期后由客户端用 refresh_token 向 Spring Boot `/oauth2/token` 续期，无需重新登录：
     ```http
     POST http://<springboot-host>:18080/oauth2/token
     Content-Type: application/x-www-form-urlencoded

     grant_type=refresh_token&refresh_token=<refresh_token>&client_id=resumetrail-extension
     ```
     刷新后拿到新的 `access_token` 和轮换后的 `refresh_token`，继续携带新的 `access_token` 访问 AIGC 接口即可；退出单点登录后 OAuth 会话被删除，access_token 与 refresh_token 均立即失效。
  5. 前端/AIGC 接口调用示例：
     ```ts
     // jobtrack-ui/src/utils/aigc-request.ts 已优先使用 AIGC 独立令牌，
     // 没有时回退到主后端 localStorage 的 jobtrack.token（主登录或 SSO access_token）。
     const res = await fetch("/api/aigc/auth/me", {
       headers: { Authorization: `Bearer ${token}` },
     });
     ```
     Python 调用示例：
     ```python
     import httpx

     headers = {"Authorization": f"Bearer {access_token}"}
     async with httpx.AsyncClient(base_url="http://127.0.0.1:18090") as client:
         r = await client.get("/api/aigc/auth/me", headers=headers)
         print(r.json())
     ```
- **SQLAlchemy**：`app/models/system.py` 映射 `sys_tenant`、`sys_user`、`sys_permission`、`sys_user_permission`、`sys_user_ban`、`user_profile`、`user_agreement`（主键为 VARCHAR(50) 字符串雪花 ID），业务通过 `AsyncSession` 操作数据库，数据库表结构与 Java 项目 Flyway 迁移后的库共用。
- **简化说明**：当前 AIGC 模块登录/注册直接接收 Java 解密后的明文 DTO JSON（`LoginRequest` / `RegisterRequest`，camelCase 字段与 Java DTO 一致），图形验证码、RSA 表单解密与 2FA 尚未迁移。

## 当前基础模块说明

- `app/db/session.py`：SQLAlchemy 2.x 异步引擎首次使用时才创建，未配置数据库也能正常启动；提供 `get_session()` 依赖与 `ping_database()`。
- `app/llm/factory.py`：`get_chat_model()` 默认返回 `langchain_openai.ChatOpenAI`；设置 `LLM_PROVIDER=anthropic` 后返回 `langchain_anthropic.ChatAnthropic`。模型在调用时才校验对应 API Key。
- `app/llm/embeddings.py`：`get_embeddings()` 返回 `OpenAIEmbeddings`（Anthropic 不提供 embedding 接口）。
- `app/memory/redis_store.py`：
  - `get_chat_history(session_id)` / `save_chat_messages` / `load_chat_messages`：基于 `RedisChatMessageHistory` 存储会话内容。
  - `get_vector_store()` / `add_texts_to_vector_store` / `similarity_search`：基于 `RedisVectorStore` 存储与检索 embedding。
  - `ping_redis()`：Redis 连通性检查。
- `app/rag/splitter.py`：`split_text()` 使用 `langchain_text_splitters.RecursiveCharacterTextSplitter` 切分文本。
- `app/rag/documents.py`：`load_documents(path)` 支持 PDF（pypdf）、DOCX（docx2txt）、Excel（pandas + openpyxl）、CSV、TXT、Markdown。
- `app/graph/basic_graph.py`：`run_basic_graph(question)` 运行一个占位 LangGraph 状态图，后续替换为大模型 / 检索 / 工具调用节点。
