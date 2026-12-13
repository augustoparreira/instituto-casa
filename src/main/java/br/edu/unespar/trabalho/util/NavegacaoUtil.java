package br.edu.unespar.trabalho.util;

import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import br.edu.unespar.trabalho.model.Operacao;
import br.edu.unespar.trabalho.model.EquipeTecnicaDTO;
import br.edu.unespar.trabalho.controller.DashboardController;
import br.edu.unespar.trabalho.service.AutorizacaoService;
import java.util.List;

public class NavegacaoUtil {

    private record TelaInicial(Operacao operacao, String fxml, String titulo) { }

    private static final List<TelaInicial> TELAS_INICIAIS = List.of(
            new TelaInicial(Operacao.PAINEL_CONSULTAR, "/View/Dashboard.fxml", "Painel de Controle"),
            new TelaInicial(Operacao.FREQUENCIA_CONSULTAR, "/View/FrequenciaView.fxml", "Frequência"),
            new TelaInicial(Operacao.ADOLESCENTE_CONSULTAR, "/View/AdolescentesView.fxml", "Adolescentes"),
            new TelaInicial(Operacao.AGENDA_CONSULTAR, "/View/AgendaView.fxml", "Agenda institucional"),
            new TelaInicial(Operacao.RELATORIO_CONSULTAR, "/View/RelatoriosView.fxml", "Relatórios"));

    public static void abrirTelaInicial(Stage janela, EquipeTecnicaDTO usuario) throws java.io.IOException {
        var permissoes = AutorizacaoService.permissoesDaConsulta(Operacao.SENHA_PROPRIA_ALTERAR);
        for (var tela : TELAS_INICIAIS) {
            if (!permissoes.contains(tela.operacao())) continue;
            exigirTela(tela.fxml());
            var carregador = new FXMLLoader(NavegacaoUtil.class.getResource(tela.fxml()));
            Parent raiz = carregador.load();
            if (carregador.getController() instanceof DashboardController painel) {
                painel.inicializarDados(usuario.getNomeCompleto(), usuario.getCargoFuncao());
            }
            trocarRaiz(janela, raiz, "Instituto C.A.S.A. - " + tela.titulo());
            return;
        }
        trocarRaiz(janela, SegurancaInterface.telaDaConta(janela), "Instituto C.A.S.A. - Minha conta");
    }

    public static void mudarTela(Event event, String fxmlPath, String titulo) {
        try {
            Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
            if ("/View/Login.fxml".equals(fxmlPath)) { encerrarSessao(stage); return; }
            exigirTela(fxmlPath);
            Parent root = FXMLLoader.load(NavegacaoUtil.class.getResource(fxmlPath));
            trocarRaiz(stage, root, "Instituto C.A.S.A. - " + titulo);
        } catch (Exception e) {
            new Alert(Alert.AlertType.WARNING, "Não foi possível abrir a tela. Confira sua sessão e permissão.").showAndWait();
        }
    }

    public static void exigirTela(String caminho) {
        Operacao op = switch(caminho) {
            case "/View/Dashboard.fxml" -> Operacao.PAINEL_CONSULTAR;
            case "/View/AdolescentesView.fxml" -> Operacao.ADOLESCENTE_CONSULTAR;
            case "/View/CadastroAdolescenteView.fxml", "/View/DetalhesAdolescenteView.fxml" -> Operacao.ADOLESCENTE_CONSULTAR;
            case "/View/AgendaView.fxml" -> Operacao.AGENDA_CONSULTAR;
            case "/View/FrequenciaView.fxml", "/View/RegistroFrequenciaView.fxml" -> Operacao.FREQUENCIA_CONSULTAR;
            case "/View/RelatoriosView.fxml" -> Operacao.RELATORIO_CONSULTAR;
            case "/View/EquipeTecnicaView.fxml" -> Operacao.USUARIO_GERENCIAR;
            default -> throw new br.edu.unespar.trabalho.service.AcessoNegadoException();
        };
        AutorizacaoService.exigir(op);
    }

    public static void encerrarSessao(Stage principal) {
        encerrarSessao(principal, false);
    }

    static void encerrarSessao(Stage principal, boolean haviaRascunho) {
        Sessao.limparSessao(); SegurancaInterface.marcarAutenticado(false);
        for(Window janela:List.copyOf(Window.getWindows())) if(janela!=principal) janela.hide();
        try {
            Parent raiz=FXMLLoader.load(NavegacaoUtil.class.getResource("/View/Login.fxml"));
            if (haviaRascunho && raiz.lookup("#mensagem-login") instanceof Label mensagem) {
                mensagem.setText("A sessão terminou. Havia alterações de Relatórios que não foram salvas e não puderam ser recuperadas.");
            }
            trocarRaiz(principal,raiz,"Instituto C.A.S.A. - Login");
        } catch(java.io.IOException e) { principal.close(); }
    }

    // Troca o conteúdo da janela SEM criar uma nova Scene (isso evita o encolhimento)
    public static void trocarRaiz(Stage stage, Parent root, String tituloCompleto) {
        Scene scene = stage.getScene();
        if (scene == null) {
            stage.setScene(new Scene(root));
        } else {
            scene.setRoot(root);
        }
        stage.setTitle(tituloCompleto);
        SegurancaInterface.observar(stage.getScene());
        SegurancaInterface.aplicar(root);
    }
}
