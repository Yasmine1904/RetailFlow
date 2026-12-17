#!/bin/sh
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<'SQL'
REVOKE CONNECT ON DATABASE postgres FROM PUBLIC;
REVOKE CONNECT ON DATABASE template1 FROM PUBLIC;
SQL
# psql variables quote generated passwords as SQL literals; never interpolate SQL strings.
for service in auth task notification activity; do
  case "$service" in
    auth) password="$AUTH_DB_PASSWORD" ;;
    task) password="$TASK_DB_PASSWORD" ;;
    notification) password="$NOTIFICATION_DB_PASSWORD" ;;
    activity) password="$ACTIVITY_DB_PASSWORD" ;;
  esac
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres     --set="owner=retailflow_$service" --set="secret=$password" <<'SQL'
CREATE ROLE :"owner" LOGIN PASSWORD :'secret' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE DATABASE :"owner" OWNER :"owner";
REVOKE ALL ON DATABASE :"owner" FROM PUBLIC;
GRANT CONNECT, TEMPORARY ON DATABASE :"owner" TO :"owner";
SQL
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "retailflow_$service" --set="owner=retailflow_$service" <<'SQL'
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT ALL ON SCHEMA public TO :"owner";
SQL
done
