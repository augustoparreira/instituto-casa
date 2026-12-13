package br.edu.unespar.trabalho.dao;

import br.edu.unespar.trabalho.model.DesligamentoInstitucional;
import br.edu.unespar.trabalho.model.EquipeTecnicaDTO;
import br.edu.unespar.trabalho.model.Operacao;
import br.edu.unespar.trabalho.model.StatusAdolescente;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.Sessao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static br.edu.unespar.trabalho.model.Operacao.*;
import static br.edu.unespar.trabalho.service.AutorizacaoService.exigir;
import static br.edu.unespar.trabalho.service.AutorizacaoService.exigirEmTransacao;

public class DesligamentoInstitucionalDAO {
    private static final String COLUNAS = "id_desligamento, cpf_adolescente, data_desligamento, data_retorno, versao";

    public record Situacao(DesligamentoInstitucional ultimo, boolean medidaVigente) {}

    public Situacao consultar(long cpf) {
        exigir(RETENCAO_CONSULTAR);
        String sql = """
                SELECT d.*, EXISTS (
                    SELECT 1 FROM MedidaSocioeducativa m
                    WHERE m.cpf_adolescente = a.cpf_adolescente AND m.data_inicio <= ?
                      AND (m.data_fim IS NULL OR m.data_fim >= ?)
                ) AS medida_vigente
                FROM Adolescente a
                LEFT JOIN LATERAL (
                    SELECT %s FROM DesligamentoInstitucional
                    WHERE cpf_adolescente = a.cpf_adolescente ORDER BY id_desligamento DESC LIMIT 1
                ) d ON true
                WHERE a.cpf_adolescente = ?
                """.formatted(COLUNAS);
        try (Connection c = ConnectionFactory.getConnection(); PreparedStatement s = c.prepareStatement(sql)) {
            LocalDate hoje = DesligamentoInstitucional.hoje();
            s.setObject(1, hoje);
            s.setObject(2, hoje);
            s.setLong(3, cpf);
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Adolescente não encontrado.");
                return new Situacao(r.getObject("id_desligamento") == null ? null : ler(r), r.getBoolean("medida_vigente"));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar o desligamento institucional.", e);
        }
    }

    public List<DesligamentoInstitucional> listarHistorico(long cpf) {
        exigir(RETENCAO_HISTORICO_CONSULTAR);
        try (Connection c = ConnectionFactory.getConnection()) {
            return List.copyOf(periodos(c, cpf).reversed());
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar o histórico de desligamentos.", e);
        }
    }

    public Map<Long, DesligamentoInstitucional> listarParaRevisao() {
        exigir(RETENCAO_CONSULTAR);
        LocalDate hoje = DesligamentoInstitucional.hoje();
        Map<Long, DesligamentoInstitucional> revisao = new HashMap<>();
        String sql = "SELECT " + COLUNAS + " FROM DesligamentoInstitucional WHERE data_retorno IS NULL";
        try (Connection c = ConnectionFactory.getConnection(); PreparedStatement s = c.prepareStatement(sql);
             ResultSet r = s.executeQuery()) {
            while (r.next()) {
                var periodo = ler(r);
                if (periodo.requerRevisao(hoje)) revisao.put(periodo.cpfAdolescente(), periodo);
            }
            return Map.copyOf(revisao);
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar a revisão de retenção.", e);
        }
    }

    public void registrar(long cpf, LocalDate data, DesligamentoInstitucional esperado) {
        gravar(RETENCAO_DESLIGAR, cpf, data, (c, periodos, operador) -> {
            var ultimo = periodos.isEmpty() ? null : periodos.getLast();
            conferirVersao(ultimo, esperado);
            if (ultimo != null && ultimo.vigente())
                throw new IllegalArgumentException("Já existe um desligamento vigente.");
            if (ultimo != null && data.isBefore(ultimo.dataRetorno()))
                throw new IllegalArgumentException("O novo desligamento deve ocorrer a partir do último retorno.");
            try (PreparedStatement s = c.prepareStatement("""
                    INSERT INTO DesligamentoInstitucional(cpf_adolescente, data_desligamento, registrado_por)
                    VALUES (?, ?, ?)
                    """)) {
                s.setLong(1, cpf);
                s.setObject(2, data);
                s.setLong(3, operador);
                s.executeUpdate();
            }
            alterarSituacao(c, cpf, StatusAdolescente.INATIVO);
        });
    }

    public void corrigirData(long cpf, LocalDate data, DesligamentoInstitucional esperado) {
        gravar(RETENCAO_CORRIGIR_DATA, cpf, data, (c, periodos, operador) -> {
            int indice = localizar(periodos, esperado);
            var periodo = periodos.get(indice);
            if ((indice > 0 && data.isBefore(periodos.get(indice - 1).dataRetorno()))
                    || (periodo.dataRetorno() != null && data.isAfter(periodo.dataRetorno())))
                throw new IllegalArgumentException("A data deve respeitar o retorno deste período e o período anterior.");
            if (data.equals(periodo.dataDesligamento())) return;
            atualizarPeriodo(c, """
                    UPDATE DesligamentoInstitucional SET data_desligamento = ?, corrigido_por = ?,
                        corrigido_em = CURRENT_TIMESTAMP, versao = versao + 1
                    WHERE id_desligamento = ? AND versao = ?
                    """, data, operador, periodo);
        });
    }

    public void registrarRetorno(long cpf, LocalDate data, DesligamentoInstitucional esperado) {
        gravar(RETENCAO_REGISTRAR_RETORNO, cpf, data, (c, periodos, operador) -> {
            int indice = localizar(periodos, esperado);
            var periodo = periodos.get(indice);
            if (!periodo.vigente()) throw new IllegalArgumentException("O período já foi encerrado.");
            if (data.isBefore(periodo.dataDesligamento()))
                throw new IllegalArgumentException("O retorno deve ocorrer a partir da data de desligamento.");
            atualizarPeriodo(c, """
                    UPDATE DesligamentoInstitucional SET data_retorno = ?, retorno_por = ?,
                        retorno_em = CURRENT_TIMESTAMP, versao = versao + 1
                    WHERE id_desligamento = ? AND versao = ?
                    """, data, operador, periodo);
            alterarSituacao(c, cpf, StatusAdolescente.ATIVO);
        });
    }

    // O chamador já obteve a trava de escrita da linha de Adolescente na mesma transação.
    static void exigirSemDesligamentoVigente(Connection c, long cpf) throws SQLException {
        try (PreparedStatement s = c.prepareStatement("""
                SELECT 1 FROM DesligamentoInstitucional WHERE cpf_adolescente = ? AND data_retorno IS NULL
                """)) {
            s.setLong(1, cpf);
            try (ResultSet r = s.executeQuery()) {
                if (r.next()) throw new IllegalArgumentException(
                        "Há um desligamento vigente. Registre o retorno no perfil antes de alterar a situação.");
            }
        }
    }

    private void gravar(Operacao operacao, long cpf, LocalDate data, Alteracao alteracao) {
        EquipeTecnicaDTO usuario = Sessao.getUsuarioLogado();
        exigir(operacao);
        if (data == null || data.isAfter(DesligamentoInstitucional.hoje()))
            throw new IllegalArgumentException("Informe uma data efetiva, igual ou anterior a hoje.");
        try (Connection c = ConnectionFactory.getConnection()) {
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
            try {
                exigirEmTransacao(c, operacao);
                bloquearAdolescente(c, cpf);
                exigir(operacao);
                if (usuario == null || usuario != Sessao.getUsuarioLogado()) throw new AcessoNegadoException();
                alteracao.aplicar(c, periodos(c, cpf), usuario.getCpfEquipe());
                c.commit();
            } catch (SQLException | RuntimeException e) {
                try { c.rollback(); } catch (SQLException falha) { e.addSuppressed(falha); }
                throw e;
            }
        } catch (SQLException e) {
            if ("23P01".equals(e.getSQLState()) || "23505".equals(e.getSQLState()))
                throw new IllegalArgumentException("O período conflita com outro desligamento. Recarregue o perfil.", e);
            throw new IllegalStateException("Não foi possível confirmar a alteração. Recarregue o perfil antes de tentar novamente.", e);
        }
    }

    private void bloquearAdolescente(Connection c, long cpf) throws SQLException {
        try (PreparedStatement s = c.prepareStatement("SELECT 1 FROM Adolescente WHERE cpf_adolescente = ? FOR UPDATE")) {
            s.setLong(1, cpf);
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Adolescente não encontrado.");
            }
        }
    }

    private List<DesligamentoInstitucional> periodos(Connection c, long cpf) throws SQLException {
        List<DesligamentoInstitucional> periodos = new ArrayList<>();
        String sql = "SELECT " + COLUNAS + " FROM DesligamentoInstitucional WHERE cpf_adolescente = ? ORDER BY id_desligamento";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setLong(1, cpf);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) periodos.add(ler(r));
            }
        }
        return periodos;
    }

    private static DesligamentoInstitucional ler(ResultSet r) throws SQLException {
        return new DesligamentoInstitucional(r.getLong("id_desligamento"), r.getLong("cpf_adolescente"),
                r.getObject("data_desligamento", LocalDate.class), r.getObject("data_retorno", LocalDate.class),
                r.getLong("versao"));
    }

    private int localizar(List<DesligamentoInstitucional> periodos, DesligamentoInstitucional esperado) {
        if (esperado != null) {
            for (int i = 0; i < periodos.size(); i++) {
                var periodo = periodos.get(i);
                if (periodo.id() == esperado.id()) {
                    conferirVersao(periodo, esperado);
                    return i;
                }
            }
        }
        throw new IllegalArgumentException("O período mudou. Recarregue o perfil antes de editar.");
    }

    private void conferirVersao(DesligamentoInstitucional atual, DesligamentoInstitucional esperado) {
        if (atual == null ? esperado != null : esperado == null || atual.id() != esperado.id()
                || atual.versao() != esperado.versao())
            throw new IllegalArgumentException("O período mudou. Recarregue o perfil antes de editar.");
    }

    private void atualizarPeriodo(Connection c, String sql, LocalDate data, long operador,
                                  DesligamentoInstitucional atual) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setObject(1, data);
            s.setLong(2, operador);
            s.setLong(3, atual.id());
            s.setLong(4, atual.versao());
            if (s.executeUpdate() != 1)
                throw new IllegalArgumentException("O período mudou. Recarregue o perfil antes de editar.");
        }
    }

    private void alterarSituacao(Connection c, long cpf, StatusAdolescente status) throws SQLException {
        try (PreparedStatement s = c.prepareStatement("UPDATE Adolescente SET status = ? WHERE cpf_adolescente = ?")) {
            s.setString(1, status.getCodigo());
            s.setLong(2, cpf);
            if (s.executeUpdate() != 1) throw new IllegalArgumentException("Adolescente não encontrado.");
        }
    }

    @FunctionalInterface
    private interface Alteracao {
        void aplicar(Connection conexao, List<DesligamentoInstitucional> periodos, long operador) throws SQLException;
    }
}
