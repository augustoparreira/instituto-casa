package br.edu.unespar.trabalho;

import br.edu.unespar.trabalho.model.*;
import br.edu.unespar.trabalho.service.*;
import br.edu.unespar.trabalho.util.Sessao;
import br.edu.unespar.trabalho.dao.RelatorioAcompanhamentoDAO;
import br.edu.unespar.trabalho.dao.ResponsavelDAO;
import java.util.EnumSet;

/** Recusa sem sessão e matriz por perfil autenticado na suíte JDBC. Executar com -ea. */
public class VerificacaoAutorizacao {
    private static final EnumSet<Operacao> RETENCAO = EnumSet.of(Operacao.RETENCAO_DESLIGAR,
            Operacao.RETENCAO_CORRIGIR_DATA, Operacao.RETENCAO_REGISTRAR_RETORNO,
            Operacao.RETENCAO_CONSULTAR, Operacao.RETENCAO_HISTORICO_CONSULTAR);

    public static void main(String[] args) {
        Sessao.limparSessao();
        for (Operacao op : Operacao.values()) {
            assert !AutorizacaoService.pode(op) : op;
            rejeitar(() -> AutorizacaoService.exigir(op));
        }
        var responsaveis = new ResponsavelDAO();
        rejeitar(() -> responsaveis.podeEditarDadosPessoais(1L));
        rejeitar(() -> responsaveis.atualizar(new Responsavel(), 1L));
        rejeitar(() -> responsaveis.atualizarVinculo(new Responsavel(), 1L));
        var relatorios = new RelatorioAcompanhamentoDAO();
        rejeitar(relatorios::listar);
        rejeitar(() -> relatorios.salvar(new RelatorioAcompanhamento()));
        rejeitar(() -> relatorios.excluir(1));
        System.out.println("OK: " + Operacao.values().length + " operações negadas sem sessão.");
    }

    private static void rejeitar(Runnable acao) {
        try { acao.run(); }
        catch (AcessoNegadoException esperado) { return; }
        throw new AssertionError("Operação protegida permitida sem sessão.");
    }

    static void verificarPerfil(NivelAcesso perfil) {
        assert Sessao.getUsuarioLogado().getPerfil() == perfil;
        assert AutorizacaoService.pode(Operacao.FREQUENCIA_REGISTRAR);
        assert AutorizacaoService.pode(Operacao.USUARIO_GERENCIAR) == (perfil == NivelAcesso.ADMINISTRADOR);
        int quantidade = 0;
        for (Operacao op : Operacao.values()) {
            boolean permitido = switch (perfil) {
                case ADMINISTRADOR -> true;
                case EQUIPE_TECNICA -> op != Operacao.EQUIPE_CONSULTAR && op != Operacao.USUARIO_GERENCIAR
                        && !RETENCAO.contains(op);
                case EDUCADOR -> op == Operacao.FREQUENCIA_CONSULTAR || op == Operacao.FREQUENCIA_REGISTRAR
                        || op == Operacao.SENHA_PROPRIA_ALTERAR;
            };
            boolean efetiva = AutorizacaoService.pode(op);
            assert efetiva == permitido : perfil + " · " + op;
            if (efetiva) quantidade++;
            assert AutorizacaoService.pode(op, new ContextoAcesso(2L, 1, 1L, true))
                    == (permitido && perfil != NivelAcesso.EDUCADOR) : perfil + " · sigilo · " + op;
        }
        int esperada = switch (perfil) {
            case ADMINISTRADOR -> 53;
            case EQUIPE_TECNICA -> 46;
            case EDUCADOR -> 3;
        };
        assert quantidade == esperada : perfil + " · " + quantidade + " permissões";
        assert !AutorizacaoService.pode(null);
    }
}
