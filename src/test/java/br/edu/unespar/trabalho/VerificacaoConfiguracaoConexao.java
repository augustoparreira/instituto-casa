package br.edu.unespar.trabalho;

import br.edu.unespar.trabalho.dao.EquipeTecnicaDAO;
import br.edu.unespar.trabalho.model.NivelAcesso;
import br.edu.unespar.trabalho.util.ConfiguracaoConexao;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.Sessao;
import com.sun.nio.file.ExtendedOpenOption;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclFileAttributeView;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Ensaio Windows de JDBC, DPAPI e JavaFX com dados fictícios em diretórios reservados. */
public final class VerificacaoConfiguracaoConexao {
    private static final String BANCO = "casa_jdbc_teste";
    private static final String USUARIO = "casa_jdbc_teste";
    private static final String MARCADOR = "jdbc-ensaio";
    private static int verificacoes;

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && "--externa".equals(args[0])) {
            ConnectionFactory.prepararInicio();
            verifica(BANCO.equals(bancoAtual()), "CASA_DB_* abre a base fictícia");
            System.setProperty("casa.db.url", "invalida");
            falha("Não foi possível conectar", VerificacaoConfiguracaoConexao::bancoAtual);
            System.out.println("OK: " + verificacoes + " verificações externas.");
            return;
        }

        if (args.length == 1 && "--sem-dpapi".equals(args[0])) {
            falha("proteção do Windows está indisponível", ConnectionFactory::prepararInicio);
            System.out.println("OK: configuração protegida recusada sem a DLL válida.");
            return;
        }

        int porta = Integer.parseInt(args[0]);
        Path perfil = Path.of(System.getenv("LOCALAPPDATA"));
        Path arquivo = perfil.resolve("InstitutoCASA/conexao.dat");
        if (porta < 49152 || Files.exists(arquivo) || !Files.exists(perfil.resolve(MARCADOR))
                || ConnectionFactory.usaConfiguracaoExterna()) {
            throw new IllegalArgumentException("Use apenas um perfil descartável e o PostgreSQL fictício deste ensaio.");
        }
        char[] senha = System.getenv("CASA_JDBC_SENHA_ENSAIO").toCharArray();
        var dados = new ConfiguracaoConexao.Dados("localhost", porta, BANCO, USUARIO, "");
        try {
            var iniciou = new CountDownLatch(1);
            Platform.startup(() -> { Platform.setImplicitExit(false); iniciou.countDown(); });
            if (!iniciou.await(10, TimeUnit.SECONDS)) throw new AssertionError("Falha ao abrir JavaFX");
            try {
                testar(dados, senha, arquivo, Path.of(args[1]));
            } finally {
                Platform.exit();
            }
        } finally {
            Arrays.fill(senha, '\0');
        }
        System.out.println("OK: " + verificacoes + " verificações de configuração persistente.");
    }

    private static void testar(ConfiguracaoConexao.Dados dados, char[] senha, Path arquivo, Path certificado) throws Exception {
        falha("Configure a conexão", ConnectionFactory::prepararInicio);
        Stage configuracao = fx(() -> {
            Stage stage = new Stage();
            new Main().start(stage);
            return stage;
        });
        verifica(fx(() -> configuracao.getTitle().contains("Configurar conexão")), "primeira execução abre a configuração");
        fx(() -> {
            campo(configuracao, "#conexao-porta").setText(Integer.toString(dados.porta()));
            campo(configuracao, "#conexao-banco").setText(dados.banco());
            campo(configuracao, "#conexao-usuario").setText(dados.usuario());
            campo(configuracao, "#conexao-senha").setText(new String(senha));
            botao(configuracao, "#conexao-testar").fire();
            return null;
        });
        aguardarMensagem(configuracao, "Conexão e esquema verificados");
        verifica(!Files.exists(arquivo) && !Files.exists(arquivo.getParent()), "testar não grava configuração");
        fx(() -> { botao(configuracao, "#conexao-salvar").fire(); return null; });
        aguardarMensagem(configuracao, "Configuração salva");
        verifica(fx(() -> campo(configuracao, "#conexao-senha").getText().isEmpty()), "senha visual limpa após salvar");
        fx(() -> { configuracao.hide(); return null; });
        byte[] original = Files.readAllBytes(arquivo);
        for (String segredo : new String[]{"jdbc:postgresql", "localhost", USUARIO, new String(senha)}) {
            verifica(!new String(original, StandardCharsets.ISO_8859_1).contains(segredo)
                            && !new String(original, StandardCharsets.UTF_16BE).contains(segredo)
                            && !new String(original, StandardCharsets.UTF_16LE).contains(segredo),
                    "configuração cifrada sem trechos em texto puro");
        }
        var acl = Files.getFileAttributeView(arquivo, AclFileAttributeView.class).getAcl();
        verifica(acl.size() == 1, "DACL com uma única identidade");
        falha("Configure a conexão", VerificacaoConfiguracaoConexao::bancoAtual);
        ConnectionFactory.prepararInicio();
        verifica(BANCO.equals(bancoAtual()), "configuração persistente abre a base esperada");
        fx(() -> {
            Stage login = new Stage();
            new Main().start(login);
            verifica(login.getScene().lookup("#txtLogin") != null, "próxima abertura mostra login");
            login.hide();
            return null;
        });

        falha("recusou a autenticação", () -> ConfiguracaoConexao.testarESalvar(dados, "incorreta".toCharArray()));
        verifica(Arrays.equals(original, Files.readAllBytes(arquivo)), "senha inválida preserva a configuração anterior");
        var vazio = new ConfiguracaoConexao.Dados("localhost", dados.porta(), "casa_jdbc_vazio", USUARIO, "");
        falha("esquema esperado", () -> ConfiguracaoConexao.testar(vazio, senha));
        int indisponivel;
        try (var socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            indisponivel = socket.getLocalPort();
        }
        var semBanco = new ConfiguracaoConexao.Dados("localhost", indisponivel, BANCO, USUARIO, "");
        falha("o serviço está disponível", () -> ConfiguracaoConexao.testarESalvar(semBanco, senha));
        verifica(Arrays.equals(original, Files.readAllBytes(arquivo)), "indisponibilidade preserva a configuração anterior");
        if (Files.isRegularFile(certificado)) {
            var remoto = new ConfiguracaoConexao.Dados("127.1", dados.porta(), BANCO, USUARIO, certificado.toString());
            ConfiguracaoConexao.testar(remoto, senha);
            verifica(true, "TLS remoto simulado com certificado e hostname verificados");
            var diferente = new ConfiguracaoConexao.Dados("127.000.000.001", dados.porta(), BANCO, USUARIO, certificado.toString());
            falha("conexão TLS", () -> ConfiguracaoConexao.testar(diferente, senha));
            validarCertificadoPersistido(dados, senha, arquivo, certificado);
        }
        falha("sem parâmetros", () -> new ConfiguracaoConexao.Dados("localhost?sslmode=disable", dados.porta(), BANCO, USUARIO, ""));
        falha("nome do banco", () -> new ConfiguracaoConexao.Dados("localhost", dados.porta(), BANCO + "?sslmode=disable", USUARIO, ""));
        falha("autoridade certificadora", () -> ConfiguracaoConexao.testar(
                new ConfiguracaoConexao.Dados("servidor.exemplo", dados.porta(), BANCO, USUARIO, ""), senha));
        falha("unidade local", () -> ConfiguracaoConexao.testar(
                new ConfiguracaoConexao.Dados("servidor.exemplo", dados.porta(), BANCO, USUARIO,
                        "\\\\casa-inexistente\\share\\ca.pem"), senha));
        validarPapeisJdbc(dados);

        try (var bloqueio = FileChannel.open(arquivo, StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_DELETE)) {
            falha("arquivo anterior foi preservado", () -> ConfiguracaoConexao.testarESalvar(dados, senha));
        }
        verifica(Arrays.equals(original, Files.readAllBytes(arquivo)), "falha de substituição atômica preserva os bytes anteriores");

        Files.write(arquivo, new byte[]{1, 2, 3, 4, 5});
        falha("configuração local está inválida", ConnectionFactory::prepararInicio);
        verifica(BANCO.equals(bancoAtual()), "processo ativo mantém a configuração validada, inclusive se o disco mudar");
        Files.write(arquivo, original);
        ConfiguracaoConexao.testarESalvar(dados, senha);
        verifica(!Arrays.equals(original, Files.readAllBytes(arquivo)), "reconfiguração gera novo conteúdo protegido");
        ConnectionFactory.prepararInicio();
        verifica(BANCO.equals(bancoAtual()), "configuração atualizada continua válida na próxima inicialização");

        System.setProperty("casa.db.user", "externo-incompleto");
        try {
            falha("configuração externa está incompleta", VerificacaoConfiguracaoConexao::bancoAtual);
            falha("configuração externa", () -> ConfiguracaoConexao.testarESalvar(dados, senha));
        } finally {
            System.clearProperty("casa.db.user");
        }
        perfis();
    }

    private static void validarCertificadoPersistido(ConfiguracaoConexao.Dados local, char[] senha,
                                                    Path arquivo, Path original) throws Exception {
        byte[] configuracaoLocal = Files.readAllBytes(arquivo);
        Path pem = Files.createTempFile(arquivo.getParent(), "ca-ensaio-", ".pem");
        try {
            var remoto = new ConfiguracaoConexao.Dados("127.1", local.porta(), BANCO, USUARIO, pem.toString());
            Files.write(pem, new byte[64 * 1024 + 1]);
            falha("até 64 KB", () -> ConfiguracaoConexao.testar(remoto, senha));
            Files.copy(original, pem, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            ConfiguracaoConexao.testarESalvar(remoto, senha);
            byte[] configuracaoRemota = Files.readAllBytes(arquivo);

            Files.writeString(pem, "arquivo alterado fora do aplicativo");
            ConnectionFactory.prepararInicio();
            verifica(conexaoTls(), "o PEM alterado não modifica a conexão TLS salva");
            falha("certificado X.509 válido", () -> ConfiguracaoConexao.testarESalvar(remoto, senha));
            verifica(Arrays.equals(configuracaoRemota, Files.readAllBytes(arquivo)), "falha de importação preserva configuração TLS");
            Files.delete(pem);
            ConnectionFactory.prepararInicio();
            verifica(conexaoTls(), "o PEM removido não modifica a conexão TLS salva");
        } finally {
            Files.deleteIfExists(pem);
            Files.write(arquivo, configuracaoLocal);
            ConnectionFactory.prepararInicio();
        }
    }

    private static boolean conexaoTls() throws Exception {
        try (var conexao = ConnectionFactory.getConnection();
             var resultado = conexao.createStatement().executeQuery(
                     "SELECT ssl FROM pg_catalog.pg_stat_ssl WHERE pid = pg_catalog.pg_backend_pid()")) {
            return resultado.next() && resultado.getBoolean(1);
        }
    }

    private static void validarPapeisJdbc(ConfiguracaoConexao.Dados dados) throws Exception {
        String senhaEnsaio = System.getenv("CASA_JDBC_SENHA_PAPEIS_ENSAIO");
        if (senhaEnsaio == null) return;
        char[] senha = senhaEnsaio.toCharArray();
        try {
            var leitura = new ConfiguracaoConexao.Dados("localhost", dados.porta(), BANCO, "casa_jdbc_leitura", "");
            falha("permissão de inclusão em pessoa", () -> ConfiguracaoConexao.testar(leitura, senha));
            var menor = new ConfiguracaoConexao.Dados("localhost", dados.porta(), BANCO, "casa_jdbc_minimo", "");
            ConfiguracaoConexao.testar(menor, senha);
            verifica(true, "a conta de aplicação sem privilégios administrativos foi aprovada");
        } finally {
            Arrays.fill(senha, '\0');
        }
    }

    private static void perfis() throws Exception {
        var dao = new EquipeTecnicaDAO();
        String prefixo = "ensaio-jdbc-";
        var perfis = NivelAcesso.values();
        var admin = VerificacaoContas.conta(91444400001L, prefixo + NivelAcesso.ADMINISTRADOR.name().toLowerCase(java.util.Locale.ROOT), NivelAcesso.ADMINISTRADOR);
        if (Sessao.entrar(admin.getLogin(), VerificacaoContas.SENHA) == null) {
            verifica(dao.criarPrimeiroAdministrador(admin), "criação de administrador fictício");
            Sessao.entrar(admin.getLogin(), VerificacaoContas.SENHA);
            for (var perfil : perfis) {
                if (perfil == NivelAcesso.ADMINISTRADOR) continue;
                String login = prefixo + perfil.name().toLowerCase(java.util.Locale.ROOT);
                verifica(dao.inserir(VerificacaoContas.conta(91444400005L + perfil.ordinal(), login, perfil)),
                        "criação do perfil fictício");
            }
        }
         Sessao.limparSessao();
        for (var perfil : perfis) {
            verifica(Sessao.entrar(prefixo + perfil.name().toLowerCase(java.util.Locale.ROOT), VerificacaoContas.SENHA).getPerfil() == perfil,
                    "autenticação e verificação de perfil com JDBC persistido");
            Sessao.limparSessao();
        }
    }

    private static String bancoAtual() throws Exception {
        try (var conexao = ConnectionFactory.getConnection();
             var resultado = conexao.createStatement().executeQuery("SELECT current_database()")) {
            resultado.next();
            return resultado.getString(1);
        }
    }

    private static TextField campo(Stage stage, String seletor) {
        return (TextField) stage.getScene().lookup(seletor);
    }

    private static Button botao(Stage stage, String seletor) {
        return (Button) stage.getScene().lookup(seletor);
    }

    private static void aguardarMensagem(Stage stage, String mensagem) throws Exception {
        String exibida = "";
        for (int i = 0; i < 150; i++) {
            exibida = fx(() -> ((Label) stage.getScene().lookup("#conexao-mensagem")).getText());
            if (exibida.startsWith(mensagem)) {
                verifica(true, mensagem);
                return;
            }
            if (!exibida.endsWith("…")) break;
            Thread.sleep(60);
        }
        throw new AssertionError("Mensagem esperada: " + mensagem + ". Mensagem exibida: " + exibida);
    }

    private static <T> T fx(Callable<T> acao) throws Exception {
        var tarefa = new FutureTask<>(acao);
        Platform.runLater(tarefa);
        return tarefa.get(10, TimeUnit.SECONDS);
    }

    private static void falha(String mensagem, Acao acao) throws Exception {
        try {
            acao.executar();
        } catch (ConfiguracaoConexao.Falha e) {
            verifica(e.getMessage().contains(mensagem), "diagnóstico " + mensagem + ", recebido " + e.getMessage());
            return;
        }
        throw new AssertionError("A operação deveria falhar: " + mensagem);
    }

    private static void verifica(boolean condicao, String nome) {
        if (!condicao) throw new AssertionError(nome);
        verificacoes++;
    }

    @FunctionalInterface private interface Acao { void executar() throws Exception; }
}
