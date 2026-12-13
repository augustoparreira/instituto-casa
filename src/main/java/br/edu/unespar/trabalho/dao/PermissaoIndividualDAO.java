package br.edu.unespar.trabalho.dao;

import br.edu.unespar.trabalho.model.NivelAcesso;
import br.edu.unespar.trabalho.model.Operacao;
import br.edu.unespar.trabalho.service.PoliticaPermissoes;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.EnumMap;
import java.util.Map;

/** Usado pela administração e pela autenticação dentro das respectivas operações JDBC. */
final class PermissaoIndividualDAO {
    static final String PROJECAO = """
            , ARRAY(SELECT pi.operacao || ':' || pi.concedida::text FROM PermissaoIndividual pi
                    WHERE pi.cpf_equipe=e.cpf_equipe) AS permissoes_individuais
            """;

    private PermissaoIndividualDAO() { }

    static Map<Operacao, Boolean> mapear(ResultSet resultado) throws SQLException {
        var permissoes = new EnumMap<Operacao, Boolean>(Operacao.class);
        var coluna = resultado.getArray("permissoes_individuais");
        try {
            for (var item : (String[]) coluna.getArray()) {
                int separador = item.indexOf(':');
                permissoes.put(Operacao.valueOf(item.substring(0, separador)),
                        Boolean.parseBoolean(item.substring(separador + 1)));
            }
        } finally {
            coluna.free();
        }
        return Map.copyOf(permissoes);
    }

    static void atualizar(Connection conexao, long ator, long alvo, NivelAcesso perfilAnterior,
                          NivelAcesso perfilNovo, Map<Operacao, Boolean> anterior,
                          Map<Operacao, Boolean> nova) throws SQLException {
        if (!anterior.equals(nova)) {
            try (var remover = conexao.prepareStatement("DELETE FROM PermissaoIndividual WHERE cpf_equipe=?")) {
                remover.setLong(1, alvo);
                remover.executeUpdate();
            }
            try (var inserir = conexao.prepareStatement(
                    "INSERT INTO PermissaoIndividual(cpf_equipe,operacao,concedida) VALUES(?,?,?)")) {
                for (var excecao : nova.entrySet()) {
                    inserir.setLong(1, alvo);
                    inserir.setString(2, excecao.getKey().name());
                    inserir.setBoolean(3, excecao.getValue());
                    inserir.addBatch();
                }
                inserir.executeBatch();
            }
        }

        var antes = PoliticaPermissoes.efetivas(perfilAnterior, anterior);
        var depois = PoliticaPermissoes.efetivas(perfilNovo, nova);
        try (var historico = conexao.prepareStatement("""
                INSERT INTO HistoricoPermissaoIndividual(cpf_ator,cpf_alvo,operacao,valor_anterior,valor_novo)
                VALUES(?,?,?,?,?)
                """)) {
            for (var operacao : Operacao.values()) {
                if (antes.contains(operacao) == depois.contains(operacao)
                        && java.util.Objects.equals(anterior.get(operacao), nova.get(operacao))) continue;
                historico.setLong(1, ator);
                historico.setLong(2, alvo);
                historico.setString(3, operacao.name());
                historico.setBoolean(4, antes.contains(operacao));
                historico.setBoolean(5, depois.contains(operacao));
                historico.addBatch();
            }
            historico.executeBatch();
        }
    }
}
