-- Mantenimiento (fase 3): planes con reglas, registros del historial y piezas/consumibles usados.
-- Mismas columnas de sincronización que motorcycles: version, server_seq (cursor por usuario) y borrado lógico.

CREATE TABLE maintenance_plans (
  id uuid PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  motorcycle_id uuid NOT NULL REFERENCES motorcycles (id) ON DELETE CASCADE,
  name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 120),
  description text CHECK (char_length(description) <= 1000),
  category text NOT NULL DEFAULT 'other'
    CHECK (category IN ('engine', 'brakes', 'transmission', 'tires', 'electrical', 'suspension', 'body', 'other')),
  consumable_type text
    CHECK (consumable_type IN ('oil', 'oil_filter', 'air_filter', 'spark_plug', 'chain', 'brake_pads',
                               'brake_fluid', 'coolant', 'tire', 'battery', 'other')),
  every_km numeric(10, 1) CHECK (every_km > 0),
  every_days integer CHECK (every_days > 0),
  due_on date,
  warn_km numeric(10, 1) NOT NULL DEFAULT 200 CHECK (warn_km >= 0),
  warn_days integer NOT NULL DEFAULT 15 CHECK (warn_days >= 0),
  active boolean NOT NULL DEFAULT true,
  version integer NOT NULL DEFAULT 1,
  server_seq bigint NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  deleted_at timestamptz,
  CONSTRAINT maintenance_plans_has_rule CHECK (every_km IS NOT NULL OR every_days IS NOT NULL OR due_on IS NOT NULL)
);
CREATE INDEX maintenance_plans_user_seq ON maintenance_plans (user_id, server_seq);
CREATE INDEX maintenance_plans_moto ON maintenance_plans (motorcycle_id) WHERE deleted_at IS NULL;

CREATE TABLE maintenance_records (
  id uuid PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  motorcycle_id uuid NOT NULL REFERENCES motorcycles (id) ON DELETE CASCADE,
  plan_id uuid REFERENCES maintenance_plans (id) ON DELETE SET NULL,
  kind text NOT NULL DEFAULT 'routine' CHECK (kind IN ('initial', 'routine', 'consumable_change', 'repair')),
  performed_on date NOT NULL,
  odometer_km numeric(10, 1) NOT NULL CHECK (odometer_km >= 0),
  -- Costo total del trabajo. Es el único costo que cuentan las estadísticas: el de cada pieza es solo informativo.
  cost numeric(12, 2) CHECK (cost >= 0),
  problem text CHECK (char_length(problem) <= 2000),
  work_done text CHECK (char_length(work_done) <= 2000),
  notes text CHECK (char_length(notes) <= 2000),
  version integer NOT NULL DEFAULT 1,
  server_seq bigint NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  deleted_at timestamptz
);
CREATE INDEX maintenance_records_user_seq ON maintenance_records (user_id, server_seq);
CREATE INDEX maintenance_records_moto ON maintenance_records (motorcycle_id, performed_on DESC) WHERE deleted_at IS NULL;
CREATE INDEX maintenance_records_plan ON maintenance_records (plan_id) WHERE deleted_at IS NULL;

CREATE TABLE record_parts (
  id uuid PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  record_id uuid NOT NULL REFERENCES maintenance_records (id) ON DELETE CASCADE,
  kind text NOT NULL DEFAULT 'consumable' CHECK (kind IN ('consumable', 'part')),
  brand text CHECK (char_length(brand) <= 80),
  name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 120),
  viscosity text CHECK (char_length(viscosity) <= 20),
  oil_type text CHECK (oil_type IN ('mineral', 'semi_synthetic', 'synthetic')),
  quantity numeric(10, 2) CHECK (quantity > 0),
  unit text CHECK (unit IN ('l', 'ml', 'unit')),
  cost numeric(12, 2) CHECK (cost >= 0),
  version integer NOT NULL DEFAULT 1,
  server_seq bigint NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  deleted_at timestamptz
);
CREATE INDEX record_parts_user_seq ON record_parts (user_id, server_seq);
CREATE INDEX record_parts_record ON record_parts (record_id) WHERE deleted_at IS NULL;
