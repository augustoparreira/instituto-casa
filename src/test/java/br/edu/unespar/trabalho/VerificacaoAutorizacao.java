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
        var permissoes = AutorizacaoService.permissoesDaConsulta();
        int quantidade = 0;
        for (Operacao op : Operacao.values()) {
            boolean permitido = switch (perfil) {
                case ADMINISTRADOR -> true;
                case EQUIPE_TECNICA -> op != Operacao.EQUIPE_CONSULTAR && op != Operacao.USUARIO_GERENCIAR
                        && op != Operacao.PERMISSAO_INDIVIDUAL_GERENCIAR
                        && !RETENCAO.contains(op);
                case EDUCADOR -> switch (op) {
                    case FREQUENCIA_CONSULTAR, FREQUENCIA_REGISTRAR, FREQUENCIA_EDITAR, FREQUENCIA_MEDIDA_VINCULAR,
                         HORAS_PSC_CONSULTAR, HORAS_PSC_REGISTRAR, SENHA_PROPRIA_ALTERAR -> true;
                    default -> false;
                };
            };
            boolean efetiva = permissoes.contains(op);
            assert efetiva == permitido : perfil + " · " + op;
            if (efetiva) quantidade++;
        }
        assert AutorizacaoService.pode(Operacao.FREQUENCIA_REGISTRAR, new ContextoAcesso(2L, 1, 1L, true))
                == (perfil != NivelAcesso.EDUCADOR) : perfil + " · sigilo";
        int esperada = switch (perfil) {
            case ADMINISTRADOR -> 56;
            case EQUIPE_TECNICA -> 48;
            case EDUCADOR -> 7;
        };
        assert quantidade == esperada : perfil + " · " + quantidade + " permissões";
        assert !AutorizacaoService.pode(null);
    }
}
