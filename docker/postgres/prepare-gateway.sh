#!/bin/sh
set -eu
psql -v ON_ERROR_STOP=1 --host=postgres --username="$POSTGRES_USER" --dbname="$POSTGRES_DB" <<'SQL'
SELECT 'CREATE DATABASE ai_helper_gateway'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'ai_helper_gateway')\gexec
SQL
