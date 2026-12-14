package br.edu.unespar.trabalho;

import br.edu.unespar.trabalho.dao.EquipeTecnicaDAO;
import br.edu.unespar.trabalho.model.EquipeTecnica;
import br.edu.unespar.trabalho.model.NivelAcesso;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.util.ConfiguracaoConexao;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.Sessao;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static br.edu.unespar.trabalho.VerificacaoContas.SENHA;
import static br.edu.unespar.trabalho.VerificacaoContas.conta;
import static br.edu.unespar.trabalho.VerificacaoContas.entrar;

public final class VerificacaoCadastroProfissional {
    private static final String MIGRACAO = "sql/identificador_profissional.sql";
    private static final String ADMIN = "cadastro-admin";
    private static final String TECNICA = "cadastro-tecnica";
    private static final String EDUCADOR = "cadastro-educador";
    private static final long CPF_TECNICA = 91555555552L;
    private static final long CPF_EDUCADOR = 91555555553L;
    private static int verificacoes;

    public static void main(String[] args) throws Exception {
        var dao = new EquipeTecnicaDAO();
        prepararBanco();
        entrar(ADMIN, SENHA);
        var legado = dao.listar().getFirst();
        verifica(legado.getIdentificadorProfissional() == null && ADMIN.equals(legado.getLogin()),
                "a conta legada mantém seus dados e não recebe identificador");
        var tecnica = conta(CPF_TECNICA, TECNICA, NivelAcesso.EQUIPE_TECNICA);
        tecnica.setCargoFuncao("Educador Social");
        tecnica.setIdentificadorProfissional("000731");
        verifica(dao.inserir(tecnica), "cadastro com identificador numérico e zeros à esquerda");
        var educador = conta(CPF_EDUCADOR, EDUCADOR, NivelAcesso.EDUCADOR);
        verifica(dao.inserir(educador), "cadastro sem identificador");
        verifica(new EquipeTecnicaDAO().buscarPorCpf(CPF_EDUCADOR).getIdentificadorProfissional() == null,
                "ausência do identificador persistida como nulo");
        var reaberto = new EquipeTecnicaDAO().buscarPorCpf(CPF_TECNICA);
        verifica("000731".equals(reaberto.getIdentificadorProfissional()),
                "identificador numérico reaberto como texto, sem perda de zeros");
        verifica("Educador Social".equals(reaberto.getCargoFuncao())
                        && reaberto.getNivelAcesso() == NivelAcesso.EQUIPE_TECNICA,
                "profissão Educador Social e perfil Equipe Técnica persistem independentemente");
        reaberto.setIdentificadorProfissional("  000Ab7  ");
        reaberto.setSenha(null);
        verifica(dao.atualizar(reaberto), "edição de identificador");
        var profissionalEditado = new EquipeTecnicaDAO().buscarPorCpf(CPF_TECNICA);
        verifica("000Ab7".equals(profissionalEditado.getIdentificadorProfissional()),
                "reabertura preserva letras, caixa e zeros");
        educador.setIdentificadorProfissional("000Ab7");
        educador.setSenha(null);
        verifica(dao.atualizar(educador), "identificador igual pode ser informado em outro cadastro");
        educador.setIdentificadorProfissional(" ");
        verifica(dao.atualizar(educador)
                        && dao.buscarPorCpf(CPF_EDUCADOR).getIdentificadorProfissional() == null,
                "o identificador pode voltar a ficar vazio");
        executarSql(MIGRACAO);
        verifica("000Ab7".equals(dao.buscarPorCpf(CPF_TECNICA).getIdentificadorProfissional()),
                "reaplicar a migração preserva identificadores já gravados");
        for (var perfil : NivelAcesso.values()) {
            entrar(switch (perfil) {
                case ADMINISTRADOR -> ADMIN;
                case EQUIPE_TECNICA -> TECNICA;
                case EDUCADOR -> EDUCADOR;
            }, SENHA);
            VerificacaoAutorizacao.verificarPerfil(perfil);
            if (perfil != NivelAcesso.ADMINISTRADOR) {
                negar(dao::listar);
                negar(() -> dao.atualizar(profissionalEditado));
            }
        }
        Sessao.limparSessao();
        negar(dao::listar);
        negar(() -> dao.inserir(tecnica));
        if (List.of(args).contains("--interface")) testarInterface();
        VerificacaoPermissoesIndividuais.executar();
        Sessao.limparSessao();
        System.out.println("OK: " + verificacoes + " verificações de cadastro profissional e matriz dos três perfis.");
    }

    private static void prepararBanco() throws Exception {
        try (var c = ConnectionFactory.getConnection(); var s = c.createStatement(); var r = s.executeQuery("""
                SELECT current_database() = 'casa_cadastro_profissional_teste'
                    AND inet_server_addr() = '127.0.0.1'::inet
                    AND current_schema() = 'public'
                    AND NOT EXISTS (SELECT FROM pg_tables WHERE schemaname = 'public')
                """)) {
            r.next();
            if (!r.getBoolean(1)) throw new IllegalArgumentException("Use uma base descartável vazia de loopback para o teste.");
        }
        executarSql("src/test/resources/schema_original.sql");
        executarSql("sql/ajustes_cadastro_frequencia.sql");
        executarSql("sql/agenda.sql");
        executarSql("sql/relatorios_acompanhamento.sql");
        executarSql("sql/usuarios_seguranca.sql");
        executarSql("sql/desligamento_institucional.sql");
        executarSql("sql/permissoes_individuais.sql");
        executarSql("sql/controle_versao_frequencia.sql");
        try (var c = ConnectionFactory.getConnection(); var s = c.createStatement()) {
            s.execute("""
                INSERT INTO Pessoa(cpf,nome_completo,data_nascimento)
                    VALUES(91555555551,'Administrador fictício legado','1990-01-01')
                """);
            try (var p = c.prepareStatement("""
                    INSERT INTO EquipeTecnica(cpf_equipe,login,senha,cargo_funcao,nivel_acesso,senha_formato)
                    VALUES(91555555551,?,?,'Administrador','ADMINISTRADOR','PBKDF2')
                    """)) {
                p.setString(1, ADMIN);
                p.setString(2, br.edu.unespar.trabalho.util.Senhas.gerarHash(SENHA));
                p.executeUpdate();
            }
        }
        testarContratoJdbc();
    }

    private static void testarContratoJdbc() throws Exception {
        String papel = "cadastro_jdbc_" + UUID.randomUUID().toString().replace("-", "");
        char[] senha = UUID.randomUUID().toString().toCharArray();
        try (var c = ConnectionFactory.getConnection(); var s = c.createStatement()) {
            int porta;
            try (var r = s.executeQuery("SELECT inet_server_port()")) {
                r.next();
                porta = r.getInt(1);
            }
            var dados = new ConfiguracaoConexao.Dados("127.0.0.1", porta, c.getCatalog(), papel, "");
            s.execute("CREATE ROLE " + papel + " LOGIN PASSWORD " + s.enquoteLiteral(new String(senha)));
            String colunas = "cpf_equipe,login,senha,cargo_funcao,nivel_acesso,ativo,versao_sessao,senha_formato";
            s.execute("""
                    GRANT USAGE ON SCHEMA public TO %1$s;
                    GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO %1$s;
                    REVOKE SELECT, INSERT, UPDATE ON EquipeTecnica FROM %1$s;
                    GRANT SELECT (%2$s), INSERT (%2$s), UPDATE (%2$s) ON EquipeTecnica TO %1$s;
                    """.formatted(papel, colunas));
            rejeitarConexao(dados, senha, "esquema esperado", "coluna ainda ausente");
            executarSql(MIGRACAO);
            s.execute("ALTER TABLE EquipeTecnica ALTER COLUMN identificador_profissional TYPE integer USING NULL::integer");
            rejeitarConexao(dados, senha, "tipo text ou varchar sem limite", "tipo incompatível");
            s.execute("ALTER TABLE EquipeTecnica ALTER COLUMN identificador_profissional TYPE text");
            s.execute("""
                    GRANT SELECT (identificador_profissional), INSERT (identificador_profissional),
                        UPDATE (identificador_profissional) ON EquipeTecnica TO %s
                    """.formatted(papel));
            for (var privilegio : Map.of("SELECT", "leitura", "INSERT", "inclusão", "UPDATE", "edição").entrySet()) {
                String concessao = privilegio.getKey() + " (identificador_profissional) ON EquipeTecnica";
                s.execute("REVOKE " + concessao + " FROM " + papel);
                rejeitarConexao(dados, senha, "permissão de " + privilegio.getValue(), "sem " + privilegio.getKey());
                s.execute("GRANT " + concessao + " TO " + papel);
            }
            ConfiguracaoConexao.testar(dados, senha);
            verifica(true, "conexão aceita com a migração e os três privilégios de coluna");
        } finally {
            Arrays.fill(senha, '\0');
        }
    }

    private static void rejeitarConexao(ConfiguracaoConexao.Dados dados, char[] senha, String mensagem, String cenario) {
        try {
            ConfiguracaoConexao.testar(dados, senha);
        } catch (ConfiguracaoConexao.Falha falha) {
            String diagnostico = falha.getMessage();
            verifica(diagnostico.contains(mensagem)
                            && diagnostico.contains("equipetecnica.identificador_profissional")
                            && !diagnostico.contains(dados.usuario()) && !diagnostico.contains(new String(senha)),
                    "teste de conexão recusa " + cenario + " com diagnóstico sem credenciais");
            return;
        }
        throw new AssertionError("Teste de conexão aceitou cenário incompatível: " + cenario);
    }

    private static void testarInterface() throws Exception {
        Platform.startup(() -> Platform.setImplicitExit(false));
        var teste = new FutureTask<Void>(() -> {
            entrar(ADMIN, SENHA);
            var equipe = new FXMLLoader(VerificacaoCadastroProfissional.class.getResource("/View/EquipeTecnicaView.fxml"));
            equipe.load();
            var lista = (ListView<?>) equipe.getNamespace().get("listMembros");
            var pesquisa = (TextField) equipe.getNamespace().get("txtPesquisa");
            verifica(lista.getItems().size() == 3, "tela consulta profissionais existentes e novos");
            pesquisa.setText("000ab7");
            ((br.edu.unespar.trabalho.controller.EquipeTecnicaController) equipe.getController()).filtrarMembros();
            verifica(lista.getItems().size() == 1
                            && ((EquipeTecnica) lista.getItems().getFirst()).getCpf() == CPF_TECNICA,
                    "pesquisa pelo identificador na tela");
            pesquisa.clear();
            ((Button) equipe.getNamespace().get("btnCargoEducadorSocial")).fire();
            verifica(lista.getItems().size() == 1
                            && ((EquipeTecnica) lista.getItems().getFirst()).getCpf() == CPF_TECNICA,
                    "filtro Educador Social usa o cargo, independentemente do perfil");
            var janela = new javafx.stage.Stage();
            janela.setScene(new javafx.scene.Scene(equipe.getRoot(), 1100, 680));
            janela.show();
            try {
                var cancelou = new java.util.concurrent.CompletableFuture<Boolean>();
                Platform.runLater(() -> cancelarPersonalizacao(cancelou));
                ((br.edu.unespar.trabalho.controller.EquipeTecnicaController) equipe.getController()).novoMembro();
                verifica(cancelou.get(3, TimeUnit.SECONDS) && new EquipeTecnicaDAO().listar().size() == 3,
                        "cancelar a personalização e o cadastro deixa as três contas intactas");
            } finally {
                janela.close();
            }
            return null;
        });
        try {
            Platform.runLater(teste);
            teste.get(90, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
        String relatorios = Files.readString(Path.of("src/main/resources/View/RelatoriosView.fxml"));
        verifica(!relatorios.contains("#exportarTexto") && relatorios.contains("#imprimirRelatorio"),
                "tela sem ação TXT e com ação de impressão/PDF");
    }

    private static void cancelarPersonalizacao(java.util.concurrent.CompletableFuture<Boolean> cancelou) {
        var formulario = buscarDialogo(null);
        try {
            @SuppressWarnings("unchecked")
            var perfil = (javafx.scene.control.ComboBox<NivelAcesso>) formulario.lookup("#perfilProfissional");
            perfil.setValue(NivelAcesso.EDUCADOR);
            Platform.runLater(() -> {
                var dialogo = buscarDialogo(formulario);
                try {
                    var rolagem = (javafx.scene.control.ScrollPane) ((javafx.scene.layout.VBox)
                            dialogo.getContent()).getChildren().getFirst();
                    var grupos = (javafx.scene.layout.VBox) rolagem.getContent();
                    var frequencia = (javafx.scene.control.TitledPane) grupos.getChildren().stream()
                            .filter(n -> n instanceof javafx.scene.control.TitledPane secao
                                    && secao.getText().equals("Frequência e atividades")).findFirst().orElseThrow();
                    var opcoes = (javafx.scene.layout.VBox) frequencia.getContent();
                    var excluir = (javafx.scene.control.CheckBox) opcoes.getChildren().stream()
                            .filter(n -> "permissao_FREQUENCIA_EXCLUIR".equals(n.getId())).findFirst().orElseThrow();
                    boolean estavaDesmarcada = !excluir.isSelected();
                    excluir.fire();
                    cancelou.complete(estavaDesmarcada && excluir.isSelected());
                } catch (Throwable erro) {
                    cancelou.completeExceptionally(erro);
                } finally {
                    ((Button) dialogo.lookupButton(javafx.scene.control.ButtonType.CANCEL)).fire();
                }
            });
            ((Button) formulario.lookup("#personalizarPermissoes")).fire();
        } catch (Throwable erro) {
            cancelou.completeExceptionally(erro);
        } finally {
            ((Button) formulario.lookupButton(javafx.scene.control.ButtonType.CANCEL)).fire();
        }
    }

    private static javafx.scene.control.DialogPane buscarDialogo(javafx.scene.control.DialogPane exceto) {
        return javafx.stage.Window.getWindows().stream().filter(javafx.stage.Window::isShowing)
                .map(janela -> janela.getScene().getRoot())
                .filter(raiz -> raiz instanceof javafx.scene.control.DialogPane && raiz != exceto)
                .map(javafx.scene.control.DialogPane.class::cast).findFirst().orElseThrow();
    }

    private static void executarSql(String arquivo) throws Exception {
        try (var c = ConnectionFactory.getConnection(); var s = c.createStatement()) {
            s.execute(Files.readString(Path.of(arquivo)));
        }
    }

    private static void negar(Runnable acao) {
        try {
            acao.run();
        } catch (AcessoNegadoException esperado) {
            verificacoes++;
            return;
        }
        throw new AssertionError("Acesso indevido ao cadastro profissional.");
    }

    private static void verifica(boolean condicao, String cenario) {
        if (!condicao) throw new AssertionError(cenario);
        verificacoes++;
        System.out.println("OK: " + cenario);
    }
}
