-- Odómetro (fase 2): kilometraje actual de cada moto.
-- Regla: nunca retrocede y nunca es menor que el inicial. Al sincronizar se combina con GREATEST.
ALTER TABLE motorcycles ADD COLUMN current_km numeric(10, 1) NOT NULL DEFAULT 0 CHECK (current_km >= 0);
UPDATE motorcycles SET current_km = initial_km;
ALTER TABLE motorcycles ADD CONSTRAINT motorcycles_current_not_below_initial CHECK (current_km >= initial_km);
