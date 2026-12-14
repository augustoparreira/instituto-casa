-- Aplicar depois de permissoes_individuais.sql, antes de abrir a nova versão.
BEGIN;

ALTER TABLE Frequencia ADD COLUMN IF NOT EXISTS versao_edicao uuid NOT NULL
    DEFAULT pg_catalog.gen_random_uuid();

CREATE OR REPLACE FUNCTION renovar_versao_frequencia() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.versao_edicao := pg_catalog.gen_random_uuid();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS renovar_versao_frequencia ON Frequencia;
CREATE TRIGGER renovar_versao_frequencia BEFORE UPDATE ON Frequencia
FOR EACH ROW EXECUTE FUNCTION renovar_versao_frequencia();

COMMIT;
