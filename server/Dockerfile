# The tag is not pinned to a digest on purpose: the image is built anew every night, and that is how fixes of Debian and
# Python get in without anybody's help. Python packages are pinned, by uv.lock.
FROM python:3.14-slim AS build
COPY --from=ghcr.io/astral-sh/uv:0.14 /uv /bin/uv
ENV UV_COMPILE_BYTECODE=1 UV_LINK_MODE=copy UV_PYTHON_DOWNLOADS=never
WORKDIR /app
COPY pyproject.toml uv.lock README.md ./
RUN uv sync --locked --no-dev --no-install-project
COPY src ./src
RUN uv sync --locked --no-dev --no-editable

FROM python:3.14-slim
LABEL org.opencontainers.image.title="finora-server" \
      org.opencontainers.image.source="https://github.com/yehorkarabanov/Finora" \
      org.opencontainers.image.licenses="MIT"
# Nothing is installed in a running container.
RUN pip uninstall --yes --root-user-action=ignore pip \
 && useradd --uid 10001 --no-create-home --shell /usr/sbin/nologin finora \
 && install -d -o finora -g finora -m 700 /data
COPY --from=build /app/.venv /app/.venv
ENV PATH=/app/.venv/bin:$PATH PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 MALLOC_ARENA_MAX=2 FINORA_HOST=0.0.0.0
# The PostgreSQL client brings an OpenSSL of its own, which doesn't find the system's certificates by itself.
ENV SSL_CERT_FILE=/etc/ssl/certs/ca-certificates.crt
USER 10001
VOLUME /data
EXPOSE 8080 8081
HEALTHCHECK --interval=30s --timeout=6s --start-period=60s --start-interval=2s \
    CMD python -c "import os, urllib.request as r; r.urlopen('http://127.0.0.1:' + os.environ.get('FINORA_PORT', '8080') + '/health', timeout=5)"
ENTRYPOINT ["finora-server"]
CMD ["serve"]
