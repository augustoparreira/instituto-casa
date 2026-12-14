package br.edu.unespar.trabalho.util;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.function.Predicate;

/** Confere os objetos e os privilégios usados pelos DAOs, sem executar operações de negócio. */
final class ContratoEsquemaJdbc {
    private record Tabela(String nome, String colunas, String ler, String inserir, String atualizar,
                          boolean excluir, String identidade) {
        Tabela(String nome, String colunas, String inserir, String atualizar, boolean excluir) {
            this(nome, colunas, colunas, inserir, atualizar, excluir, "");
        }
        Tabela(String nome, String colunas, String inserir, String atualizar, boolean excluir, String identidade) {
            this(nome, colunas, colunas, inserir, atualizar, excluir, identidade);
        }
    }

    private static final List<Tabela> TABELAS = List.of(
            new Tabela("pessoa", "cpf nome_completo data_nascimento contato email",
                    "cpf nome_completo data_nascimento contato email", "nome_completo data_nascimento contato email", false),
            new Tabela("adolescente", "cpf_adolescente naturalidade genero cor_raca status observacoes imm vale_transporte medida_protetiva pia_enviado",
                    "cpf_adolescente naturalidade genero cor_raca status observacoes imm vale_transporte medida_protetiva pia_enviado",
                    "naturalidade genero cor_raca status observacoes imm vale_transporte medida_protetiva pia_enviado", false),
            new Tabela("equipetecnica", "cpf_equipe login senha cargo_funcao nivel_acesso ativo versao_sessao senha_formato identificador_profissional",
                    "cpf_equipe login senha cargo_funcao nivel_acesso ativo senha_formato identificador_profissional",
                    "login senha cargo_funcao nivel_acesso ativo versao_sessao senha_formato identificador_profissional", false),
            new Tabela("permissaoindividual", "cpf_equipe operacao concedida",
                    "cpf_equipe operacao concedida", "", true),
            new Tabela("historicopermissaoindividual", "id cpf_ator cpf_alvo operacao registrado_em valor_anterior valor_novo",
                    "", "cpf_ator cpf_alvo operacao valor_anterior valor_novo", "", false, "id"),
            new Tabela("historicocorrecaofrequencia", "id cpf_ator cpf_adolescente atividade_anterior atividade_nova data_anterior data_nova campos_alterados registrado_em",
                    "", "cpf_ator cpf_adolescente atividade_anterior atividade_nova data_anterior data_nova campos_alterados", "", false, "id"),
            new Tabela("responsavel", "cpf_responsavel parentesco contato_principal",
                    "cpf_responsavel parentesco contato_principal", "", false),
            new Tabela("responsabiliza", "cpf_responsavel cpf_adolescente parentesco_vinculo principal",
                    "cpf_responsavel cpf_adolescente parentesco_vinculo principal", "parentesco_vinculo principal", true),
            new Tabela("composicaofamiliar", "id_composicaofamiliar nome parentesco idade renda escolaridade profissao cpf_adolescente",
                    "id_composicaofamiliar nome parentesco idade renda escolaridade profissao cpf_adolescente",
                    "nome parentesco idade renda escolaridade profissao", true),
            new Tabela("situacaosocial", "id_situacaosocial renda beneficios_sociais endereco bairro telefone numero_nis cras_referencia cras_nome cpf_adolescente",
                    "id_situacaosocial renda beneficios_sociais endereco bairro telefone numero_nis cras_nome cpf_adolescente",
                    "renda beneficios_sociais endereco bairro telefone numero_nis cras_nome", false),
            new Tabela("saude", "id_fichasaude ubs_referencia uso_spa observacoes substancias_utilizadas cpf_adolescente",
                    "id_fichasaude ubs_referencia uso_spa observacoes substancias_utilizadas cpf_adolescente",
                    "ubs_referencia uso_spa observacoes substancias_utilizadas", false),
            new Tabela("educacaotrabalho", "id_educacaotrabalho estuda escola ano_serie trabalha local_trabalho funcao vinculo_empregaticio cpf_adolescente",
                    "id_educacaotrabalho estuda escola ano_serie trabalha local_trabalho funcao vinculo_empregaticio cpf_adolescente",
                    "estuda escola ano_serie trabalha local_trabalho funcao vinculo_empregaticio", false),
            new Tabela("acompanhamento", "cpf_adolescente cpf_equipe tecnico_referencia",
                    "cpf_adolescente cpf_equipe tecnico_referencia", "tecnico_referencia", false),
            new Tabela("pia", "id_pia data_elaboracao diagnostico vulnerabilidades potencialidades estrategias documento_enviado cpf_adolescente",
                    "cpf_adolescente", "", "documento_enviado", false, ""),
            new Tabela("elaborarpia", "cpf_equipe id_pia", "", "", "", false, ""),
            new Tabela("medidasocioeducativa", "id_medida reincidencia tipo_medida data_inicio historico_infracional duracao_meses duracao_horas cpf_adolescente data_fim",
                    "id_medida reincidencia tipo_medida data_inicio historico_infracional duracao_meses duracao_horas cpf_adolescente data_fim",
                    "reincidencia tipo_medida data_inicio historico_infracional duracao_meses duracao_horas data_fim", false),
            new Tabela("atividade", "id_atividade nome_atividade tipo carga_horaria",
                    "id_atividade nome_atividade tipo carga_horaria", "", false),
            new Tabela("frequencia", "cpf_adolescente id_atividade data_presenca status_presenca horas_cumpridas id_medida observacoes versao_edicao",
                    "cpf_adolescente id_atividade data_presenca status_presenca horas_cumpridas id_medida observacoes",
                    "id_atividade data_presenca status_presenca horas_cumpridas id_medida observacoes", true),
            new Tabela("eventoagenda", "id_evento titulo tipo data_evento hora_inicio hora_fim local_evento observacoes status cpf_adolescente cpf_equipe",
                    "titulo tipo data_evento hora_inicio hora_fim local_evento observacoes status cpf_adolescente cpf_equipe",
                    "titulo tipo data_evento hora_inicio hora_fim local_evento observacoes status cpf_adolescente cpf_equipe",
                    true, "id_evento"),
            new Tabela("relatorioacompanhamento", "id_relatorio cpf_adolescente competencia data_emissao nome nascimento filiacao responsavel endereco telefone telefone_responsavel email processo horas registro_frequencia descumprimento",
                    "cpf_adolescente competencia data_emissao nome nascimento filiacao responsavel endereco telefone telefone_responsavel email processo horas registro_frequencia descumprimento",
                    "cpf_adolescente competencia data_emissao nome nascimento filiacao responsavel endereco telefone telefone_responsavel email processo horas registro_frequencia descumprimento",
                    true, "id_relatorio"),
            new Tabela("desligamentoinstitucional", "id_desligamento cpf_adolescente data_desligamento data_retorno registrado_por registrado_em retorno_por retorno_em corrigido_por corrigido_em versao",
                    "cpf_adolescente data_desligamento registrado_por", "data_desligamento data_retorno retorno_por retorno_em corrigido_por corrigido_em versao",
                    false, "id_desligamento")
    );

    private record Coluna(boolean ler, boolean inserir, boolean atualizar, boolean identidade,
                          boolean textoOpcional, boolean versaoFrequencia) {}
    private record Permissoes(boolean excluir, boolean bloquearContas, HashMap<String, Coluna> colunas) {}

    private static final String CONSULTA = """
            SELECT nomes.nome, a.attname, pg_catalog.has_column_privilege(c.oid, a.attnum, 'SELECT'),
                   pg_catalog.has_column_privilege(c.oid, a.attnum, 'INSERT'),
                   pg_catalog.has_column_privilege(c.oid, a.attnum, 'UPDATE'),
                   a.attidentity <> '' AND pg_catalog.pg_get_serial_sequence(
                       pg_catalog.format('%I.%I', n.nspname, c.relname), a.attname) IS NOT NULL,
                   pg_catalog.has_table_privilege(c.oid, 'DELETE'),
                   pg_catalog.has_table_privilege(c.oid, 'UPDATE,DELETE,TRUNCATE'),
                   NOT a.attnotnull AND a.attgenerated = '' AND (
                       a.atttypid = 'pg_catalog.text'::pg_catalog.regtype OR
                       (a.atttypid = 'pg_catalog.varchar'::pg_catalog.regtype AND a.atttypmod = -1)),
                   a.atttypid = 'pg_catalog.uuid'::pg_catalog.regtype AND a.attnotnull AND a.atthasdef
                       AND EXISTS (SELECT 1 FROM pg_catalog.pg_trigger t WHERE t.tgrelid = c.oid
                           AND t.tgname = 'renovar_versao_frequencia' AND t.tgenabled IN ('O','A'))
            FROM pg_catalog.unnest(?::text[]) AS nomes(nome)
            JOIN pg_catalog.pg_class c ON c.oid = pg_catalog.to_regclass(nomes.nome) AND c.relkind IN ('r','p')
            JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
            JOIN pg_catalog.pg_attribute a ON a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
            """;

    private ContratoEsquemaJdbc() {}

    static void verificar(Connection conexao) throws SQLException {
        conexao.setReadOnly(true);
        try (var estado = conexao.createStatement()) {
            estado.setQueryTimeout(4);
            try (var resultado = estado.executeQuery(
                    "SELECT pg_catalog.pg_is_in_recovery() OR pg_catalog.current_setting('default_transaction_read_only')::boolean")) {
                resultado.next();
                if (resultado.getBoolean(1)) throw new ConfiguracaoConexao.Falha("O PostgreSQL está configurado apenas para leitura.");
            }
        }
        var encontradas = new HashMap<String, Permissoes>();
        var nomes = conexao.createArrayOf("text", TABELAS.stream().map(Tabela::nome).toArray(String[]::new));
        try (var comando = conexao.prepareStatement(CONSULTA)) {
            comando.setQueryTimeout(4);
            comando.setArray(1, nomes);
            try (var resultado = comando.executeQuery()) {
                while (resultado.next()) {
                    String tabela = resultado.getString(1);
                    if (!encontradas.containsKey(tabela)) {
                        encontradas.put(tabela, new Permissoes(resultado.getBoolean(7), resultado.getBoolean(8), new HashMap<>()));
                    }
                    encontradas.get(tabela).colunas().put(resultado.getString(2), new Coluna(resultado.getBoolean(3),
                            resultado.getBoolean(4), resultado.getBoolean(5), resultado.getBoolean(6),
                            resultado.getBoolean(9), resultado.getBoolean(10)));
                }
            }
        } finally {
            nomes.free();
        }

        for (Tabela exigida : TABELAS) {
            Permissoes atual = encontradas.get(exigida.nome());
            if (atual == null) throw esquema(exigida.nome());
            for (String coluna : exigida.colunas().split(" ")) {
                if (!atual.colunas().containsKey(coluna)) throw esquema(exigida.nome() + "." + coluna);
            }
            if (!exigida.identidade().isEmpty() && !atual.colunas().get(exigida.identidade()).identidade()) {
                throw esquema(exigida.nome() + "." + exigida.identidade() + " (sequência de identidade)");
            }
            if ("equipetecnica".equals(exigida.nome()) && !atual.colunas().get("identificador_profissional").textoOpcional()) {
                throw new ConfiguracaoConexao.Falha("A coluna equipetecnica.identificador_profissional deve aceitar valores nulos "
                        + "e ser gravável, com tipo text ou varchar sem limite.");
            }
            if ("frequencia".equals(exigida.nome()) && !atual.colunas().get("versao_edicao").versaoFrequencia()) {
                throw esquema("frequencia.versao_edicao e o gatilho renovar_versao_frequencia");
            }
            exigirPermissoes(exigida.nome(), atual, exigida.ler(), Coluna::ler, "leitura");
            exigirPermissoes(exigida.nome(), atual, exigida.inserir(), Coluna::inserir, "inclusão");
            exigirPermissoes(exigida.nome(), atual, exigida.atualizar(), Coluna::atualizar, "edição");
            if (exigida.excluir() && !atual.excluir()) throw permissao(exigida.nome(), "exclusão");
            if ("equipetecnica".equals(exigida.nome()) && !atual.bloquearContas()) {
                throw permissao(exigida.nome(), "bloqueio de tabela durante a administração de contas");
            }
        }
    }

    private static void exigirPermissoes(String tabela, Permissoes atual, String colunas,
                                          Predicate<Coluna> permitida, String operacao) {
        if (colunas.isEmpty()) return;
        for (String coluna : colunas.split(" ")) {
            if (!permitida.test(atual.colunas().get(coluna))) {
                throw permissao(tabela + "." + coluna, operacao);
            }
        }
    }

    private static ConfiguracaoConexao.Falha esquema(String objeto) {
        return new ConfiguracaoConexao.Falha("O banco não contém o esquema esperado. Confira o objeto " + objeto + " e as migrações.");
    }

    private static ConfiguracaoConexao.Falha permissao(String tabela, String operacao) {
        return new ConfiguracaoConexao.Falha("A conta PostgreSQL não tem permissão de " + operacao + " em " + tabela + ".");
    }
}
