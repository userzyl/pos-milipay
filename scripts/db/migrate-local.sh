#!/usr/bin/env bash
# 本地五 schema 的 Flyway 迁移。默认连 127.0.0.1:3307，root 空密码。
# 用法：PAY_DB_HOST=127.0.0.1 PAY_DB_PORT=3307 PAY_DB_USER=root PAY_DB_PASSWORD= ./scripts/db/migrate-local.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
HOST="${PAY_DB_HOST:-127.0.0.1}"
PORT="${PAY_DB_PORT:-3307}"
USER="${PAY_DB_USER:-root}"
PASSWORD="${PAY_DB_PASSWORD:-}"
OPTS="?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"

for schema in platform tenant summary archive sandbox; do
  echo "=== flyway migrate ${schema}"
  mvn -N -q org.flywaydb:flyway-maven-plugin:10.10.0:migrate \
    -Dflyway.url="jdbc:mysql://${HOST}:${PORT}/${schema}${OPTS}" \
    -Dflyway.user="${USER}" \
    -Dflyway.password="${PASSWORD}" \
    -Dflyway.locations="filesystem:${ROOT}/db/flyway/${schema}" \
    -Dflyway.createSchemas=true
done
echo "=== flyway validate"
for schema in platform tenant summary archive sandbox; do
  mvn -N -q org.flywaydb:flyway-maven-plugin:10.10.0:validate \
    -Dflyway.url="jdbc:mysql://${HOST}:${PORT}/${schema}${OPTS}" \
    -Dflyway.user="${USER}" \
    -Dflyway.password="${PASSWORD}" \
    -Dflyway.locations="filesystem:${ROOT}/db/flyway/${schema}"
done
