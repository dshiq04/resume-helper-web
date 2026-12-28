"""OpenAPI / Swagger 文档配置（参照 Java OpenApiConfig）。

在 Swagger UI 的 Authorize 对话框中提供：
- bearer-jwt：Authorization: Bearer <JWT>
- request-id：X-Request-Id（幂等 / 频次请求标识）
- accept-language：Accept-Language（报错文案语言）
并把 request-id / accept-language 追加到全部接口的 security 要求中，
使 Swagger UI 在 Authorize 填一次后所有请求自动携带对应请求头。
"""

from __future__ import annotations

from fastapi import FastAPI
from fastapi.openapi.utils import get_openapi

BEARER_JWT = "bearer-jwt"
REQUEST_ID_SCHEME = "request-id"
LANGUAGE_SCHEME = "accept-language"

REQUEST_ID_HEADER = "X-Request-Id"
LANGUAGE_HEADER = "Accept-Language"

BEARER_DESCRIPTION = """登录后获得的 JWT，格式：Bearer <token>。
在登录接口的 OAuth 2.1 令牌响应中取得 access_token（或由 Spring Boot `/oauth2/token` 换取），填入 data.token 字段的令牌值（Swagger UI 会自动加 Bearer 前缀）。AIGC 仅支持 OAuth 2.1 access_token，不接受普通登录 JWT。
公开接口（health、login、register、status）无需填写。"""

REQUEST_ID_DESCRIPTION = """写操作的幂等标识（UUID），对应请求头 X-Request-Id。
在 Authorize 中填写一次即可，所有请求自动带上该请求头；
POST/PUT/PATCH/DELETE 同一值 10 分钟内重复提交返回 409；
GET/DELETE 同一值 10 分钟内达到 5 次返回 429；只读接口可不填。"""

LANGUAGE_DESCRIPTION = """报错文案语言标识，对应请求头 Accept-Language。
可选值：zh-CN（简体中文，默认）、zh-TW（繁體中文）、en、ja、ko、ru。
在 Authorize 中填写一次即可，所有请求自动携带；未填写或无法识别时默认 zh-CN。"""

SECURITY_SCHEMES = {
    BEARER_JWT: {
        "type": "http",
        "scheme": "bearer",
        "bearerFormat": "JWT",
        "description": BEARER_DESCRIPTION,
    },
    REQUEST_ID_SCHEME: {
        "type": "apiKey",
        "in": "header",
        "name": REQUEST_ID_HEADER,
        "description": REQUEST_ID_DESCRIPTION,
    },
    LANGUAGE_SCHEME: {
        "type": "apiKey",
        "in": "header",
        "name": LANGUAGE_HEADER,
        "description": LANGUAGE_DESCRIPTION,
    },
}

_HTTP_METHODS = ("get", "post", "put", "patch", "delete", "options", "head")


def setup_openapi(app: FastAPI) -> None:
    def custom_openapi():
        if app.openapi_schema:
            return app.openapi_schema
        schema = get_openapi(
            title=app.title,
            version=app.version,
            description=app.description,
            routes=app.routes,
        )
        components = schema.setdefault("components", {})
        schemes = components.setdefault("securitySchemes", {})
        schemes.update(SECURITY_SCHEMES)

        for path_item in schema.get("paths", {}).values():
            for method in _HTTP_METHODS:
                operation = path_item.get(method)
                if not operation:
                    continue
                securities = operation.get("security")
                if not securities:
                    operation["security"] = [
                        {REQUEST_ID_SCHEME: [], LANGUAGE_SCHEME: []}
                    ]
                else:
                    for requirement in securities:
                        requirement.setdefault(REQUEST_ID_SCHEME, [])
                        requirement.setdefault(LANGUAGE_SCHEME, [])

        app.openapi_schema = schema
        return app.openapi_schema

    app.openapi = custom_openapi  # type: ignore[method-assign]
