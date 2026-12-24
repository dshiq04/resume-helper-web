from fastapi.testclient import TestClient

from app.core.config import PROJECT_ROOT
from app.main import app


def test_http_error_i18n_and_validation():
    with TestClient(app) as client:
        response = client.get(
            "/api/aigc/not-exists", headers={"Accept-Language": "en"}
        )
        assert response.status_code == 404
        body = response.json()
        assert body == {"code": 404, "message": "Resource not found"}
        assert response.headers.get("X-Request-Id")

        response = client.post(
            "/api/aigc/auth/login",
            json={"username": "someone"},
            headers={"Accept-Language": "en"},
        )
        assert response.status_code == 400
        assert response.json()["message"] == "This field is required"

        response = client.post(
            "/api/aigc/auth/login",
            json={"username": "someone"},
        )
        assert response.status_code == 400
        assert response.json()["message"] == "缺少必填参数"


def test_openapi_security_schemes_include_headers():
    with TestClient(app) as client:
        schema = client.get("/openapi.json").json()

    schemes = schema["components"]["securitySchemes"]
    assert schemes["bearer-jwt"]["type"] == "http"
    assert schemes["bearer-jwt"]["scheme"] == "bearer"
    assert schemes["request-id"]["type"] == "apiKey"
    assert schemes["request-id"]["in"] == "header"
    assert schemes["request-id"]["name"] == "X-Request-Id"
    assert schemes["accept-language"]["type"] == "apiKey"
    assert schemes["accept-language"]["in"] == "header"
    assert schemes["accept-language"]["name"] == "Accept-Language"

    for path_item in schema["paths"].values():
        for method in ("get", "post", "put", "patch", "delete"):
            operation = path_item.get(method)
            if not operation:
                continue
            assert operation.get("security"), operation
            for requirement in operation["security"]:
                assert "request-id" in requirement
                assert "accept-language" in requirement
    assert any(
        "bearer-jwt" in req
        for req in schema["paths"]["/api/aigc/auth/me"]["get"]["security"]
    )


def test_log_files_written_to_aigc_logs_dir():
    with TestClient(app) as client:
        client.get("/api/aigc/health")

    log_dir = PROJECT_ROOT / "logs"
    assert (log_dir / "jobtrack-aigc.log").exists()
    content = (log_dir / "jobtrack-aigc.log").read_text(encoding="utf-8")
    assert "/api/aigc/health" in content
