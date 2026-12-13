-- PostgreSQL. Campo opcional, sem valor padrão ou restrição de unicidade.
ALTER TABLE EquipeTecnica ADD COLUMN IF NOT EXISTS identificador_profissional text;
