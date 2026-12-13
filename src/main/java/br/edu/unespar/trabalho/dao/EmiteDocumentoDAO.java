package br.edu.unespar.trabalho.dao;

import br.edu.unespar.trabalho.service.AutorizacaoService;
import static br.edu.unespar.trabalho.model.Operacao.*;

import br.edu.unespar.trabalho.model.EmiteDocumento;
import br.edu.unespar.trabalho.util.ConnectionFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Registra por JDBC a associação entre o documento emitido e o membro da equipe técnica.
 */
public class EmiteDocumentoDAO {

    public boolean inserir(EmiteDocumento emite) {
        AutorizacaoService.exigir(DOCUMENTO_ALTERAR);
        String sql = "INSERT INTO EmiteDocumento (id_documento, cpf_equipe) VALUES (?, ?)";

        try (Connection conn = ConexaoEscrita.abrir(DOCUMENTO_ALTERAR);
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, emite.getIdDocumento());
            stmt.setLong(2, emite.getCpfEquipe());

            stmt.executeUpdate();
            conn.commit();
            return true;

        } catch (SQLException e) {
            System.err.println("Erro ao registrar emissão de documento: " + e.getMessage());
            return false;
        }
    }
}
