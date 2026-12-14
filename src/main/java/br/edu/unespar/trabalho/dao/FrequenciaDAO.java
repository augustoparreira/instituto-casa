package br.edu.unespar.trabalho.dao;

import static br.edu.unespar.trabalho.service.AutorizacaoService.*;
import static br.edu.unespar.trabalho.model.Operacao.*;
import br.edu.unespar.trabalho.model.*;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.Sessao;
import java.sql.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Persiste frequências e recalcula horas e situação do adolescente em transações JDBC.
 */
public class FrequenciaDAO {
    public boolean registrar(Frequencia frequencia) {
        return salvar(null, frequencia, true);
    }

    public boolean atualizar(Frequencia frequencia) {
        return atualizar(frequencia, frequencia);
    }

    public boolean atualizar(Frequencia original, Frequencia correcao) {
        return atualizar(original, correcao, original.getIdMedida() != null || correcao.getIdMedida() != null);
    }

    /** Na correção parcial, valores ausentes mantêm os dados da versão selecionada. */
    public boolean atualizar(Frequencia original, Frequencia correcao, boolean alterarVinculo) {
        if (original.getCpfAdolescente() != correcao.getCpfAdolescente())
            throw new IllegalArgumentException("Não é possível trocar o adolescente deste lançamento.");
        return salvar(original, correcao, alterarVinculo);
    }

    private boolean salvar(Frequencia original, Frequencia f, boolean alterarVinculo) {
        boolean edicao = original != null;
        Operacao operacao = edicao ? FREQUENCIA_EDITAR : FREQUENCIA_REGISTRAR;
        exigir(operacao);
        var ator = Sessao.getUsuarioLogado();
        try (Connection c = ConnectionFactory.getConnection()) {
            c.setAutoCommit(false);
            try {
                var permissoes = exigirEmTransacao(c, operacao);
                bloquearAdolescente(c, f.getCpfAdolescente());
                Frequencia anterior = edicao ? consultarParaCorrecao(c, original) : null;
                Frequencia dados = resolverAlteracoes(f, anterior, permissoes, alterarVinculo);
                dados.validar();
                verificarMedida(c, dados);
                verificarHorasDoDia(c, dados, anterior);
                YearMonth mes = YearMonth.from(dados.getDataPresenca());
                YearMonth mesOriginal = edicao ? YearMonth.from(anterior.getDataPresenca()) : mes;
                boolean irregularAntes = temDescumprimento(c, dados.getCpfAdolescente(), mes);
                boolean irregularOrigem = !mes.equals(mesOriginal)
                        && temDescumprimento(c, dados.getCpfAdolescente(), mesOriginal);
                UUID versao = persistir(c, dados, anterior);
                if (ator == null || Sessao.getUsuarioLogado() != ator) throw new AcessoNegadoException();
                if (edicao) registrarCorrecao(c, ator.getCpfEquipe(), anterior, dados);
                if (!mes.equals(mesOriginal)) sincronizarStatusAdolescente(c, dados.getCpfAdolescente(), mesOriginal, irregularOrigem);
                sincronizarStatusAdolescente(c, dados.getCpfAdolescente(), mes, irregularAntes);
                c.commit();
                f.setVersaoEdicao(versao);
                return true;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState()))
                throw new IllegalArgumentException("Já existe lançamento nesta atividade e data. Selecione-o para editar.", e);
            throw new IllegalStateException("Não foi possível salvar a frequência.", e);
        }
    }

    private Frequencia consultarParaCorrecao(Connection c, Frequencia original) throws SQLException {
        try (var consulta = c.prepareStatement("""
                SELECT status_presenca,horas_cumpridas,id_medida,observacoes,versao_edicao FROM Frequencia
                WHERE cpf_adolescente=? AND id_atividade=? AND data_presenca=? FOR UPDATE
                """)) {
            preencherChave(consulta, 1, original);
            try (var r = consulta.executeQuery()) {
                if (!r.next() || !Objects.equals(original.getVersaoEdicao(), r.getObject("versao_edicao", UUID.class)))
                    throw new IllegalArgumentException("O lançamento foi alterado ou removido. Recarregue o dia e selecione o registro novamente.");
                Frequencia anterior = new Frequencia();
                anterior.setCpfAdolescente(original.getCpfAdolescente());
                anterior.setIdAtividade(original.getIdAtividade());
                anterior.setDataPresenca(original.getDataPresenca());
                anterior.setStatusPresenca(StatusPresenca.fromCodigo(r.getString("status_presenca")));
                anterior.setHorasCumpridas((Integer) r.getObject("horas_cumpridas"));
                anterior.setIdMedida((Integer) r.getObject("id_medida"));
                anterior.setObservacoes(r.getString("observacoes"));
                return anterior;
            }
        }
    }

    private Frequencia resolverAlteracoes(Frequencia f, Frequencia anterior, java.util.Set<Operacao> permissoes,
                                         boolean alterarVinculo) {
        Frequencia dados = new Frequencia();
        dados.setCpfAdolescente(f.getCpfAdolescente());
        dados.setIdAtividade(anterior != null && f.getIdAtividade() == 0 ? anterior.getIdAtividade() : f.getIdAtividade());
        dados.setDataPresenca(anterior != null && f.getDataPresenca() == null ? anterior.getDataPresenca() : f.getDataPresenca());
        dados.setStatusPresenca(anterior != null && f.getStatusPresenca() == null ? anterior.getStatusPresenca() : f.getStatusPresenca());
        Integer medidaAnterior = anterior == null ? null : anterior.getIdMedida();
        int horasAnteriores = anterior == null ? 0 : anterior.getHorasContabilizadas();
        String notaAnterior = anterior == null ? null : anterior.getObservacoes();

        boolean podeVincular = permissoes.contains(FREQUENCIA_MEDIDA_VINCULAR);
        if (alterarVinculo && !podeVincular
                && !Objects.equals(f.getIdMedida(), medidaAnterior)) throw new AcessoNegadoException();
        dados.setIdMedida(alterarVinculo && podeVincular ? f.getIdMedida() : medidaAnterior);

        if (permissoes.contains(HORAS_PSC_REGISTRAR)) {
            Integer horas = f.getHorasCumpridas();
            if (horas == null && anterior != null) horas = dados.isPresente() ? horasAnteriores : 0;
            dados.setHorasCumpridas(horas);
        } else {
            if (f.getHorasCumpridas() != null && f.getHorasCumpridas() != horasAnteriores
                    || horasAnteriores > 0 && !dados.isPresente()) throw new AcessoNegadoException();
            dados.setHorasCumpridas(horasAnteriores);
        }

        String nota = f.getObservacoes() == null ? null : f.getObservacoes().trim();
        if (anterior != null && nota != null && !permissoes.contains(FREQUENCIA_JUSTIFICATIVA_ALTERAR)) {
            boolean inserirJustificativa = (notaAnterior == null || notaAnterior.isBlank())
                    && dados.getStatusPresenca() == StatusPresenca.FALTA_JUSTIFICADA && !nota.isBlank();
            if (!inserirJustificativa)
                throw new AcessoNegadoException();
        }
        dados.setObservacoes(nota == null ? (anterior == null ? "" : notaAnterior) : nota);
        return dados;
    }

    private void verificarMedida(Connection c, Frequencia f) throws SQLException {
        if (f.getIdMedida() == null) {
            if (f.getHorasContabilizadas() > 0)
                throw new IllegalArgumentException("Selecione a PSC para contabilizar horas.");
            return;
        }
        try (var s = c.prepareStatement("""
                SELECT tipo_medida FROM MedidaSocioeducativa
                WHERE id_medida=? AND cpf_adolescente=? AND upper(btrim(tipo_medida)) IN ('LA','PSC')
                  AND data_inicio<=? AND (data_fim IS NULL OR data_fim>=?)
                """)) {
            s.setInt(1, f.getIdMedida());
            s.setLong(2, f.getCpfAdolescente());
            s.setObject(3, f.getDataPresenca());
            s.setObject(4, f.getDataPresenca());
            try (var r = s.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("A medida selecionada não pertence ao adolescente ou não abrange a data.");
                if (TipoMedida.fromCodigo(r.getString(1)) == TipoMedida.LA && f.getHorasContabilizadas() > 0)
                    throw new IllegalArgumentException("Comparecimento de LA não contabiliza horas de PSC.");
            }
        }
    }

    private void verificarHorasDoDia(Connection c, Frequencia f, Frequencia anterior) throws SQLException {
        if (totalSemOriginal(c, f.getCpfAdolescente(), f.getDataPresenca(), anterior) + f.getHorasContabilizadas() > 24
                || anterior != null && !anterior.getDataPresenca().equals(f.getDataPresenca())
                && totalSemOriginal(c, f.getCpfAdolescente(), anterior.getDataPresenca(), anterior) > 24)
            throw new IllegalArgumentException("A soma de horas de um dos dias envolvidos ultrapassa 24.");
    }

    private int totalSemOriginal(Connection c, long cpf, LocalDate data, Frequencia anterior) throws SQLException {
        String sql = """
                SELECT COALESCE(sum(horas_cumpridas),0) FROM Frequencia
                WHERE cpf_adolescente=? AND data_presenca=? AND upper(btrim(status_presenca))='PRESENTE'
                """;
        if (anterior != null) sql += " AND NOT (id_atividade=? AND data_presenca=?)";
        try (var consulta = c.prepareStatement(sql)) {
            consulta.setLong(1, cpf);
            consulta.setObject(2, data);
            if (anterior != null) {
                consulta.setInt(3, anterior.getIdAtividade());
                consulta.setObject(4, anterior.getDataPresenca());
            }
            try (var r = consulta.executeQuery()) {
                r.next();
                return r.getInt(1);
            }
        }
    }

    private UUID persistir(Connection c, Frequencia f, Frequencia anterior) throws SQLException {
        String sql = anterior == null
                ? "INSERT INTO Frequencia(status_presenca,horas_cumpridas,id_medida,observacoes,cpf_adolescente,id_atividade,data_presenca) VALUES(?,?,?,?,?,?,?)"
                : "UPDATE Frequencia SET status_presenca=?,horas_cumpridas=?,id_medida=?,observacoes=?,id_atividade=?,data_presenca=? WHERE cpf_adolescente=? AND id_atividade=? AND data_presenca=?";
        try (var s = c.prepareStatement(sql + " RETURNING versao_edicao")) {
            s.setString(1, f.getStatusPresenca().getCodigo());
            s.setInt(2, f.getHorasContabilizadas());
            s.setObject(3, f.getIdMedida());
            s.setString(4, f.getObservacoes());
            if (anterior == null) preencherChave(s, 5, f);
            else {
                s.setInt(5, f.getIdAtividade());
                s.setObject(6, f.getDataPresenca());
                preencherChave(s, 7, anterior);
            }
            try (var r = s.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("O lançamento não existe mais. Atualize a tela.");
                return r.getObject(1, UUID.class);
            }
        }
    }

    private void registrarCorrecao(Connection c, long ator, Frequencia antes, Frequencia depois) throws SQLException {
        var alteradas = new ArrayList<String>();
        if (!antes.getDataPresenca().equals(depois.getDataPresenca())) alteradas.add("data");
        if (antes.getIdAtividade() != depois.getIdAtividade()) alteradas.add("atividade");
        if (antes.getStatusPresenca() != depois.getStatusPresenca()) alteradas.add("situação");
        if (antes.getHorasContabilizadas() != depois.getHorasContabilizadas()) alteradas.add("horas");
        if (!java.util.Objects.equals(antes.getIdMedida(), depois.getIdMedida())) alteradas.add("vínculo");
        if (!java.util.Objects.equals(antes.getObservacoes(), depois.getObservacoes())) alteradas.add("justificativa");
        if (alteradas.isEmpty()) return;
        try (var s = c.prepareStatement("""
                INSERT INTO HistoricoCorrecaoFrequencia(cpf_ator,cpf_adolescente,atividade_anterior,atividade_nova,
                    data_anterior,data_nova,campos_alterados) VALUES(?,?,?,?,?,?,?)
                """)) {
            s.setLong(1, ator);
            s.setLong(2, antes.getCpfAdolescente());
            s.setInt(3, antes.getIdAtividade());
            s.setInt(4, depois.getIdAtividade());
            s.setObject(5, antes.getDataPresenca());
            s.setObject(6, depois.getDataPresenca());
            s.setString(7, String.join(", ", alteradas));
            s.executeUpdate();
        }
    }

    private void preencherChave(PreparedStatement s, int posicao, Frequencia f) throws SQLException {
        s.setLong(posicao, f.getCpfAdolescente());
        s.setInt(posicao + 1, f.getIdAtividade());
        s.setObject(posicao + 2, f.getDataPresenca());
    }

    private void bloquearAdolescente(Connection c, long cpf) throws SQLException {
        try (var s = c.prepareStatement("SELECT cpf_adolescente FROM Adolescente WHERE cpf_adolescente=? FOR UPDATE")) {
            s.setLong(1, cpf);
            try (var r = s.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Adolescente não encontrado.");
            }
        }
    }

    public boolean excluir(Frequencia f) {
        exigir(FREQUENCIA_EXCLUIR);
        try (Connection c = ConnectionFactory.getConnection()) {
            c.setAutoCommit(false);
            try {
                exigirEmTransacao(c, FREQUENCIA_EXCLUIR);
                bloquearAdolescente(c, f.getCpfAdolescente());
                consultarParaCorrecao(c, f);
                YearMonth mes = YearMonth.from(f.getDataPresenca());
                boolean irregularAntes = temDescumprimento(c, f.getCpfAdolescente(), mes);
                boolean excluiu;
                try (var s = c.prepareStatement("DELETE FROM Frequencia WHERE cpf_adolescente=? AND id_atividade=? AND data_presenca=?")) {
                    preencherChave(s, 1, f);
                    excluiu = s.executeUpdate() == 1;
                }
                if (excluiu) sincronizarStatusAdolescente(c, f.getCpfAdolescente(), mes, irregularAntes);
                c.commit();
                return excluiu;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível excluir o lançamento.", e);
        }
    }

    /** Datas distintas: duas no mês, ou duas na virada separadas por até 15 dias corridos. */
    private boolean temDescumprimento(Connection c,long cpf,YearMonth mes) throws SQLException {
        String sql = """
                WITH faltas AS (
                    SELECT DISTINCT data_presenca FROM Frequencia
                    WHERE cpf_adolescente=? AND upper(btrim(status_presenca))=?
                ), pares AS (
                    SELECT data_presenca, lag(data_presenca) OVER (ORDER BY data_presenca) AS anterior
                    FROM faltas
                )
                SELECT 1 FROM pares
                WHERE (date_trunc('month',data_presenca) = date_trunc('month',anterior)
                       OR data_presenca - anterior <= %d)
                """.formatted(FrequenciaMensalDTO.INTERVALO_VIRADA_DIAS);
        if (mes != null) sql += " AND (data_presenca BETWEEN ? AND ? OR anterior BETWEEN ? AND ?)";
        try (PreparedStatement s=c.prepareStatement(sql + " LIMIT 1")) {
            s.setLong(1,cpf);
            s.setString(2,StatusPresenca.FALTA_INJUSTIFICADA.getCodigo());
            if (mes != null) {
                s.setObject(3,mes.atDay(1)); s.setObject(4,mes.atEndOfMonth());
                s.setObject(5,mes.atDay(1)); s.setObject(6,mes.atEndOfMonth());
            }
            try (ResultSet r=s.executeQuery()) { return r.next(); }
        }
    }

    /**
     * Mantém o status do adolescente coerente com o mês do lançamento e as viradas adjacentes:
     * - ao atingir o limite de faltas injustificadas, ATIVO passa para EM_DESCUMPRIMENTO;
     * - uma correção ou exclusão só devolve para ATIVO se não houver outro descumprimento.
     * INATIVO e EM_ANALISE_EXTINCAO nunca são alterados automaticamente.
     */
    private void sincronizarStatusAdolescente(Connection c,long cpf,YearMonth mes,boolean irregularAntes) throws SQLException {
        String de,para;
        if(temDescumprimento(c,cpf,mes)) { de=StatusAdolescente.ATIVO.getCodigo(); para=StatusAdolescente.EM_DESCUMPRIMENTO.getCodigo(); }
        else if(irregularAntes && !temDescumprimento(c,cpf,null)) {
            de=StatusAdolescente.EM_DESCUMPRIMENTO.getCodigo(); para=StatusAdolescente.ATIVO.getCodigo();
        }
        else return;
        try(PreparedStatement s=c.prepareStatement("UPDATE Adolescente SET status=? WHERE cpf_adolescente=? AND upper(status)=?")) {
            s.setString(1,para); s.setLong(2,cpf); s.setString(3,de); s.executeUpdate();
        }
    }

    public List<Frequencia> listar(long cpf,LocalDate inicio,LocalDate fim) {
        exigir(FREQUENCIA_CONSULTAR);
        return listar(cpf,inicio,fim,pode(FREQUENCIA_JUSTIFICATIVA_CONSULTAR));
    }

    public List<Frequencia> listarParaRelatorioOperacional(long cpf,YearMonth competencia) {
        exigir(RELATORIO_OPERACIONAL_GERAR);
        exigir(FREQUENCIA_CONSULTAR);
        if (cpf <= 0) throw new IllegalArgumentException("Selecione um adolescente.");
        return listar(cpf,competencia.atDay(1),competencia.atEndOfMonth(),false);
    }

    private List<Frequencia> listar(long cpf,LocalDate inicio,LocalDate fim,boolean incluirJustificativas) {
        List<Frequencia> lista=new ArrayList<>();
        boolean medidas = pode(FREQUENCIA_MEDIDA_VINCULAR) || pode(MEDIDA_CONSULTAR);
        String horas = pode(HORAS_PSC_CONSULTAR) ? "f.horas_cumpridas" : "0";
        String notas = incluirJustificativas ? "f.observacoes" : "NULL::text";
        String vinculo = medidas ? "f.id_medida,m.tipo_medida" : "NULL::integer AS id_medida,NULL::text AS tipo_medida";
        String sql="SELECT f.cpf_adolescente,f.id_atividade,f.data_presenca,f.status_presenca,"
                + horas+" AS horas_cumpridas,"+notas+" AS observacoes,"+vinculo+",a.nome_atividade,f.versao_edicao "
                + "FROM Frequencia f JOIN Atividade a ON a.id_atividade=f.id_atividade "
                + (medidas ? "LEFT JOIN MedidaSocioeducativa m ON m.id_medida=f.id_medida " : "")
                + "WHERE (?=0 OR f.cpf_adolescente=?) AND f.data_presenca BETWEEN ? AND ? ORDER BY f.data_presenca DESC,a.nome_atividade";
        try(Connection c=ConnectionFactory.getConnection(); PreparedStatement s=c.prepareStatement(sql)) {
            s.setLong(1,cpf); s.setLong(2,cpf); s.setObject(3,inicio); s.setObject(4,fim);
            try(ResultSet r=s.executeQuery()) { while(r.next()) {
                Frequencia f=new Frequencia(); f.setCpfAdolescente(r.getLong("cpf_adolescente")); f.setIdAtividade(r.getInt("id_atividade"));
                f.setNomeAtividade(r.getString("nome_atividade")); f.setDataPresenca(r.getDate("data_presenca").toLocalDate());
                f.setStatusPresenca(StatusPresenca.fromCodigo(r.getString("status_presenca"))); f.setHorasCumpridas((Integer)r.getObject("horas_cumpridas"));
                f.setIdMedida((Integer)r.getObject("id_medida")); f.setObservacoes(r.getString("observacoes")); lista.add(f);
                f.setVersaoEdicao(r.getObject("versao_edicao", UUID.class));
                f.setTipoMedida(r.getString("tipo_medida")==null?null:TipoMedida.fromCodigo(r.getString("tipo_medida")));
            } }
            return lista;
        } catch(SQLException e) { throw new IllegalStateException("Não foi possível consultar as frequências.",e); }
    }

    public int consultarFaltas(long cpf) {
        exigir(FREQUENCIA_CONSULTAR); return consultarFaltas(cpf,YearMonth.now()); }
    public int consultarFaltas(long cpf,YearMonth mes) {
        exigir(FREQUENCIA_CONSULTAR);
        return (int)listar(cpf,mes.atDay(1),mes.atEndOfMonth()).stream()
                .filter(f->f.getStatusPresenca()==StatusPresenca.FALTA_INJUSTIFICADA)
                .map(Frequencia::getDataPresenca).distinct().count();
    }
}
