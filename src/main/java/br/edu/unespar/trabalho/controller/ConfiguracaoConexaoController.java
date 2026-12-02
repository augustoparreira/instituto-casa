package br.edu.unespar.trabalho.controller;

import br.edu.unespar.trabalho.util.ConfiguracaoConexao;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.Arrays;

/** Formulário técnico independente da autenticação dos usuários do Instituto. */
public final class ConfiguracaoConexaoController {
    private final Stage janela;
    private final TextField servidor = campo("localhost");
    private final TextField porta = campo("5432");
    private final TextField banco = campo("");
    private final TextField usuario = campo("");
    private final PasswordField senha = new PasswordField();
    private final TextField certificado = campo("");
    private final Button testar = new Button("Testar conexão");
    private final Button salvar = new Button("Salvar configuração");
    private final Button fechar = new Button("Fechar");
    private final ProgressIndicator progresso = new ProgressIndicator();
    private final Label mensagem = new Label();

    private ConfiguracaoConexaoController(Stage janela) {
        this.janela = janela;
    }

    public static void abrir(Stage proprietaria, boolean inicio, String motivo) {
        Stage janela = inicio ? proprietaria : new Stage();
        if (!inicio) {
            janela.initOwner(proprietaria);
            janela.initModality(Modality.WINDOW_MODAL);
        }
        var controller = new ConfiguracaoConexaoController(janela);
        janela.setTitle("Instituto C.A.S.A. · Configurar conexão");
        janela.setScene(new Scene(controller.montar(motivo), 890, 730));
        janela.setMinWidth(555);
        janela.setMinHeight(420);
        janela.setOnHidden(evento -> controller.senha.clear());
        janela.show();
    }

    private Parent montar(String motivo) {
        var logo = new ImageView(new Image(getClass().getResource("/View/logo-casa.jpeg").toExternalForm()));
        logo.setFitWidth(76);
        logo.setFitHeight(76);
        logo.setPreserveRatio(true);
        var marca = rotulo("INSTITUTO C.A.S.A.", "text-logo");
        var faixa = new HBox(19, logo, marca);
        faixa.setAlignment(Pos.CENTER_LEFT);
        faixa.setPadding(new Insets(16, 32, 16, 32));
        faixa.getStyleClass().add("left-pane");

        senha.getStyleClass().add("input-field");
        senha.setId("conexao-senha");
        senha.setPromptText("Senha da conta PostgreSQL");
        servidor.setId("conexao-servidor");
        porta.setId("conexao-porta");
        banco.setId("conexao-banco");
        usuario.setId("conexao-usuario");
        certificado.setId("conexao-certificado");
        certificado.setEditable(false);
        certificado.setPromptText("Selecione o arquivo da autoridade certificadora");
        banco.setPromptText("Nome do banco");
        usuario.setPromptText("Conta PostgreSQL");
        porta.setPrefColumnCount(6);
        var linhaServidor = new HBox(16, secao("SERVIDOR", servidor), secao("PORTA", porta));
        HBox.setHgrow(linhaServidor.getChildren().getFirst(), Priority.ALWAYS);

        Button escolher = new Button("Selecionar");
        escolher.setOnAction(evento -> {
            var arquivos = new FileChooser();
            arquivos.setTitle("Selecionar certificado da autoridade certificadora");
            var escolhido = arquivos.showOpenDialog(janela);
            if (escolhido != null) certificado.setText(escolhido.getAbsolutePath());
        });
        var linhaCertificado = new HBox(10, certificado, escolher);
        linhaCertificado.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(certificado, Priority.ALWAYS);
        var blocoCertificado = secao("CERTIFICADO TLS DO SERVIDOR REMOTO", linhaCertificado);
        blocoCertificado.visibleProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> !ConfiguracaoConexao.servidorLocal(servidor.getText()), servidor.textProperty()));
        blocoCertificado.managedProperty().bind(blocoCertificado.visibleProperty());

        mensagem.setId("conexao-mensagem");
        mensagem.setWrapText(true);
        mensagem.setText(motivo);
        progresso.setPrefSize(20, 20);
        progresso.setMaxSize(20, 20);
        progresso.setVisible(false);
        progresso.managedProperty().bind(progresso.visibleProperty());
        testar.setId("conexao-testar");
        salvar.setId("conexao-salvar");
        salvar.getStyleClass().add("btn-login");
        testar.setOnAction(evento -> executar(false));
        salvar.setOnAction(evento -> executar(true));
        fechar.setOnAction(evento -> janela.hide());

        var identidade = rotulo("Configuração técnica", "text-title-right");
        var explicacao = rotulo("Use a conta do PostgreSQL. O login institucional será solicitado ao abrir o sistema.",
                "text-subtitle-right");
        var campos = new VBox(13, linhaServidor, secao("BANCO DE DADOS", banco), secao("USUÁRIO POSTGRESQL", usuario),
                secao("SENHA POSTGRESQL", senha), blocoCertificado);
        var acoes = new HBox(12, salvar, testar, fechar, progresso);
        acoes.setAlignment(Pos.CENTER_LEFT);
        var formulario = new VBox(14, identidade, explicacao, campos, acoes, mensagem);
        formulario.setPadding(new Insets(22, 32, 25, 32));
        formulario.getStyleClass().add("right-pane");
        var rolagem = new ScrollPane(formulario);
        rolagem.setFitToWidth(true);
        rolagem.setPannable(true);
        VBox.setVgrow(rolagem, Priority.ALWAYS);
        var raiz = new VBox(faixa, rolagem);
        raiz.getStylesheets().add(getClass().getResource("/View/login-style.css").toExternalForm());
        campos.disableProperty().bind(progresso.visibleProperty().or(salvar.disableProperty().and(testar.disableProperty())));
        janela.setOnCloseRequest(evento -> {
            if (progresso.isVisible()) evento.consume();
        });
        return raiz;
    }

    private void executar(boolean gravar) {
        ConfiguracaoConexao.Dados dados;
        try {
            dados = new ConfiguracaoConexao.Dados(servidor.getText(), Integer.parseInt(porta.getText().strip()),
                    banco.getText(), usuario.getText(), certificado.getText());
        } catch (NumberFormatException e) {
            mensagem.setText("Informe uma porta entre 1 e 65535.");
            return;
        } catch (ConfiguracaoConexao.Falha e) {
            mensagem.setText(e.getMessage());
            return;
        }
        char[] segredo = senha.getText().toCharArray();
        Task<Void> tarefa = new Task<>() {
            @Override protected Void call() {
                try {
                    if (gravar) ConfiguracaoConexao.testarESalvar(dados, segredo);
                    else ConfiguracaoConexao.testar(dados, segredo);
                    return null;
                } finally {
                    Arrays.fill(segredo, '\0');
                }
            }
        };
        processando(true);
        mensagem.setText(gravar ? "Verificando e protegendo a configuração…" : "Testando a conexão…");
        tarefa.setOnSucceeded(evento -> {
            processando(false);
            if (gravar) {
                senha.clear();
                mensagem.setText("Configuração salva. Feche o aplicativo e abra o executável novamente para usar a conexão.");
                salvar.setDisable(true);
                testar.setDisable(true);
                fechar.setText("Fechar para reabrir");
                fechar.setOnAction(fecharEvento -> {
                    janela.hide();
                    if (janela.getOwner() != null) janela.getOwner().hide();
                });
            } else {
                mensagem.setText("Conexão e esquema verificados. Selecione Salvar configuração para aplicar na próxima abertura.");
            }
        });
        tarefa.setOnFailed(evento -> {
            processando(false);
            Throwable falha = tarefa.getException();
            mensagem.setText(falha instanceof ConfiguracaoConexao.Falha ? falha.getMessage()
                    : "Não foi possível concluir a configuração. Procure o responsável técnico.");
        });
        Thread.startVirtualThread(tarefa);
    }

    private void processando(boolean ocupado) {
        progresso.setVisible(ocupado);
        testar.setDisable(ocupado);
        salvar.setDisable(ocupado);
        fechar.setDisable(ocupado);
    }

    private static TextField campo(String valor) {
        var campo = new TextField(valor);
        campo.getStyleClass().add("input-field");
        return campo;
    }

    private static VBox secao(String titulo, javafx.scene.Node campo) {
        var nome = rotulo(titulo, "label-form");
        nome.setLabelFor(campo);
        return new VBox(4, nome, campo);
    }

    private static Label rotulo(String texto, String estilo) {
        var rotulo = new Label(texto);
        rotulo.getStyleClass().add(estilo);
        rotulo.setWrapText(true);
        return rotulo;
    }
}
