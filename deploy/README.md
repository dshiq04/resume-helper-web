# 履途 ResumeTrail GitLab CI 部署说明

## 目录结构

```
deploy/
├── Dockerfile                    # 后端运行镜像（eclipse-temurin:21-jre-alpine，官方最小 JRE 21）
├── nginx/
│   └── resume-helper.conf        # 前端 nginx 配置（CI 直接 docker cp 进 nginx 容器）
└── README.md
```

## 环境要求（openEuler 虚拟机）

| 组件 | 要求 |
|---|---|
| GitLab | Docker 容器部署 |
| GitLab Runner | Docker 容器部署，executor = docker，标签 `docker` |
| Docker 网络 | 已创建自定义网络 `dshiq04`（可用 `DEPLOY_HOST_DIR` 同级的 `DOCKER_NETWORK` 变量修改），Java 后端与 Python AIGC 都加入该网络，通过服务名访问 `mysql` / `redis` |
| MySQL / Redis | 以容器名 `mysql` / `redis` 加入 `dshiq04` 网络（生产默认账号密码与 `application-prod.yml`、`jobtrack-aigc/env/.env.prod` 保持一致） |
| nginx | 宿主机直装 nginx，需放行 81 端口，详见下方说明 |

### Runner 关键配置

编辑 `/srv/gitlab-runner/config/config.toml`（宿主机挂载出来的路径），给对应 runner 加上 docker.sock：

```toml
[runners.docker]
  volumes = ["/var/run/docker.sock:/var/run/docker.sock", "/cache"]
```

改完执行 `docker restart gitlab-runner` 生效。

### nginx 端口说明

`deploy/nginx/resume-helper.conf` 中写的是 `listen 81`，部署时由 CI 渲染占位符后写入宿主机 `/etc/nginx/conf.d/`，并执行 `nginx -t && systemctl reload nginx`。请确保宿主机 nginx 已安装并放行 81 端口；若改用 `listen 80`，请同步修改 `deploy/nginx/resume-helper.conf`。

## 必须在 GitLab 中配置的变量

项目 → Settings → CI/CD → Variables（勾选 Masked）：

| 变量 | 必填 | 说明 |
|---|---|---|
| `JWT_SECRET` | ✅ | JWT 签名密钥，缺失后端启动失败 |
| `STORAGE_SECRET` | ✅ | 文件存储加密密钥 |
| `DB_PASSWORD` | 建议 | PostgreSQL 密码 |
| `REDIS_PASSWORD` | 建议 | Redis 密码 |
| `CORS_ALLOWED_ORIGINS` | 可选 | 前端站点地址，同域部署可留默认 `*` |
| `FRONTEND_URL` | 建议 | 前端对外访问地址（默认 `http://192.168.150.10:81`），OAuth 2.1 登录/授权/回调页跳转基址，扩展与前端分离部署时必须可被浏览器访问 |
| `AIGC_PIP_INDEX_URL` | 可选 | Python 依赖源，默认阿里云国内源 `https://mirrors.aliyun.com/pypi/simple/` |
| `AIGC_DB_PASSWORD` / `OPENAI_API_KEY` 等 | 可选 | 仅当变量非空时覆盖 AIGC 镜像内 `env/.env.prod`（`APP_ENV=prod`）中的数据库、Redis、大模型参数；完整变量见 `.gitlab-ci.yml` 中 `deploy-aigc` |

## 流水线各阶段做了什么

1. **cleanup-old**：删除旧后端/AIGC 容器与镜像；删除宿主机 `/usr/share/nginx/html/resume-helper` 旧前端文件
2. **build-backend / build-frontend / build-aigc**（并行）：`docker build` 多阶段构建 Java 后端镜像（镜像内 Maven 打包 `jobtrack.jar`，jar 不再上传 artifact）；Vite 构建 `dist`；以 `jobtrack-aigc` 为构建上下文构建 Python FastAPI 镜像
3. **deploy-backend**：直接启动 build-backend 产出的镜像（`--network dshiq04`，挂载 `/opt/resume-helper/backend/{data,log}`，映射 18080）→ 健康检查
4. **deploy-aigc**：直接启动 build-aigc 产出的镜像（镜像内 `APP_ENV=prod` 并内置 `env/.env.prod`；`--network dshiq04`，挂载 `/opt/resume-helper/aigc/logs`，映射 18090），通过 `OAUTH_JWKS_URI=http://jobtrack-backend:18080/oauth2/jwks` 校验 OAuth 2.1 access_token → 健康检查 `/api/aigc/health`
5. **deploy-frontend**：`dist` 发布到宿主机 nginx 静态目录 → 渲染并写入 nginx 配置 → `nginx -t` 校验 → `systemctl reload nginx` → 验证页面
6. **cleanup-node_modules**：清理 `jobtrack-ui/node_modules`

## 常用修改点

- 后端/AIGC 镜像名、容器名：改 `.gitlab-ci.yml` 顶部 `variables`
- 前端部署目录：`DEPLOY_HOST_DIR`（默认 `/opt/resume-helper`）
- 后端与 AIGC 共同使用的 docker 网络：`DOCKER_NETWORK`（默认 `dshiq04`）
- nginx 代理后端地址：`BACKEND_UPSTREAM`（默认 `http://127.0.0.1:18080`）
- OAuth 2.1 前端跳转地址：`FRONTEND_URL`（默认 `http://192.168.150.10:81`，需与浏览器访问前端的地址一致）
- nginx 代理 AIGC 服务地址：`AIGC_UPSTREAM`（默认 `http://127.0.0.1:18090`，对应 jobtrack-aigc；`/api/aigc/` 会转发到该地址）
- AIGC 的 OAuth JWKS 地址：`AIGC_OAUTH_JWKS_URI`（留空默认 `http://jobtrack-backend:18080/oauth2/jwks`）
- 其他分支触发：把 `workflow.rules` 中的 main 限制放开
