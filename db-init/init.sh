#!/bin/bash
set -e
DB="${DB_NAME:-paylink}"

run() { /opt/mssql-tools18/bin/sqlcmd -S sqlserver -U sa -P "$DB_PASSWORD" -C -b "$@"; }

table_exists() {
  run -d "$DB" -h -1 -W -Q "SET NOCOUNT ON; SELECT CASE WHEN OBJECT_ID('dbo.$1','U') IS NULL THEN 0 ELSE 1 END" | tr -d '[:space:]'
}

run -Q "IF DB_ID('$DB') IS NULL CREATE DATABASE [$DB]"

if [ "$(table_exists users)" = "0" ]; then
  echo "Applying V1__init.sql"
  run -d "$DB" -i /migrations/V1__init.sql
fi

if [ "$(table_exists notification_log)" = "0" ]; then
  echo "Applying V2__notification_log.sql"
  run -d "$DB" -i /migrations/V2__notification_log.sql
fi

echo "Database ready"
