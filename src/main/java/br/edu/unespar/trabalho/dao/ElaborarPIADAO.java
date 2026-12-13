package br.edu.unespar.trabalho.dao;

import br.edu.unespar.trabalho.service.AutorizacaoService;
import static br.edu.unespar.trabalho.model.Operacao.*;

import br.edu.unespar.trabalho.model.ElaborarPIA;
import br.edu.unespar.trabalho.util.ConnectionFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Registra por JDBC a associação entre o PIA e o técnico responsável por sua elaboração.
 */
public class ElaborarPIADAO {

    // Tabela associativa pura (cpf_equipe, id_pia). A data de elaboração fica na tabela PIA.
    public boolean registrarAutoria(ElaborarPIA elaboracao) {
        AutorizacaoService.exigir(PIA_ALTERAR);
        String sql = "INSERT INTO ElaborarPIA (cpf_equipe, id_pia) VALUES (?, ?)";
        try (Connection conn = ConexaoEscrita.abrir(PIA_ALTERAR);
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, elaboracao.getCpfEquipe());
            stmt.setInt(2, elaboracao.getIdPia());
            stmt.executeUpdate();
            conn.commit();
            return true;
        } catch (SQLException e) {
            System.err.println("Erro ao registrar autoria do PIA: " + e.getMessage());
            return false;
        }
    }
}
