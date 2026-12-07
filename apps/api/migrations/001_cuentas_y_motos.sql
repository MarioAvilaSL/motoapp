-- Cuentas, sesiones y motocicletas (fase 1).

CREATE TABLE users (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email         text NOT NULL,          -- siempre en minúsculas
  password_hash text NOT NULL,
  -- Contador de cambios del usuario. La sincronización (fase 2) lo usa como cursor.
  last_seq      bigint NOT NULL DEFAULT 0,
  created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX users_email_key ON users (email);

-- Un refresh token por fila; solo se guarda su hash. "family_id" agrupa la cadena de rotaciones de un inicio de sesión.
CREATE TABLE refresh_tokens (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  family_id  uuid NOT NULL,
  token_hash text NOT NULL UNIQUE,
  client     text NOT NULL CHECK (client IN ('web', 'mobile')),
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL,
  used_at    timestamptz,               -- se rellena al rotarlo
  revoked_at timestamptz
);
CREATE INDEX refresh_tokens_family_idx ON refresh_tokens (family_id);
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id);

CREATE TABLE motorcycles (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id         uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  name            text NOT NULL CHECK (length(name) BETWEEN 1 AND 80),
  vehicle_type    text NOT NULL DEFAULT 'motorcycle' CHECK (vehicle_type IN ('motorcycle', 'car')),
  brand           text NOT NULL CHECK (length(brand) BETWEEN 1 AND 60),
  model           text NOT NULL CHECK (length(model) BETWEEN 1 AND 60),
  year            integer CHECK (year BETWEEN 1885 AND 2100),
  engine_cc       integer CHECK (engine_cc BETWEEN 1 AND 10000),
  plate           text CHECK (length(plate) BETWEEN 1 AND 20),
  acquired_on     date,
  initial_km      numeric(10, 1) NOT NULL DEFAULT 0 CHECK (initial_km >= 0),
  recommended_oil text CHECK (length(recommended_oil) <= 80),
  oil_capacity_l  numeric(4, 2) CHECK (oil_capacity_l > 0 AND oil_capacity_l <= 99),
  notes           text CHECK (length(notes) <= 2000),
  version         integer NOT NULL DEFAULT 1,
  server_seq      bigint NOT NULL,
  created_at      timestamptz NOT NULL DEFAULT now(),
  updated_at      timestamptz NOT NULL DEFAULT now(),
  deleted_at      timestamptz
);
CREATE INDEX motorcycles_user_seq_idx ON motorcycles (user_id, server_seq);
-- Una placa no se repite entre las motos activas de un mismo usuario.
CREATE UNIQUE INDEX motorcycles_plate_key ON motorcycles (user_id, plate)
  WHERE plate IS NOT NULL AND deleted_at IS NULL;
