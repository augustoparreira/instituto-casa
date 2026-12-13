package br.edu.unespar.trabalho.dao;

import static br.edu.unespar.trabalho.service.AutorizacaoService.*;
import static br.edu.unespar.trabalho.model.Operacao.*;
import br.edu.unespar.trabalho.model.EventoAgenda;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Persiste compromissos e valida conflitos de horário dos participantes em transações JDBC.
 */
public class EventoAgendaDAO {
    public boolean inserir(EventoAgenda evento) {
        exigir(AGENDA_CADASTRAR); return salvar(evento,false); }
    public boolean atualizar(EventoAgenda evento) {
        exigir(AGENDA_EDITAR); return salvar(evento,true); }

    private boolean salvar(EventoAgenda e,boolean edicao) {
        if(!edicao) e.validar();
        try(Connection c=ConnectionFactory.getConnection()) {
            c.setAutoCommit(false);
            try {
                var permissoes = exigirEmTransacao(c, edicao ? AGENDA_EDITAR : AGENDA_CADASTRAR);
                boolean alterarNotas = permissoes.contains(SIGILOSO_ALTERAR);
                if (!alterarNotas && e.getObservacoes() != null && !e.getObservacoes().isBlank())
                    throw new br.edu.unespar.trabalho.service.AcessoNegadoException();
                // Pessoas compartilhadas serializam a verificação e a gravação de horários.
                try(PreparedStatement s=c.prepareStatement("SELECT cpf FROM Pessoa WHERE cpf IN (?,?) ORDER BY cpf FOR UPDATE")) {
                    s.setObject(1,e.getCpfAdolescente()); s.setObject(2,e.getCpfEquipe()); s.executeQuery().close();
                }
                if(edicao) {
                    try(PreparedStatement s=c.prepareStatement("SELECT hora_inicio,hora_fim FROM EventoAgenda WHERE id_evento=? FOR UPDATE")) {
                        s.setInt(1,e.getIdEvento());
                        try(ResultSet r=s.executeQuery()) {
                            if(!r.next()) throw new IllegalArgumentException("O compromisso não existe mais. Atualize a agenda.");
                            e.validar(r.getObject("hora_inicio",java.time.LocalTime.class),r.getObject("hora_fim",java.time.LocalTime.class));
                        }
                    }
                }
                if(e.getStatus()==EventoAgenda.Status.AGENDADO && (e.getCpfAdolescente()!=null || e.getCpfEquipe()!=null)) {
                    try(PreparedStatement s=c.prepareStatement("SELECT 1 FROM EventoAgenda WHERE status='AGENDADO' AND id_evento<>? "
                            + "AND data_evento=? AND hora_inicio<? AND hora_fim>? AND (cpf_adolescente=? OR cpf_equipe=?)")) {
                        s.setInt(1,edicao?e.getIdEvento():-1); s.setObject(2,e.getData());
                        s.setObject(3,e.getHoraFim()); s.setObject(4,e.getHoraInicio());
                        s.setObject(5,e.getCpfAdolescente()); s.setObject(6,e.getCpfEquipe());
                        try(ResultSet r=s.executeQuery()) { if(r.next()) throw new IllegalArgumentException("O adolescente ou técnico já tem um compromisso agendado nesse horário."); }
                    }
                }
                String sql=edicao ? "UPDATE EventoAgenda SET titulo=?,tipo=?,data_evento=?,hora_inicio=?,hora_fim=?,local_evento=?,observacoes=COALESCE(?,observacoes),status=?,cpf_adolescente=?,cpf_equipe=? WHERE id_evento=? RETURNING id_evento"
                        : "INSERT INTO EventoAgenda(titulo,tipo,data_evento,hora_inicio,hora_fim,local_evento,observacoes,status,cpf_adolescente,cpf_equipe) VALUES(?,?,?,?,?,?,?,?,?,?) RETURNING id_evento";
                try(PreparedStatement s=c.prepareStatement(sql)) {
                    s.setString(1,e.getTitulo().trim()); s.setString(2,e.getTipo().name()); s.setObject(3,e.getData());
                    s.setObject(4,e.getHoraInicio()); s.setObject(5,e.getHoraFim()); s.setString(6,e.getLocal()==null?"":e.getLocal().trim());
                    String notas = alterarNotas && e.getObservacoes() != null ? e.getObservacoes().trim() : null;
                    s.setString(7,!edicao && notas == null ? "" : notas); s.setString(8,e.getStatus().name());
                    s.setObject(9,e.getCpfAdolescente()); s.setObject(10,e.getCpfEquipe());
                    if(edicao) s.setInt(11,e.getIdEvento());
                    try(ResultSet r=s.executeQuery()) {
                        if(!r.next()) throw new IllegalArgumentException("O compromisso não existe mais. Atualize a agenda.");
                        e.setIdEvento(r.getInt(1));
                    }
                }
                c.commit(); return true;
            } catch(SQLException|RuntimeException ex) { c.rollback(); throw ex; }
        } catch(SQLException ex) { throw new IllegalStateException("Não foi possível salvar o compromisso. Confira a conexão e a configuração da agenda no banco.",ex); }
    }

    public List<EventoAgenda> listar(LocalDate inicio,LocalDate fim) {
        var permissoes = permissoesDaConsulta(AGENDA_CONSULTAR);
        List<EventoAgenda> eventos=new ArrayList<>();
        boolean dadosAdolescente = permissoes.contains(ADOLESCENTE_CONSULTAR);
        String notas = permissoes.contains(SIGILOSO_CONSULTAR) ? "e.observacoes" : "''::text AS observacoes";
        String adolescente = dadosAdolescente ? "e.cpf_adolescente,a.nome_completo AS nome_adolescente"
                : "NULL::bigint AS cpf_adolescente,NULL::text AS nome_adolescente";
        String sql="SELECT e.id_evento,e.titulo,e.tipo,e.status,e.data_evento,e.hora_inicio,e.hora_fim,e.local_evento,"
                + adolescente+",e.cpf_equipe,"+notas+",t.nome_completo AS nome_tecnico FROM EventoAgenda e "
                + (dadosAdolescente ? "LEFT JOIN Pessoa a ON a.cpf=e.cpf_adolescente " : "")
                + "LEFT JOIN Pessoa t ON t.cpf=e.cpf_equipe "
                + "WHERE data_evento BETWEEN ? AND ? ORDER BY data_evento,hora_inicio,id_evento";
        try(Connection c=ConnectionFactory.getConnection(); PreparedStatement s=c.prepareStatement(sql)) {
            s.setObject(1,inicio); s.setObject(2,fim);
            try(ResultSet r=s.executeQuery()) { while(r.next()) {
                EventoAgenda e=new EventoAgenda(); e.setIdEvento(r.getInt("id_evento")); e.setTitulo(r.getString("titulo"));
                e.setTipo(EventoAgenda.Tipo.valueOf(r.getString("tipo"))); e.setStatus(EventoAgenda.Status.valueOf(r.getString("status")));
                e.setData(r.getObject("data_evento",LocalDate.class)); e.setHoraInicio(r.getObject("hora_inicio",java.time.LocalTime.class));
                e.setHoraFim(r.getObject("hora_fim",java.time.LocalTime.class)); e.setLocal(r.getString("local_evento")); e.setObservacoes(r.getString("observacoes"));
                e.setCpfAdolescente((Long)r.getObject("cpf_adolescente")); e.setCpfEquipe((Long)r.getObject("cpf_equipe"));
                e.setNomeAdolescente(r.getString("nome_adolescente")); e.setNomeTecnico(r.getString("nome_tecnico")); eventos.add(e);
            } }
        } catch(SQLException ex) { throw new IllegalStateException("Não foi possível carregar a agenda. Confira a conexão e a configuração da agenda no banco.",ex); }
        return eventos;
    }

    public boolean excluir(int id) {
        exigir(AGENDA_EXCLUIR);

        try(Connection c=ConexaoEscrita.abrir(AGENDA_EXCLUIR);
            PreparedStatement s=c.prepareStatement("DELETE FROM EventoAgenda WHERE id_evento=?")) {
            s.setInt(1,id);
            boolean excluiu = s.executeUpdate() == 1;
            c.commit();
            return excluiu;
        } catch(SQLException ex) { throw new IllegalStateException("Não foi possível excluir o compromisso.",ex); }
    }
}
