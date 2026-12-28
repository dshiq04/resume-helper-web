# jobtrack-aigc AI 应用服务镜像
# 构建（在 jobtrack-aigc 目录下）：docker build -t jobtrack-aigc .
FROM python:3.11.8-alpine3.18

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    TZ=Asia/Shanghai \
    APP_ENV=prod \
    PIP_NO_CACHE_DIR=1

WORKDIR /app

# 默认使用阿里云国内镜像源（apk 与 PyPI），可通过 --build-arg PIP_INDEX_URL=... 覆盖 pip 源
ARG PIP_INDEX_URL=https://mirrors.aliyun.com/pypi/simple/
COPY requirements.txt ./
# Alpine 为 musl 环境，ml-dtypes 无 musllinux 预编译 wheel，需要 g++ 现场编译；
# 编译完成后删除构建依赖，仅保留运行所需的 libstdc++。
RUN sed -i 's#https://dl-cdn.alpinelinux.org/alpine#https://mirrors.aliyun.com/alpine#g' /etc/apk/repositories \
    && apk add --no-cache libstdc++ \
    && apk add --no-cache --virtual .build-deps build-base \
    && pip install --no-cache-dir -i "${PIP_INDEX_URL}" -r requirements.txt \
    && apk del .build-deps

COPY app ./app
COPY env/.env.prod ./env/.env.prod

EXPOSE 18090

CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "18090"]
