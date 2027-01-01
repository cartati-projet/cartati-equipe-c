#!/bin/bash
# Exécuté une seule fois, à la création du volume PostgreSQL.
set -e
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<-SQL
  CREATE DATABASE reconciliation_db;
SQL
