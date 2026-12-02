package br.edu.unespar.trabalho;

import br.edu.unespar.trabalho.controller.ConfiguracaoConexaoController;
import br.edu.unespar.trabalho.util.ConfiguracaoConexao;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

public class Main extends Application {

    @Override
    public void start(Stage primaryStage) {
        try {
            try {
                ConnectionFactory.prepararInicio();
            } catch (ConfiguracaoConexao.Falha e) {
                ConfiguracaoConexaoController.abrir(primaryStage, true, e.getMessage());
                return;
            }

            Parent root = FXMLLoader.load(getClass().getResource("/View/Login.fxml"));

            primaryStage.setTitle("Instituto C.A.S.A. - Sistema de Gestão");
            primaryStage.setScene(new Scene(root));

            // Configura a janela para iniciar maximizada em tela cheia
            primaryStage.setMaximized(true);
            primaryStage.show();
            br.edu.unespar.trabalho.util.SegurancaInterface.iniciarMonitor(primaryStage);

        } catch (Exception e) {
            System.err.println("Falha ao abrir a interface (" + e.getClass().getSimpleName() + ").");
            var alerta = new Alert(Alert.AlertType.ERROR);
            alerta.setTitle("Instituto C.A.S.A.");
            alerta.setHeaderText("Não foi possível abrir o aplicativo.");
            alerta.setContentText("Confira se a pasta da distribuição está completa e procure o responsável técnico.");
            alerta.showAndWait();
            Platform.exit();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
