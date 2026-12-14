package br.edu.unespar.trabalho;

import br.edu.unespar.trabalho.controller.RegistroFrequenciaController;
import br.edu.unespar.trabalho.dao.AdolescenteDAO;
import br.edu.unespar.trabalho.dao.EquipeTecnicaDAO;
import br.edu.unespar.trabalho.dao.FrequenciaDAO;
import br.edu.unespar.trabalho.dao.MedidaSocioeducativaDAO;
import br.edu.unespar.trabalho.model.Adolescente;
import br.edu.unespar.trabalho.model.Frequencia;
import br.edu.unespar.trabalho.model.NivelAcesso;
import br.edu.unespar.trabalho.model.StatusAdolescente;
import br.edu.unespar.trabalho.model.StatusPresenca;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.util.ConfiguracaoConexao;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.Sessao;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.stage.Window;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static br.edu.unespar.trabalho.VerificacaoContas.SENHA;
import static br.edu.unespar.trabalho.VerificacaoContas.conta;
import static br.edu.unespar.trabalho.VerificacaoContas.entrar;
import static br.edu.unespar.trabalho.model.Operacao.*;

/** Ensaio dirigido na base fictícia casa_etapa21_teste, preparada após restaurar a Etapa 1. */
public final class VerificacaoCorrecoesEtapa21 {
    private static final long CPF = 90055550001L;
    private static final long EDUCADOR = 90055550003L;
    private static final LocalDate DIA = LocalDate.of(2025, 1, 10);
    private static final FrequenciaDAO FREQUENCIAS = new FrequenciaDAO();
    private static final EquipeTecnicaDAO CONTAS = new EquipeTecnicaDAO();
    private static final String ADMIN = "admin-etapa21";
    private static final String EDU = "educador-etapa21";
    private static int verificacoes;

    public static void main(String[] args) throws Exception {
        testarConexaoRestrita();
        verifica(CONTAS.criarPrimeiroAdministrador(conta(90055550002L, ADMIN, NivelAcesso.ADMINISTRADOR)),
                "criação do administrador na base restaurada");
        entrar(ADMIN, SENHA);
        var educador = conta(EDUCADOR, EDU, NivelAcesso.EDUCADOR);
        educador.setIdentificadorProfissional("000FIC");
        educador.setCargoFuncao("Educador Social");
        CONTAS.inserir(educador, Map.of(FREQUENCIA_EXCLUIR, true));
        var tecnica = conta(90055550004L, "tecnica-etapa21", NivelAcesso.EQUIPE_TECNICA);
        CONTAS.inserir(tecnica, Map.of(SIGILOSO_ALTERAR, false));
        var profissional = CONTAS.buscarPorCpf(EDUCADOR);
        profissional.setNomeCompleto("Educador fictício editado");
        CONTAS.atualizar(profissional);
        var relido = CONTAS.buscarPorCpf(EDUCADOR);
        verifica("000FIC".equals(relido.getIdentificadorProfissional())
                        && "Educador Social".equals(relido.getCargoFuncao())
                        && Boolean.TRUE.equals(relido.getPermissoesIndividuais().get(FREQUENCIA_EXCLUIR)),
                "edição de cadastro preserva identificador, cargo e personalização");
        verificarFormulario();
        testarConcorrencia();
        testarHistoricoMedida();
        testarViradaERegraLA();
        Sessao.limparSessao();
        System.out.println("OK: " + verificacoes + " verificações dirigidas da Etapa 2.1.");
    }

    private static void testarConexaoRestrita() throws Exception {
        int porta;
        String banco, usuario;
        try (var c = ConnectionFactory.getConnection(); var s = c.createStatement(); var r = s.executeQuery("""
                SELECT current_database(), current_user, inet_server_port(),
                    inet_server_addr() = '127.0.0.1'::inet AND NOT rolsuper AND NOT rolcreatedb AND NOT rolcreaterole
                FROM pg_roles WHERE rolname = current_user
                """)) {
            r.next();
            if (!"casa_etapa21_teste".equals(r.getString(1)) || !r.getBoolean(4))
                throw new IllegalArgumentException("Use apenas o banco restaurado de testes com a conta JDBC restrita.");
            banco = r.getString(1);
            usuario = r.getString(2);
            porta = r.getInt(3);
        }
        char[] senha = System.getenv("CASA_DB_PASSWORD").toCharArray();
        try {
            ConfiguracaoConexao.testar(new ConfiguracaoConexao.Dados("127.0.0.1", porta, banco, usuario, ""), senha);
            verifica(true, "ContratoEsquemaJdbc aceita a conta restrita e a migração da Etapa 2.1");
        } finally {
            Arrays.fill(senha, '\0');
        }
    }

    private static void verificarFormulario() throws Exception {
        entrar(EDU, SENHA);
        verifica(lido(DIA).getHorasCumpridas() == 2, "lançamento de PSC da Etapa 1 restaurado com 2h");
        var teste = new FutureTask<Void>(() -> {
            var fxml = new FXMLLoader(VerificacaoCorrecoesEtapa21.class.getResource("/View/RegistroFrequenciaView.fxml"));
            Parent raiz = fxml.load();
            new Scene(raiz);
            raiz.applyCss();
            raiz.layout();
            var controller = (RegistroFrequenciaController) fxml.getController();
            var lista = (ListView<?>) fxml.getNamespace().get("listaRegistros");
            var data = (DatePicker) fxml.getNamespace().get("dpDataCorrecao");
            var dia = (DatePicker) fxml.getNamespace().get("dpData");
            var horas = (TextField) fxml.getNamespace().get("txtHoras");
            var mensagem = (Label) fxml.getNamespace().get("lblMensagem");
            controller.carregar(CPF, DIA, () -> {});
            lista.getSelectionModel().select(0);
            data.setValue(DIA.plusDays(1));
            verifica("2".equals(horas.getText()), "recarga da mesma PSC conserva as horas mostradas");
            controller.salvar();
            verifica(lido(DIA.plusDays(1)).getHorasCumpridas() == 2, "alterar só a data mantém horas no PostgreSQL");
            controller.carregar(CPF, DIA.plusDays(1), () -> {});
            lista.getSelectionModel().select(0);
            var atividade = (ComboBox<?>) fxml.getNamespace().get("cmbAtividade");
            atividade.getSelectionModel().select(1);
            controller.salvar();
            verifica(lido(DIA.plusDays(1)).getIdAtividade() == 2 && lido(DIA.plusDays(1)).getHorasCumpridas() == 2,
                    "alterar só a atividade mantém horas e vínculo");
            lista.getSelectionModel().select(0);
            data.setValue(DIA.minusDays(20));
            controller.salvar();
            verifica(mensagem.getText().contains("medida anterior não abrange") && lido(DIA.plusDays(1)).getHorasCumpridas() == 2,
                    "data fora da vigência exige decisão sobre o vínculo");
            controller.semMedida();
            Platform.runLater(() -> Window.getWindows().stream()
                    .filter(Window::isShowing)
                    .map(janela -> janela.getScene().getRoot())
                    .filter(DialogPane.class::isInstance).map(DialogPane.class::cast)
                    .filter(painel -> painel.lookupButton(ButtonType.NO) != null)
                    .findFirst().ifPresent(painel -> ((Button) painel.lookupButton(ButtonType.NO)).fire()));
            controller.salvar();
            controller.novo();
            verifica(lido(DIA.plusDays(1)).getHorasCumpridas() == 2 && lido(DIA.plusDays(1)).getIdMedida() == 1,
                    "cancelar a remoção do vínculo mantém data, medida e horas");
            return null;
        });
        Platform.startup(() -> {});
        try {
            Platform.runLater(teste);
            teste.get(35, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
    }

    private static void testarConcorrencia() throws Exception {
        LocalDate dia = DIA.plusDays(1);
        var antigo = lido(dia);
        var atual = lido(dia);
        atual.setHorasCumpridas(3);
        FREQUENCIAS.atualizar(atual);
        conflito(() -> FREQUENCIAS.atualizar(antigo, alteracao(dia.plusDays(1), 0), false));
        conflito(() -> FREQUENCIAS.atualizar(antigo, alteracao(null, 1), false));
        conflito(() -> FREQUENCIAS.excluir(antigo));
        verifica(lido(dia).getHorasCumpridas() == 3, "as recusas conservam as horas da primeira correção");
        FREQUENCIAS.atualizar(lido(dia), alteracao(dia.plusDays(1), 0), false);
        var deslocado = lido(dia.plusDays(1));
        verifica(deslocado.getHorasCumpridas() == 3, "recarregar permite uma correção válida");
        var duplicado = lancamento(dia.plusDays(2), 1, 23);
        FREQUENCIAS.registrar(duplicado);
        rejeitar(IllegalArgumentException.class, () -> FREQUENCIAS.atualizar(deslocado,
                alteracao(dia.plusDays(2), 1), false));
        rejeitar(IllegalArgumentException.class, () -> FREQUENCIAS.atualizar(deslocado,
                alteracao(dia.plusDays(2), 2), false));
        verifica(lido(dia.plusDays(1)).getHorasCumpridas() == 3 && lido(dia.plusDays(2)).getHorasCumpridas() == 23,
                "limite diário e destino ocupado preservam os lançamentos");
        var colisoes = alteracao(dia.plusDays(2), 1);
        colisoes.setHorasCumpridas(1);
        rejeitar(IllegalArgumentException.class, () -> FREQUENCIAS.atualizar(deslocado, colisoes, false));
        var falta = alteracao(null, 0);
        falta.setStatusPresenca(StatusPresenca.FALTA_JUSTIFICADA);
        falta.setObservacoes("justificativa fictícia inicial");
        FREQUENCIAS.atualizar(deslocado, falta, false);
        var oculto = lido(dia.plusDays(1));
        verifica(oculto.getObservacoes() == null && oculto.getHorasContabilizadas() == 0,
                "presença convertida em falta tem zero horas e justificativa oculta");
        entrar(ADMIN, SENHA);
        var nota = lido(dia.plusDays(1));
        nota.setObservacoes("justificativa fictícia corrigida");
        FREQUENCIAS.atualizar(nota);
        entrar(EDU, SENHA);
        conflito(() -> FREQUENCIAS.atualizar(oculto, alteracao(null, 1), false));
        var antesDeExcluir = lido(dia.plusDays(1));
        FREQUENCIAS.excluir(antesDeExcluir);
        conflito(() -> FREQUENCIAS.atualizar(antesDeExcluir, alteracao(null, 1), false));
        verifica(new MedidaSocioeducativaDAO().consultarHorasDaMedida(1, dia.plusDays(2)) == 23,
                "saldo PSC reflete somente as presenças vigentes");
    }

    private static void testarHistoricoMedida() throws Exception {
        entrar("tecnica-etapa21", SENHA);
        var dao = new MedidaSocioeducativaDAO();
        var medida = dao.listarPorAdolescente(CPF).stream().filter(m -> m.isPSC()).findFirst().orElseThrow();
        verifica("histórico fictício".equals(medida.getHistoricoInfracional()), "histórico visível com acesso de leitura");
        medida.setDuracaoHoras(61);
        verifica(dao.atualizar(medida), "duração pode ser salva mesmo com histórico inalterado no objeto");
        medida.setHistoricoInfracional("tentativa de edição");
        rejeitar(AcessoNegadoException.class, () -> dao.atualizar(medida));
        medida.setHistoricoInfracional("");
        rejeitar(AcessoNegadoException.class, () -> dao.atualizar(medida));
        var relida = dao.listarPorAdolescente(CPF).stream().filter(m -> m.isPSC()).findFirst().orElseThrow();
        verifica(relida.getDuracaoHoras() == 61 && "histórico fictício".equals(relida.getHistoricoInfracional()),
                "alteração e limpeza proibidas conservam o histórico");
        entrar(ADMIN, SENHA);
        relida.setHistoricoInfracional("");
        verifica(dao.atualizar(relida) && dao.listarPorAdolescente(CPF).stream().filter(m -> m.isPSC())
                .findFirst().orElseThrow().getHistoricoInfracional().isEmpty(), "Administrador pode limpar explicitamente");
    }

    private static void testarViradaERegraLA() throws Exception {
        entrar(EDU, SENHA);
        var janeiro = lancamento(LocalDate.of(2025, 1, 31), 1, 0);
        janeiro.setStatusPresenca(StatusPresenca.FALTA_INJUSTIFICADA);
        var fevereiro = lancamento(LocalDate.of(2025, 2, 15), 1, 0);
        fevereiro.setStatusPresenca(StatusPresenca.FALTA_INJUSTIFICADA);
        FREQUENCIAS.registrar(janeiro);
        FREQUENCIAS.registrar(fevereiro);
        entrar(ADMIN, SENHA);
        Adolescente adolescente = new AdolescenteDAO().buscarPorCpf(CPF);
        verifica(adolescente.getStatus() == StatusAdolescente.EM_DESCUMPRIMENTO, "faltas de 15 dias na virada");
        entrar(EDU, SENHA);
        FREQUENCIAS.atualizar(fevereiro, alteracao(fevereiro.getDataPresenca().plusDays(1), 0), false);
        var la = lancamento(LocalDate.of(2025, 3, 1), 1, 1);
        la.setIdMedida(2);
        rejeitar(IllegalArgumentException.class, () -> FREQUENCIAS.registrar(la));
        la.setHorasCumpridas(0);
        verifica(FREQUENCIAS.registrar(la), "LA admite presença e não computa horas de PSC");
        entrar(ADMIN, SENHA);
        verifica(new AdolescenteDAO().buscarPorCpf(CPF).getStatus() == StatusAdolescente.ATIVO,
                "corrigir para 16 dias recompõe a situação");
    }

    private static Frequencia lido(LocalDate dia) {
        return FREQUENCIAS.listar(CPF, dia, dia).getFirst();
    }

    private static Frequencia lancamento(LocalDate dia, int atividade, int horas) {
        var f = alteracao(dia, atividade);
        f.setIdMedida(1);
        f.setStatusPresenca(StatusPresenca.PRESENTE);
        f.setHorasCumpridas(horas);
        return f;
    }

    private static Frequencia alteracao(LocalDate dia, int atividade) {
        var f = new Frequencia();
        f.setCpfAdolescente(CPF);
        f.setDataPresenca(dia);
        f.setIdAtividade(atividade);
        return f;
    }

    private static void conflito(Runnable acao) {
        var erro = rejeitar(IllegalArgumentException.class, acao);
        verifica(erro.getMessage().contains("Recarregue") && !erro.getMessage().contains("justificativa fictícia"),
                "conflito recusado com orientação para recarregar e sem conteúdo protegido");
    }

    private static RuntimeException rejeitar(Class<? extends RuntimeException> tipo, Runnable acao) {
        try { acao.run(); }
        catch (RuntimeException erro) {
            if (!tipo.isInstance(erro)) throw erro;
            return erro;
        }
        throw new AssertionError("A operação deveria ser recusada: " + tipo.getSimpleName());
    }

    private static void verifica(boolean condicao, String nome) {
        if (!condicao) throw new AssertionError(nome);
        verificacoes++;
        System.out.println("OK: " + nome);
    }
}
