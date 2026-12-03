-- One PostgreSQL server, one database per service. Safe to run repeatedly.
SELECT 'CREATE DATABASE iam' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'iam')\gexec
SELECT 'CREATE DATABASE portfolio' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'portfolio')\gexec
SELECT 'CREATE DATABASE eligibility' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'eligibility')\gexec
SELECT 'CREATE DATABASE alerts' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'alerts')\gexec
