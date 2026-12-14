-- Carga exclusiva da origem fictícia da Etapa 1, antes do backup e da migração.
INSERT INTO Pessoa (cpf, nome_completo, data_nascimento, contato)
VALUES (90055550001, 'Pessoa fictícia da Etapa 2.1', '2009-01-01', '43900001234');

INSERT INTO Adolescente (cpf_adolescente, naturalidade, cor_raca, status)
VALUES (90055550001, 'Apucarana', 'Parda', 'ATIVO');

INSERT INTO Atividade (id_atividade, nome_atividade, carga_horaria)
VALUES (1, 'Atividade A', 4), (2, 'Atividade B', 4);

INSERT INTO MedidaSocioeducativa
    (id_medida, reincidencia, tipo_medida, data_inicio, historico_infracional, duracao_horas, duracao_meses, cpf_adolescente)
VALUES
    (1, false, 'PSC', '2025-01-01', 'histórico fictício', 60, NULL, 90055550001),
    (2, false, 'LA', '2025-03-01', NULL, NULL, 6, 90055550001);

INSERT INTO Frequencia
    (cpf_adolescente, id_atividade, data_presenca, status_presenca, horas_cumpridas, id_medida)
VALUES (90055550001, 1, '2025-01-10', 'PRESENTE', 2, 1);
