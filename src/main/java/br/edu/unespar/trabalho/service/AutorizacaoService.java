package br.edu.unespar.trabalho.service;

import br.edu.unespar.trabalho.model.*;
import br.edu.unespar.trabalho.util.Sessao;
import javafx.application.Platform;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.EnumSet;

/** Política central aprovada como decisão de projeto. Permissões indefinidas permanecem negadas. */
public final class AutorizacaoService {
    private AutorizacaoService() { }

    private static final long INTERVALO_INTERFACE_NANOS = 250_000_000L;
    private static EquipeTecnicaDTO usuarioValidadoNaInterface;
    private static long instanteValidacao;

    public static boolean pode(Operacao operacao) {
        return pode(operacao, null);
    }

    public static boolean pode(Operacao operacao, ContextoAcesso contexto) {
        EquipeTecnicaDTO usuario = Sessao.getUsuarioLogado();
        if (operacao == null || usuario == null || usuario.getPerfil() == null || !sessaoValida(usuario)) return false;
        return permitido(usuario, operacao, contexto);
    }

    private static boolean permitido(EquipeTecnicaDTO usuario, Operacao operacao, ContextoAcesso contexto) {
        return usuario.getPermissoes().contains(operacao)
                && (usuario.getPerfil() != NivelAcesso.EDUCADOR || contexto == null || !contexto.sigiloso());
    }

    public static void exigir(Operacao operacao) { exigir(operacao, null); }

    public static void exigir(Operacao operacao, ContextoAcesso contexto) {
        EquipeTecnicaDTO usuario = Sessao.getUsuarioLogado();
        if (operacao == null || usuario == null || usuario.getPerfil() == null
                || !Sessao.validarContaAtual() || Sessao.getUsuarioLogado()!=usuario
                || !permitido(usuario, operacao, contexto))
            throw new AcessoNegadoException();
        if (Platform.isFxApplicationThread()) {
            usuarioValidadoNaInterface = usuario;
            instanteValidacao = System.nanoTime();
        }
    }

    /** Valida a conta uma vez para uma consulta que usa várias projeções. */
    public static EnumSet<Operacao> permissoesDaConsulta(Operacao... obrigatorias) {
        EquipeTecnicaDTO usuario = Sessao.getUsuarioLogado();
        if (usuario==null || usuario.getPerfil()==null || !Sessao.validarContaAtual()
                || Sessao.getUsuarioLogado()!=usuario) throw new AcessoNegadoException();
        return permissoesObrigatorias(usuario, obrigatorias);
    }

    /**
     * Serializa a gravação com a atualização da versão da conta. O DAO deve
     * chamar depois de iniciar a transação e antes de bloquear os dados de negócio.
     */
    public static EnumSet<Operacao> exigirEmTransacao(Connection conexao, Operacao... obrigatorias) throws SQLException {
        var usuario = Sessao.getUsuarioLogado();
        if (conexao.getAutoCommit() || usuario == null || usuario.getPerfil() == null)
            throw new AcessoNegadoException();
        var permissoes = permissoesObrigatorias(usuario, obrigatorias);
        try (var comando = conexao.prepareStatement("""
                SELECT cpf_equipe FROM EquipeTecnica
                WHERE cpf_equipe=? AND ativo AND versao_sessao=? AND nivel_acesso=? AND senha_formato='PBKDF2'
                FOR SHARE
                """)) {
            comando.setLong(1, usuario.getCpfEquipe());
            comando.setLong(2, usuario.getVersaoSessao());
            comando.setString(3, usuario.getPerfil().getCodigo());
            try (var resultado = comando.executeQuery()) {
                if (!resultado.next() || Sessao.getUsuarioLogado() != usuario) throw new AcessoNegadoException();
            }
        }
        return permissoes;
    }

    private static EnumSet<Operacao> permissoesObrigatorias(EquipeTecnicaDTO usuario, Operacao... obrigatorias) {
        var permissoes = EnumSet.noneOf(Operacao.class);
        permissoes.addAll(usuario.getPermissoes());
        for (Operacao operacao : obrigatorias) {
            if (!permissoes.contains(operacao)) throw new AcessoNegadoException();
        }
        return permissoes;
    }

    private static boolean sessaoValida(EquipeTecnicaDTO usuario) {
        boolean interfaceJavaFx = Platform.isFxApplicationThread();
        long agora = System.nanoTime();
        if (interfaceJavaFx && usuario == usuarioValidadoNaInterface
                && agora - instanteValidacao < INTERVALO_INTERFACE_NANOS) return true;
        boolean valida = Sessao.validarContaAtual() && Sessao.getUsuarioLogado()==usuario;
        if (interfaceJavaFx && valida) {
            usuarioValidadoNaInterface = usuario;
            instanteValidacao = agora;
        }
        return valida;
    }
}
