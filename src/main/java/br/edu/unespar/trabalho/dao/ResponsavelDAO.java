package br.edu.unespar.trabalho.dao;

import static br.edu.unespar.trabalho.service.AutorizacaoService.*;
import static br.edu.unespar.trabalho.model.Operacao.*;
import br.edu.unespar.trabalho.model.Responsavel;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.ValidacaoFormulario;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Persiste responsáveis e gerencia seus vínculos e parentescos com os adolescentes por JDBC.
 */
public class ResponsavelDAO {

    public boolean inserir(Responsavel r,long cpf) {
        return salvar(r,cpf,false,false); }
    public boolean atualizar(Responsavel r,long cpf) {
        return salvar(r,cpf,true,false); }

    public boolean atualizarVinculo(Responsavel r,long cpf) {
        return salvar(r,cpf,true,true);
    }

    private boolean salvar(Responsavel r,long cpf,boolean edicao,boolean apenasVinculo) {
        exigir(FAMILIA_ALTERAR);

        var originais = r.getDadosOriginais();
        var enviados = r.dadosPessoais();
        long cpfResponsavel = enviados.cpf();
        String parentesco = r.getParentesco();
        boolean contatoPrincipal = r.isContatoPrincipal();
        if (cpfResponsavel == cpf || cpfResponsavel <= 0 || enviados.nome() == null
                || enviados.nome().isBlank() || enviados.nascimento() == null)
            throw new IllegalArgumentException("Confira os dados do responsável.");
        if (edicao && (originais == null ? !apenasVinculo : originais.cpf() != enviados.cpf()))
            throw new IllegalArgumentException("Recarregue o perfil para editar o responsável.");
        boolean alterouPessoa = originais != null && !originais.equals(enviados);
        if (edicao && apenasVinculo && alterouPessoa) throw new AcessoNegadoException();
        ValidacaoFormulario.texto(parentesco,80,"Parentesco",true);
        try(Connection c=ConnectionFactory.getConnection()) {
            if (edicao) c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
            try {
                exigirEmTransacao(c, FAMILIA_ALTERAR);
                try(PreparedStatement s=c.prepareStatement("SELECT cpf_adolescente FROM Adolescente WHERE cpf_adolescente=? FOR UPDATE")) {
                    s.setLong(1,cpf); try(ResultSet rs=s.executeQuery()) { if(!rs.next()) throw new IllegalArgumentException("Adolescente não encontrado."); }
                }
                if(edicao) {
                    try(PreparedStatement s=c.prepareStatement("SELECT 1 FROM Responsabiliza WHERE cpf_adolescente=? AND cpf_responsavel=? FOR UPDATE")) {
                        s.setLong(1,cpf); s.setLong(2,cpfResponsavel);
                        try(ResultSet rs=s.executeQuery()) {
                            if(!rs.next()) throw new IllegalArgumentException("O vínculo do responsável foi removido. Recarregue o perfil antes de editar.");
                        }
                    }
                }
                if (edicao) {
                    if (!apenasVinculo && alterouPessoa) {
                        if (!podeEditarDadosPessoais(c, cpfResponsavel)) throw new AcessoNegadoException();
                        if (!originais.equals(lerPessoaBloqueada(c, cpfResponsavel)))
                            throw new IllegalArgumentException(
                                    "Os dados pessoais do responsável mudaram. Recarregue o perfil antes de tentar novamente.");
                        try (PreparedStatement s=c.prepareStatement("UPDATE Pessoa SET nome_completo=?,data_nascimento=?,contato=?,email=? WHERE cpf=?")) {
                            preencherPessoa(s,enviados,ContatoPessoaDAO.validar(c,cpfResponsavel,enviados.contato(),true,false));
                            s.executeUpdate();
                        }
                    } else {
                        if (!enviados.equals(lerPessoaBloqueada(c, cpfResponsavel))) throw new AcessoNegadoException();
                    }
                } else if (!bloquearResponsavelReutilizavel(c,cpfResponsavel)) {
                    String contato = ContatoPessoaDAO.validar(c,cpfResponsavel,enviados.contato(),false,false);
                    int inseridas;
                    try (PreparedStatement s=c.prepareStatement("INSERT INTO Pessoa(nome_completo,data_nascimento,contato,email,cpf) VALUES(?,?,?,?,?) ON CONFLICT(cpf) DO NOTHING")) {
                        preencherPessoa(s,enviados,contato);
                        inseridas=s.executeUpdate();
                    }
                    if (inseridas==0 && !bloquearResponsavelReutilizavel(c,cpfResponsavel))
                        throw new IllegalArgumentException("CPF já utilizado em outro tipo de cadastro.");
                }
                try(PreparedStatement s=c.prepareStatement("INSERT INTO Responsavel(cpf_responsavel,parentesco,contato_principal) VALUES(?,?,?) ON CONFLICT(cpf_responsavel) DO NOTHING")) {
                    s.setLong(1,cpfResponsavel); s.setString(2,parentesco); s.setBoolean(3,contatoPrincipal); s.executeUpdate();
                }
                if(contatoPrincipal) try(PreparedStatement s=c.prepareStatement("UPDATE Responsabiliza SET principal=false WHERE cpf_adolescente=?")) { s.setLong(1,cpf); s.executeUpdate(); }
                try(PreparedStatement s=c.prepareStatement("INSERT INTO Responsabiliza(cpf_adolescente,cpf_responsavel,parentesco_vinculo,principal) VALUES(?,?,?,?) ON CONFLICT(cpf_responsavel,cpf_adolescente) DO UPDATE SET parentesco_vinculo=excluded.parentesco_vinculo,principal=excluded.principal")) {
                    s.setLong(1,cpf); s.setLong(2,cpfResponsavel); s.setString(3,parentesco); s.setBoolean(4,contatoPrincipal); s.executeUpdate();
                }
                c.commit(); return true;
            } catch(SQLException|RuntimeException e) { c.rollback(); throw e; }
        } catch(SQLException e) { throw new IllegalStateException("Não foi possível salvar o responsável.",e); }
    }
    private static final String REUTILIZAVEL = "EXISTS (SELECT 1 FROM Responsavel WHERE cpf_responsavel=p.cpf) "
            + "AND NOT EXISTS (SELECT 1 FROM Adolescente WHERE cpf_adolescente=p.cpf) "
            + "AND NOT EXISTS (SELECT 1 FROM EquipeTecnica WHERE cpf_equipe=p.cpf)";

    private void preencherPessoa(PreparedStatement s,Responsavel.DadosPessoais r,String contato) throws SQLException {
        ValidacaoFormulario.texto(r.nome(),80,"Nome",true);
        ValidacaoFormulario.texto(r.email(),90,"E-mail",false);
        ValidacaoFormulario.texto(contato,30,"Telefone",false);
        s.setString(1,r.nome());
        s.setObject(2,r.nascimento());
        s.setString(3,contato);
        s.setString(4,r.email());
        s.setLong(5,r.cpf());
    }

    boolean bloquearResponsavelReutilizavel(Connection c,long cpf) throws SQLException {
        try (PreparedStatement s=c.prepareStatement("SELECT cpf FROM Pessoa WHERE cpf=? FOR UPDATE")) {
            s.setLong(1,cpf);
            try (ResultSet r=s.executeQuery()) { if (!r.next()) return false; }
        }
        try (PreparedStatement s=c.prepareStatement("SELECT "+REUTILIZAVEL+" FROM Pessoa p WHERE cpf=?")) {
            s.setLong(1,cpf);
            try (ResultSet r=s.executeQuery()) { return r.next() && r.getBoolean(1); }
        }
    }

    private boolean podeEditarDadosPessoais(Connection c,long cpf) throws SQLException {
        boolean compartilhada = pode(FAMILIA_PESSOA_COMPARTILHADA_ALTERAR);
        // A permissão familiar, isoladamente, não libera Pessoa de uma conta ou adolescente.
        if (compartilhada && pode(USUARIO_GERENCIAR)) return true;
        if (!bloquearResponsavelReutilizavel(c,cpf)) return false;
        if (compartilhada) return true;
        try (PreparedStatement s=c.prepareStatement("SELECT count(*)=1 FROM Responsabiliza WHERE cpf_responsavel=?")) {
            s.setLong(1,cpf);
            try (ResultSet r=s.executeQuery()) { return r.next() && r.getBoolean(1); }
        }
    }

    private Responsavel.DadosPessoais lerPessoaBloqueada(Connection c, long cpf) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "SELECT nome_completo,data_nascimento,contato,email FROM Pessoa WHERE cpf=? FOR UPDATE")) {
            s.setLong(1, cpf);
            try (ResultSet atual = s.executeQuery()) {
                return atual.next() ? lerPessoa(atual, cpf) : null;
            }
        }
    }

    private Responsavel.DadosPessoais lerPessoa(ResultSet linha, long cpf) throws SQLException {
        return new Responsavel.DadosPessoais(cpf, linha.getString("nome_completo"),
                linha.getObject("data_nascimento", LocalDate.class), linha.getString("contato"), linha.getString("email"));
    }

    public boolean podeEditarDadosPessoais(long cpf) {
        exigir(FAMILIA_ALTERAR);
        try (Connection c=ConnectionFactory.getConnection()) {
            c.setAutoCommit(false);
            try { return podeEditarDadosPessoais(c,cpf); }
            finally { c.rollback(); }
        } catch (SQLException e) { throw new IllegalStateException("Não foi possível verificar os vínculos do responsável.",e); }
    }

    public Responsavel buscarPessoa(long cpf) {
        exigir(FAMILIA_CONSULTAR);

        try(Connection c=ConnectionFactory.getConnection(); PreparedStatement s=c.prepareStatement("SELECT p.cpf,p.nome_completo,p.data_nascimento,p.contato,p.email,"+REUTILIZAVEL+" AS reutilizavel FROM Pessoa p WHERE cpf=?")) {
            s.setLong(1,cpf); try(ResultSet rs=s.executeQuery()) {
                if(!rs.next()) return null;
                if (!rs.getBoolean("reutilizavel")) throw new IllegalArgumentException("CPF já utilizado em outro tipo de cadastro.");
                Responsavel r=new Responsavel(); r.setCpf(cpf); r.setNomeCompleto(rs.getString("nome_completo")); r.setDataNascimento(rs.getDate("data_nascimento").toLocalDate());
                r.setContato(rs.getString("contato")); r.setEmail(rs.getString("email")); return r;
            }
        } catch(SQLException e) { throw new IllegalStateException("Não foi possível consultar o CPF.",e); }
    }
    public boolean desvincular(long cpfAdolescente,long cpfResponsavel) {
        exigir(FAMILIA_REMOVER);

        try(Connection c=ConexaoEscrita.abrir(FAMILIA_REMOVER); PreparedStatement s=c.prepareStatement("DELETE FROM Responsabiliza WHERE cpf_adolescente=? AND cpf_responsavel=?")) {
            s.setLong(1,cpfAdolescente); s.setLong(2,cpfResponsavel); boolean gravado = s.executeUpdate()==1;
            c.commit();
            return gravado;
        } catch(SQLException e) { throw new IllegalStateException("Não foi possível remover o vínculo.",e); }
    }

    public List<Responsavel> listarResponsaveis(long cpfAdolescente) {
        exigir(FAMILIA_CONSULTAR);

        List<Responsavel> lista = new ArrayList<>();

        String sql = "SELECT p.cpf, p.nome_completo, p.data_nascimento, p.contato, p.email, " +
                "COALESCE(v.parentesco_vinculo,r.parentesco) AS parentesco, COALESCE(v.principal,r.contato_principal,false) AS contato_principal " +
                "FROM Pessoa p " +
                "INNER JOIN Responsavel r ON p.cpf = r.cpf_responsavel " +
                "INNER JOIN Responsabiliza v ON r.cpf_responsavel = v.cpf_responsavel " +
                "WHERE v.cpf_adolescente = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setLong(1, cpfAdolescente);

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    Responsavel resp = new Responsavel(lerPessoa(rs, rs.getLong("cpf")));

                    resp.setParentesco(rs.getString("parentesco"));
                    resp.setContatoPrincipal(rs.getBoolean("contato_principal"));

                    lista.add(resp);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar os responsáveis.", e);
        }

        return lista;
    }
}
