package br.edu.unespar.trabalho.controller;

import br.edu.unespar.trabalho.model.EquipeTecnicaDTO;
import br.edu.unespar.trabalho.util.ConfiguracaoConexao;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.NavegacaoUtil;
import br.edu.unespar.trabalho.util.Sessao;
import br.edu.unespar.trabalho.util.Senhas;
import br.edu.unespar.trabalho.util.ValidacaoFormulario;
import br.edu.unespar.trabalho.util.CampoSenha;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Valida as credenciais de acesso, inicia a sessão e abre o painel principal.
 */
public class LoginController {

    @FXML private TextField txtLogin;
    @FXML private VBox areaSenha;
    @FXML private Button btnEntrar;
    private final CampoSenha campoSenha = new CampoSenha("senha", Senhas.MAXIMO_AUTENTICACAO);

    @FXML
    public void initialize() {
        ValidacaoFormulario.limitarTexto(txtLogin,100,"Login");
        campoSenha.estilizarLogin();
        areaSenha.getChildren().add(campoSenha);
    }

    @FXML
    public void fazerLogin(ActionEvent event) {
        String usuario = txtLogin.getText();
        String senha = campoSenha.getTexto();
        campoSenha.ocultar();

        if (usuario == null || usuario.trim().isEmpty() || senha.trim().isEmpty()) {
            mostrarAlerta(Alert.AlertType.WARNING, "Campos Inválidos", "Por favor, preencha o login e a senha.");
            return;
        }

        try {

            EquipeTecnicaDTO usuarioLogado = Sessao.entrar(usuario, senha);

            if (usuarioLogado != null) {

                Stage stage = (Stage) btnEntrar.getScene().getWindow();
                NavegacaoUtil.abrirTelaInicial(stage, usuarioLogado);
                br.edu.unespar.trabalho.util.SegurancaInterface.marcarAutenticado(true);
            } else {
                mostrarAlerta(Alert.AlertType.ERROR, "Acesso Negado", "Usuário ou senha incorretos.");
            }

        } catch (ConfiguracaoConexao.Falha e) {
            Sessao.limparSessao();
            mostrarAlerta(Alert.AlertType.ERROR, "Conexão PostgreSQL", e.getMessage());
        } catch (Exception e) {
            Sessao.limparSessao();
            mostrarAlerta(Alert.AlertType.ERROR, "Falha ao entrar", "Não foi possível iniciar o acesso. Confira a conexão, a migração de segurança e a configuração da conta.");
        } finally {
            campoSenha.limpar();
        }
    }

    @FXML
    private void configurarConexao() {
        campoSenha.limpar();
        if (ConnectionFactory.usaConfiguracaoExterna()) {
            mostrarAlerta(Alert.AlertType.INFORMATION, "Configuração externa ativa",
                    "Esta execução usa a configuração externa de desenvolvimento ou teste. Para configurar pela interface, abra o executável sem essas definições.");
            return;
        }
        ConfiguracaoConexaoController.abrir((Stage) btnEntrar.getScene().getWindow(), false, "");
    }

    private void mostrarAlerta(Alert.AlertType tipo, String titulo, String mensagem) {
        Alert alert = new Alert(tipo);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensagem);
        alert.showAndWait();
    }
}
