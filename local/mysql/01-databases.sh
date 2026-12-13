#!/bin/bash
# Creates each service's database and user on the first start of the local MySQL volume.
set -euo pipefail
for service in exchange custody venue ledger compliance; do
  mysql -uroot -p"$MYSQL_ROOT_PASSWORD" <<SQL
CREATE DATABASE IF NOT EXISTS ${service}_service;
CREATE USER IF NOT EXISTS '${service}_service'@'%' IDENTIFIED BY '${LOCAL_DATABASE_PASSWORD}';
GRANT ALL PRIVILEGES ON ${service}_service.* TO '${service}_service'@'%';
SQL
done
