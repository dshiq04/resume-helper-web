from fastapi.testclient import TestClient

from app.core.config import get_settings
from app.main import app


def test_health_endpoint():
    with TestClient(app) as client:
        response = client.get("/api/aigc/health")

    assert response.status_code == 200
    data = response.json()
    settings = get_settings()
    assert data["status"] == "ok"
    assert data["service"] == settings.app_name
    assert data["version"] == settings.app_version
    assert data["env"] == settings.app_env
    assert data["timestamp"]


def test_basic_graph():
    from app.graph.basic_graph import run_basic_graph

    result = run_basic_graph("  测试问题  ")
    assert result["normalized_question"] == "测试问题"
    assert "测试问题" in result["answer"]


def test_database_url_switches_by_db_type():
    from app.core.config import Settings

    mysql_settings = Settings(
        db_type="mysql",
        db_host="127.0.0.1",
        db_port=None,
        db_name="jobtrack",
        db_username="root",
        db_password="p@ss",
        database_url=None,
    )
    assert (
        mysql_settings.sqlalchemy_database_url
        == "mysql+aiomysql://root:p%40ss@127.0.0.1:3306/jobtrack?charset=utf8mb4"
    )

    pg_settings = Settings(
        db_type="postgresql",
        db_host="127.0.0.1",
        db_port=None,
        db_name="jobtrack",
        db_username="postgres",
        db_password="secret",
        database_url=None,
    )
    assert (
        pg_settings.sqlalchemy_database_url
        == "postgresql+asyncpg://postgres:secret@127.0.0.1:5432/jobtrack"
    )
