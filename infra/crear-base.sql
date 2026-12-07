-- Crea el usuario y la base de MotoApp en tu PostgreSQL instalado.
-- Uso (PowerShell):  psql -U postgres -v clave="TU_CLAVE" -f infra/crear-base.sql
CREATE ROLE motoapp LOGIN PASSWORD :'clave';
CREATE DATABASE motoapp OWNER motoapp;
