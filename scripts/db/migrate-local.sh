#!/usr/bin/env bash
# Local/dev Flyway migration. Physical schemas use the mili_pay_ prefix;
# Flyway locations keep logical names (platform/tenant/...) for script grouping.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
HOST="${PAY_DB_HOST:-127.0.0.1}"
PORT="${PAY_DB_PORT:-3307}"
USER="${PAY_DB_USER:-root}"
PASSWORD="${PAY_DB_PASSWORD:-}"
OPTS="?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"

for logical in platform tenant summary archive sandbox; do
  schema="mili_pay_${logical}"
  echo "=== flyway migrate ${schema} (locations db/flyway/${logical})"
  mvn -N -q org.flywaydb:flyway-maven-plugin:10.10.0:migrate \
    -Dflyway.url="jdbc:mysql://${HOST}:${PORT}/${schema}${OPTS}" \
    -Dflyway.user="${USER}" \
    -Dflyway.password="${PASSWORD}" \
    -Dflyway.locations="filesystem:${ROOT}/db/flyway/${logical}" \
    -Dflyway.createSchemas=true
done
echo "=== flyway validate"
for logical in platform tenant summary archive sandbox; do
  schema="mili_pay_${logical}"
  mvn -N -q org.flywaydb:flyway-maven-plugin:10.10.0:validate \
    -Dflyway.url="jdbc:mysql://${HOST}:${PORT}/${schema}${OPTS}" \
    -Dflyway.user="${USER}" \
    -Dflyway.password="${PASSWORD}" \
    -Dflyway.locations="filesystem:${ROOT}/db/flyway/${logical}"
done
