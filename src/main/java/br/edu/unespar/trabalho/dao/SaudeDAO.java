package br.edu.unespar.trabalho.dao;

import static br.edu.unespar.trabalho.service.AutorizacaoService.*;
import static br.edu.unespar.trabalho.model.Operacao.*;
import br.edu.unespar.trabalho.model.Saude;
import br.edu.unespar.trabalho.util.ConnectionFactory;

import java.sql.*;

/**
 * Persiste e consulta os dados de saúde do adolescente por JDBC.
 */
public class SaudeDAO {

    public boolean inserir(Saude saude) {
        exigir(SAUDE_ALTERAR);

        String sql = "INSERT INTO Saude (id_fichaSaude, ubs_referencia, uso_spa, observacoes, substancias_utilizadas, cpf_adolescente) VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection conn = ConexaoEscrita.abrir(SAUDE_ALTERAR);
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, saude.getIdFichaSaude());
            stmt.setString(2, saude.getUbsReferencia());
            stmt.setBoolean(3, saude.isUsoSpa());
            stmt.setString(4, saude.getObservacoes());

            if (saude.isUsoSpa() && saude.getSubstanciasUtilizadas() != null) {
                stmt.setString(5, saude.getSubstanciasUtilizadas());
            } else {
                stmt.setNull(5, Types.VARCHAR);
            }

            stmt.setLong(6, saude.getCpfAdolescente());

            stmt.executeUpdate();
            conn.commit();
            return true;

        } catch (SQLException e) {
            System.err.println("Erro ao salvar os dados de saúde: " + e.getMessage());
            return false;
        }
    }

    public Saude buscarPorCpf(long cpfAdolescente) {
        exigir(SAUDE_CONSULTAR);

        String sql = "SELECT * FROM Saude WHERE cpf_adolescente = ?";
        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, cpfAdolescente);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    Saude saude = new Saude();
                    saude.setIdFichaSaude(rs.getInt("id_fichaSaude"));
                    saude.setUbsReferencia(rs.getString("ubs_referencia"));
                    saude.setUsoSpa(rs.getBoolean("uso_spa"));
                    saude.setObservacoes(rs.getString("observacoes"));
                    saude.setSubstanciasUtilizadas(rs.getString("substancias_utilizadas"));
                    saude.setCpfAdolescente(rs.getLong("cpf_adolescente"));
                    return saude;
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível carregar os dados cadastrais.", e);
        }
        return null;
    }

    public boolean atualizar(Saude saude) {
        exigir(SAUDE_ALTERAR);

        String sql = "UPDATE Saude SET ubs_referencia = ?, uso_spa = ?, observacoes = ?, substancias_utilizadas = ? WHERE cpf_adolescente = ?";
        try (Connection conn = ConexaoEscrita.abrir(SAUDE_ALTERAR);
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, saude.getUbsReferencia());
            stmt.setBoolean(2, saude.isUsoSpa());
            stmt.setString(3, saude.getObservacoes());
            if (saude.isUsoSpa() && saude.getSubstanciasUtilizadas() != null) {
                stmt.setString(4, saude.getSubstanciasUtilizadas());
            } else {
                stmt.setNull(4, Types.VARCHAR);
            }
            stmt.setLong(5, saude.getCpfAdolescente());
            boolean gravado = stmt.executeUpdate() > 0;
            conn.commit();
            return gravado;
        } catch (SQLException e) {
            System.err.println("Erro ao atualizar saúde: " + e.getMessage());
            return false;
        }
    }
}
