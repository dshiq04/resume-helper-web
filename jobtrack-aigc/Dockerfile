# jobtrack-aigc AI 应用服务镜像
# 构建（在 jobtrack-aigc 目录下）：docker build -t jobtrack-aigc .
FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    TZ=Asia/Shanghai \
    APP_ENV=prod \
    PIP_NO_CACHE_DIR=1

WORKDIR /app

# 国内环境可通过 --build-arg PIP_INDEX_URL=... 指定镜像源
ARG PIP_INDEX_URL=https://pypi.org/simple
COPY requirements.txt ./
RUN pip install --no-cache-dir -i "${PIP_INDEX_URL}" -r requirements.txt

COPY app ./app
COPY env/.env.prod ./env/.env.prod

EXPOSE 18090

CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "18090"]
