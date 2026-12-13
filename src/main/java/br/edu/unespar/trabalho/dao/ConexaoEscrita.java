package br.edu.unespar.trabalho.dao;

import br.edu.unespar.trabalho.model.Operacao;
import br.edu.unespar.trabalho.service.AutorizacaoService;
import br.edu.unespar.trabalho.util.ConnectionFactory;

import java.sql.Connection;
import java.sql.SQLException;

/** Abre a transação de um DAO com o bloqueio da versão da conta. */
final class ConexaoEscrita {
    private ConexaoEscrita() { }

    static Connection abrir(Operacao operacao) throws SQLException {
        var conexao = ConnectionFactory.getConnection();
        try {
            conexao.setAutoCommit(false);
            AutorizacaoService.exigirEmTransacao(conexao, operacao);
            return conexao;
        } catch (SQLException | RuntimeException erro) {
            try { conexao.close(); }
            catch (SQLException encerramento) { erro.addSuppressed(encerramento); }
            throw erro;
        }
    }
}
