-- Aplicar depois de identificador_profissional.sql. As contas existentes
-- herdam as permissões do perfil até receberem sua primeira personalização.
CREATE TABLE IF NOT EXISTS PermissaoIndividual (
    cpf_equipe bigint NOT NULL REFERENCES EquipeTecnica(cpf_equipe),
    operacao text NOT NULL,
    concedida boolean NOT NULL,
    PRIMARY KEY (cpf_equipe, operacao)
);

CREATE TABLE IF NOT EXISTS HistoricoPermissaoIndividual (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cpf_ator bigint NOT NULL REFERENCES EquipeTecnica(cpf_equipe),
    cpf_alvo bigint NOT NULL REFERENCES EquipeTecnica(cpf_equipe),
    operacao text NOT NULL,
    registrado_em timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    valor_anterior boolean NOT NULL,
    valor_novo boolean NOT NULL
);

CREATE TABLE IF NOT EXISTS HistoricoCorrecaoFrequencia (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cpf_ator bigint NOT NULL REFERENCES EquipeTecnica(cpf_equipe),
    cpf_adolescente bigint NOT NULL REFERENCES Adolescente(cpf_adolescente),
    atividade_anterior integer NOT NULL,
    atividade_nova integer NOT NULL,
    data_anterior date NOT NULL,
    data_nova date NOT NULL,
    campos_alterados text NOT NULL,
    registrado_em timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
