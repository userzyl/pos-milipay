#!/usr/bin/env bash
# Local/dev Flyway migration. Physical schemas use the mili_pay_ prefix;
# Flyway locations keep logical names (platform/tenant/...) for script grouping.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# Git Bash 下 /d/... 传给 Windows Maven/Flyway 会变成非法 \d\...，转成混合路径。
if command -v cygpath >/dev/null 2>&1; then
  LOCATIONS_ROOT="$(cygpath -m "${ROOT}")"
else
  LOCATIONS_ROOT="${ROOT}"
fi
HOST="${PAY_DB_HOST:-127.0.0.1}"
PORT="${PAY_DB_PORT:-3307}"
USER="${PAY_DB_USER:-root}"
PASSWORD="${PAY_DB_PASSWORD:-}"
PREFIX="${PAY_DB_SCHEMA_PREFIX:-mili_pay_}"
OPTS="?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"

for logical in platform tenant summary archive sandbox; do
  schema="${PREFIX}${logical}"
  echo "=== flyway migrate ${schema} (locations db/flyway/${logical})"
  mvn -N -q org.flywaydb:flyway-maven-plugin:10.10.0:migrate \
    -Dflyway.url="jdbc:mysql://${HOST}:${PORT}/${schema}${OPTS}" \
    -Dflyway.user="${USER}" \
    -Dflyway.password="${PASSWORD}" \
    -Dflyway.locations="filesystem:${LOCATIONS_ROOT}/db/flyway/${logical}" \
    -Dflyway.createSchemas=true
done
echo "=== flyway validate"
for logical in platform tenant summary archive sandbox; do
  schema="${PREFIX}${logical}"
  mvn -N -q org.flywaydb:flyway-maven-plugin:10.10.0:validate \
    -Dflyway.url="jdbc:mysql://${HOST}:${PORT}/${schema}${OPTS}" \
    -Dflyway.user="${USER}" \
    -Dflyway.password="${PASSWORD}" \
    -Dflyway.locations="filesystem:${LOCATIONS_ROOT}/db/flyway/${logical}"
done

echo "=== flyway info (platform)"
mvn -N -q org.flywaydb:flyway-maven-plugin:10.10.0:info \
  -Dflyway.url="jdbc:mysql://${HOST}:${PORT}/${PREFIX}platform${OPTS}" \
  -Dflyway.user="${USER}" \
  -Dflyway.password="${PASSWORD}" \
  -Dflyway.locations="filesystem:${LOCATIONS_ROOT}/db/flyway/platform"
