-- Aplicar depois de usuarios_seguranca.sql, antes de iniciar a versão com retenção.
-- A tabela começa vazia. O estado cadastral antigo, por si só, não comprova desligamento.
CREATE TABLE IF NOT EXISTS DesligamentoInstitucional (
    id_desligamento BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cpf_adolescente BIGINT NOT NULL REFERENCES Adolescente(cpf_adolescente) ON DELETE RESTRICT,
    data_desligamento DATE NOT NULL CHECK (isfinite(data_desligamento)),
    data_retorno DATE,
    registrado_por BIGINT NOT NULL REFERENCES EquipeTecnica(cpf_equipe) ON DELETE RESTRICT,
    registrado_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    retorno_por BIGINT REFERENCES EquipeTecnica(cpf_equipe) ON DELETE RESTRICT,
    retorno_em TIMESTAMPTZ,
    corrigido_por BIGINT REFERENCES EquipeTecnica(cpf_equipe) ON DELETE RESTRICT,
    corrigido_em TIMESTAMPTZ,
    versao BIGINT NOT NULL DEFAULT 0 CHECK (versao >= 0),
    CHECK (data_retorno IS NULL OR (isfinite(data_retorno) AND data_retorno >= data_desligamento)),
    CHECK ((data_retorno IS NULL) = (retorno_por IS NULL) AND (data_retorno IS NULL) = (retorno_em IS NULL)),
    CHECK ((corrigido_por IS NULL) = (corrigido_em IS NULL)),
    -- Período [desligamento, retorno). A faixa de um único CPF usa GiST nativo, sem extensões.
    CONSTRAINT desligamento_sem_sobreposicao EXCLUDE USING gist
        (int8range(cpf_adolescente, cpf_adolescente, '[]') WITH &&,
         daterange(data_desligamento, data_retorno, '[)') WITH &&)
);

CREATE UNIQUE INDEX IF NOT EXISTS desligamento_um_vigente
    ON DesligamentoInstitucional(cpf_adolescente) WHERE data_retorno IS NULL;

CREATE INDEX IF NOT EXISTS desligamento_historico
    ON DesligamentoInstitucional(cpf_adolescente, id_desligamento);
