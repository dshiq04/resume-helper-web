# jobtrack-aigc

履途 ResumeTrail 的 AI 应用模块，技术栈：**Python 3.11 + FastAPI + LangChain（OpenAI）+ LangGraph + SQLAlchemy 2.x 异步（MySQL / PostgreSQL）**。

当前完成的是准备工作：基础工程骨架、环境文件、FastAPI 健康检查 GET 接口、LangChain OpenAI 模型工厂、LangGraph 示例工作流与数据库会话基础封装。

## 目录结构

```text
jobtrack-aigc/
├── app/
│   ├── main.py                     # FastAPI 入口、CORS、lifespan
│   ├── core/
│   │   ├── config.py               # pydantic-settings 配置（按 APP_ENV 加载 env 文件）
│   │   └── logging.py              # 日志初始化
│   ├── api/
│   │   ├── router.py               # /api/aigc 前缀路由汇总
│   │   └── routes/health.py        # GET /api/aigc/health 测试接口
│   ├── schemas/health.py           # 响应模型
│   ├── db/
│   │   ├── base.py                 # ORM Base（后续建表模型继承）
│   │   └── session.py              # 异步引擎 / 会话 / 连通性检查 / 关闭
│   ├── llm/openai.py               # LangChain ChatOpenAI 工厂（懒加载）
│   └── graph/basic_graph.py        # LangGraph 基础工作流示例
├── env/
│   ├── .env.example                # 环境变量模板
│   ├── .env.dev                    # 开发环境
│   ├── .env.test                   # 测试环境
│   └── .env.prod                   # 生产环境
├── tests/test_health.py            # 健康检查 / 基础图 / DB URL 测试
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
- OpenAI：`OPENAI_API_KEY`、`OPENAI_BASE_URL`（OpenAI 兼容接口均可）、`OPENAI_MODEL`

也可直接填写完整异步连接串 `DATABASE_URL`，优先级高于分项配置。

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

返回示例：

```json
{
  "status": "ok",
  "service": "jobtrack-aigc",
  "version": "0.1.0",
  "env": "dev",
  "timestamp": "2026-12-22T13:00:00+00:00"
}
```

- 该接口不依赖数据库与 OpenAI，未填写凭据时也可启动验证。
- 接口文档（dev / test）：<http://127.0.0.1:18090/docs>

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

## 当前基础模块说明

- `app/db/session.py`：SQLAlchemy 2.x 异步引擎首次使用时才创建，未配置数据库也能正常启动；提供 `get_session()` 依赖与 `ping_database()`。
- `app/llm/openai.py`：`get_chat_model()` 返回 `langchain_openai.ChatOpenAI`，调用时才校验 `OPENAI_API_KEY`。
- `app/graph/basic_graph.py`：`run_basic_graph(question)` 运行一个占位 LangGraph 状态图，后续替换为大模型 / 检索 / 工具调用节点。
