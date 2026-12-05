package br.edu.unespar.trabalho.util;

import br.edu.unespar.trabalho.model.Operacao;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.service.AutorizacaoService;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

final class BackupInterface {
    private static final List<String> ARQUIVOS = List.of("backup-manual.ps1", "backup-postgresql.ps1",
            "backup-comum/Execucao.ps1",
            "backup-comum/Criptografia.ps1", "backup-comum/ArmazenamentoLocal.ps1");
    private static boolean executando;

    private enum Acao {
        Local("Fazer backup local"),
        LocalExterno("Fazer backup local e externo"),
        RepetirExterno("Repetir cópia externa");

        private final String rotulo;
        Acao(String rotulo) { this.rotulo = rotulo; }
        @Override public String toString() { return rotulo; }
    }

    private BackupInterface() {}

    static void abrir(Window principal) {
        if (!AutorizacaoService.pode(Operacao.USUARIO_GERENCIAR)) return;
        var dialogo = new Dialog<Void>();
        dialogo.initOwner(principal);
        dialogo.setTitle("Backup manual");
        var acao = new ComboBox<Acao>();
        acao.getItems().addAll(Acao.values());
        acao.getSelectionModel().selectFirst();
        var ajuda = new Label("O backup usa o cofre e a mídia aprovados na configuração técnica. "
                + "A repetição usa a última cópia local verificada, que pode ser anterior à tentativa mais recente.");
        ajuda.setWrapText(true);
        var resultado = new TextArea();
        resultado.setEditable(false);
        resultado.setWrapText(true);
        resultado.setPrefRowCount(6);
        var conteudo = new VBox(10, new Label("Operação de backup"), acao, ajuda, resultado);
        conteudo.setPrefWidth(470);
        dialogo.getDialogPane().setContent(conteudo);
        var iniciar = new ButtonType("Executar", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(iniciar, ButtonType.CLOSE);
        var botao = (Button) dialogo.getDialogPane().lookupButton(iniciar);
        botao.addEventFilter(ActionEvent.ACTION, evento -> {
            evento.consume();
            if (executando) {
                resultado.setText("Já há um backup em andamento.");
                return;
            }
            if (acao.getValue() == Acao.RepetirExterno) {
                var confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                        "Transferir a última cópia local registrada e verificada?", ButtonType.OK, ButtonType.CANCEL);
                confirmar.initOwner(dialogo.getDialogPane().getScene().getWindow());
                if (confirmar.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
            }
            var sessao = Sessao.getUsuarioLogado();
            var escolhida = acao.getValue();
            executando = true;
            botao.setDisable(true);
            resultado.setText("Executando o backup. Aguarde a confirmação.");
            var tarefa = new Task<String>() {
                @Override protected String call() throws IOException, InterruptedException {
                    AutorizacaoService.exigir(Operacao.USUARIO_GERENCIAR);
                    if (sessao != Sessao.getUsuarioLogado()) throw new AcessoNegadoException();
                    return executar(escolhida);
                }
            };
            tarefa.setOnSucceeded(e -> {
                executando = false;
                botao.setDisable(false);
                resultado.setText(tarefa.getValue());
            });
            tarefa.setOnFailed(e -> {
                executando = false;
                botao.setDisable(false);
                resultado.setText(tarefa.getException() instanceof AcessoNegadoException
                        ? "Sessão sem autorização para executar o backup."
                        : "Não foi possível iniciar o backup. Confira o PowerShell 7 e a configuração técnica.");
            });
            Thread.startVirtualThread(tarefa);
        });
        dialogo.showAndWait();
    }

    private static String executar(Acao acao) throws IOException, InterruptedException {
        Path pasta = Files.createTempDirectory("casa-backup-interface-");
        try {
            for (String arquivo : ARQUIVOS) {
                Path destino = pasta.resolve(arquivo);
                Files.createDirectories(destino.getParent());
                try (var origem = BackupInterface.class.getResourceAsStream("/backup/" + arquivo)) {
                    if (origem == null) throw new IOException("Script indisponível");
                    Files.copy(origem, destino);
                }
            }
            var comando = new ProcessBuilder("pwsh.exe", "-NoLogo", "-NoProfile", "-NonInteractive",
                    "-Command", "[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false); "
                    + "& $env:CASA_INTERFACE_BACKUP_SCRIPT -Acao $env:CASA_INTERFACE_BACKUP_ACAO; exit $LASTEXITCODE")
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            comando.environment().put("CASA_INTERFACE_BACKUP_SCRIPT", pasta.resolve("backup-manual.ps1").toString());
            comando.environment().put("CASA_INTERFACE_BACKUP_ACAO", acao.name());
            Process processo = comando.start();
            String saida;
            try (var leitura = processo.getInputStream()) {
                saida = new String(leitura.readAllBytes(), StandardCharsets.UTF_8).strip();
            }
            int codigo = processo.waitFor();
            return saida.isEmpty() ? "O backup terminou sem confirmação. Código: " + codigo : saida;
        } finally {
            for (String arquivo : ARQUIVOS) Files.deleteIfExists(pasta.resolve(arquivo));
            Files.deleteIfExists(pasta.resolve("backup-comum"));
            Files.deleteIfExists(pasta);
        }
    }
}
