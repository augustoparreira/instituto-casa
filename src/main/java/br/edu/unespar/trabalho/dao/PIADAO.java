package br.edu.unespar.trabalho.dao;

import static br.edu.unespar.trabalho.service.AutorizacaoService.*;
import static br.edu.unespar.trabalho.model.Operacao.*;
import br.edu.unespar.trabalho.model.PIA;
import br.edu.unespar.trabalho.util.ConnectionFactory;

import java.sql.*;

/**
 * Persiste o PIA e sincroniza a confirmação de envio com o cadastro do adolescente por JDBC.
 */
public class PIADAO {

    public boolean consultarEnvio(long cpf) {
        br.edu.unespar.trabalho.service.AutorizacaoService.exigir(br.edu.unespar.trabalho.model.Operacao.PIA_CONSULTAR);
        try(Connection c=ConnectionFactory.getConnection(); PreparedStatement s=c.prepareStatement(
                "SELECT pia_enviado FROM Adolescente WHERE cpf_adolescente=?")) {
            s.setLong(1,cpf);
            try(ResultSet rs=s.executeQuery()) {
                if(!rs.next()) throw new IllegalArgumentException("Adolescente não encontrado.");
                return rs.getBoolean(1);
            }
        } catch(SQLException e) { throw new IllegalStateException("Não foi possível consultar o envio do PIA.",e); }
    }

    public void confirmarEnvio(long cpf, boolean enviado) {
        br.edu.unespar.trabalho.service.AutorizacaoService.exigir(br.edu.unespar.trabalho.model.Operacao.PIA_ALTERAR);
        try(Connection c=ConnectionFactory.getConnection()) {
            c.setAutoCommit(false);
            try {
                exigirEmTransacao(c, PIA_ALTERAR);
                try(PreparedStatement s=c.prepareStatement("UPDATE Adolescente SET pia_enviado=? WHERE cpf_adolescente=?")) {
                    s.setBoolean(1,enviado); s.setLong(2,cpf);
                    if(s.executeUpdate()!=1) throw new IllegalArgumentException("Adolescente não encontrado.");
                }
                try(PreparedStatement s=c.prepareStatement("UPDATE PIA SET documento_enviado=? WHERE cpf_adolescente=?")) {
                    s.setBoolean(1,enviado); s.setLong(2,cpf); s.executeUpdate();
                }
                c.commit();
            } catch(SQLException|RuntimeException e) { c.rollback(); throw e; }
        } catch(SQLException e) { throw new IllegalStateException("Não foi possível confirmar o envio do PIA.",e); }
    }

    public boolean inserir(PIA pia) {
        exigir(PIA_ALTERAR);

        String sql = "INSERT INTO PIA (id_pia, data_elaboracao, diagnostico, vulnerabilidades, potencialidades, estrategias, documento_enviado, cpf_adolescente) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            conn.setAutoCommit(false);
            try {
                exigirEmTransacao(conn, PIA_ALTERAR);
                stmt.setInt(1, pia.getIdPia());
                stmt.setDate(2, Date.valueOf(pia.getDataElaboracao()));
                stmt.setString(3, pia.getDiagnostico());
                stmt.setString(4, pia.getVulnerabilidades());
                stmt.setString(5, pia.getPotencialidades());
                stmt.setString(6, pia.getEstrategias());
                stmt.setBoolean(7, pia.isDocumentoEnviado());
                stmt.setLong(8, pia.getCpfAdolescente());

                stmt.executeUpdate();
                if (pia.isDocumentoEnviado()) atualizarConfirmacao(conn, pia.getIdPia(), true);
                conn.commit();
                return true;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            System.err.println("Erro ao inserir PIA: " + e.getMessage());
            return false;
        }
    }

    public PIA buscarPorCpf(long cpfAdolescente) {
        exigir(PIA_CONSULTAR);

        String sql = "SELECT p.*, a.pia_enviado AS envio_confirmado FROM PIA p "
                + "JOIN Adolescente a ON a.cpf_adolescente=p.cpf_adolescente WHERE p.cpf_adolescente = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setLong(1, cpfAdolescente);

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    PIA pia = new PIA();
                    pia.setIdPia(rs.getInt("id_pia"));
                    pia.setDataElaboracao(rs.getDate("data_elaboracao").toLocalDate());
                    pia.setDiagnostico(rs.getString("diagnostico"));
                    pia.setVulnerabilidades(rs.getString("vulnerabilidades"));
                    pia.setPotencialidades(rs.getString("potencialidades"));
                    pia.setEstrategias(rs.getString("estrategias"));
                    pia.setDocumentoEnviado(rs.getBoolean("envio_confirmado"));
                    pia.setCpfAdolescente(rs.getLong("cpf_adolescente"));
                    return pia;
                }
            }
        } catch (SQLException e) {
            System.err.println("Erro ao buscar PIA: " + e.getMessage());
        }
        return null; // Retorna nulo se o adolescente ainda não tiver um PIA cadastrado
    }

    public boolean atualizar(PIA pia) {
        exigir(PIA_ALTERAR);

        String sql = "UPDATE PIA SET diagnostico = ?, vulnerabilidades = ?, potencialidades = ?, estrategias = ?, documento_enviado = ? WHERE id_pia = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            conn.setAutoCommit(false);
            try {
                exigirEmTransacao(conn, PIA_ALTERAR);
                stmt.setString(1, pia.getDiagnostico());
                stmt.setString(2, pia.getVulnerabilidades());
                stmt.setString(3, pia.getPotencialidades());
                stmt.setString(4, pia.getEstrategias());
                stmt.setBoolean(5, pia.isDocumentoEnviado());
                stmt.setInt(6, pia.getIdPia());

                int linhasAfetadas = stmt.executeUpdate();
                if (linhasAfetadas > 0) atualizarConfirmacao(conn, pia.getIdPia(), pia.isDocumentoEnviado());
                conn.commit();
                return linhasAfetadas > 0;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            System.err.println("Erro ao atualizar PIA: " + e.getMessage());
            return false;
        }
    }

    private void atualizarConfirmacao(Connection conn, int idPia, boolean enviado) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("UPDATE Adolescente SET pia_enviado=? "
                + "WHERE cpf_adolescente=(SELECT cpf_adolescente FROM PIA WHERE id_pia=?)")) {
            stmt.setBoolean(1, enviado);
            stmt.setInt(2, idPia);
            stmt.executeUpdate();
        }
    }

    public boolean excluir(int idPia) {
        exigir(PIA_ALTERAR);

        String sql = "DELETE FROM PIA WHERE id_pia = ?";

        try (Connection conn = ConexaoEscrita.abrir(PIA_ALTERAR);
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, idPia);

            int linhasAfetadas = stmt.executeUpdate();
            conn.commit();
            return linhasAfetadas > 0;
        } catch (SQLException e) {
            System.err.println("Erro ao excluir PIA: " + e.getMessage());
            return false;
        }
    }
}
