package br.edu.unespar.trabalho;

import br.edu.unespar.trabalho.controller.DetalhesAdolescenteController;
import br.edu.unespar.trabalho.dao.AdolescenteDAO;
import br.edu.unespar.trabalho.dao.ResponsavelDAO;
import br.edu.unespar.trabalho.model.NivelAcesso;
import br.edu.unespar.trabalho.model.Responsavel;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.Senhas;
import br.edu.unespar.trabalho.util.Sessao;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.*;

public final class VerificacaoEdicaoResponsavel {
    private static final long A = 91234000001L, B = 91234000002L;
    private static final long RESPONSAVEL = 91234000003L, PROTEGIDO = 91234000004L;
    private static final ResponsavelDAO DAO = new ResponsavelDAO();
    private static int verificacoes;

    public static void main(String[] args) throws Exception {
        try (var c = ConnectionFactory.getConnection(); var s = c.createStatement();
             var r = s.executeQuery("""
                 SELECT current_database()='casa_responsavel_ficticio'
                    AND inet_server_addr()='127.0.0.1'::inet AND current_schema()='public'
                    AND to_regclass('public.pessoa') IS NULL
                 """)) {
            if (!r.next() || !r.getBoolean(1)) throw new IllegalArgumentException(
                    "Use somente uma base nova casa_responsavel_ficticio em PostgreSQL de loopback.");
        }
        preparar();
        verificarDesatualizacao();
        verificarConcorrencia();
        verificarProtecoes();
        if (List.of(args).contains("--interface")) verificarFormulario();
        Sessao.limparSessao();
        System.out.println("OK: " + verificacoes + " verificações dirigidas de edição de responsáveis.");
    }

    private static void preparar() throws Exception {
        for (String arquivo : List.of("src/test/resources/schema_original.sql", "sql/ajustes_cadastro_frequencia.sql",
                "sql/usuarios_seguranca.sql", "sql/identificador_profissional.sql", "sql/permissoes_individuais.sql",
                "sql/controle_versao_frequencia.sql"))
            sql(Files.readString(Path.of(arquivo)));
        sql("""
            INSERT INTO Pessoa(cpf,nome_completo,data_nascimento,contato,email) VALUES
            (91234000001,'Adolescente A fictício','2009-01-01',NULL,NULL),
            (91234000002,'Adolescente B fictício','2009-01-01',NULL,NULL),
            (91234000003,'Responsável fictício','1980-01-01','','anterior@example.invalid'),
            (91234000004,'Administrador fictício','1980-01-01',NULL,''),
            (91234000005,'Técnico fictício','1980-01-01',NULL,NULL),
            (91234000006,'Educador fictício','1980-01-01',NULL,NULL);
            INSERT INTO Adolescente(cpf_adolescente,naturalidade,cor_raca,status) VALUES
            (91234000001,'Apucarana','Parda','ATIVO'),(91234000002,'Apucarana','Parda','ATIVO');
            INSERT INTO Responsavel(cpf_responsavel,parentesco) VALUES
            (91234000003,'Tia'),(91234000004,'Tio'),(91234000002,'Irmão');
            INSERT INTO Responsabiliza(cpf_adolescente,cpf_responsavel,parentesco_vinculo,principal) VALUES
            (91234000001,91234000003,'Tia',false),(91234000002,91234000003,'Tia',false),
            (91234000001,91234000004,'Tio',true),(91234000001,91234000002,'Irmão',false);
            """);
        try (var c=ConnectionFactory.getConnection(); var s=c.prepareStatement("""
                INSERT INTO EquipeTecnica(cpf_equipe,login,senha,cargo_funcao,nivel_acesso) VALUES(?,?,?,'Teste',?)
                """)) {
            long cpf=PROTEGIDO;
            for (var perfil : List.of(NivelAcesso.ADMINISTRADOR, NivelAcesso.EQUIPE_TECNICA, NivelAcesso.EDUCADOR)) {
                s.setLong(1, cpf++);
                s.setString(2, perfil.getCodigo().toLowerCase(java.util.Locale.ROOT));
                s.setString(3, Senhas.gerarHash(VerificacaoContas.SENHA));
                s.setString(4, perfil.getCodigo());
                s.executeUpdate();
            }
        }
    }

    private static void verificarDesatualizacao() throws Exception {
        entrar(NivelAcesso.EQUIPE_TECNICA);
        var primeiro = ler(A, RESPONSAVEL);
        var segundo = ler(B, RESPONSAVEL);
        primeiro.setEmail("novo@example.invalid");
        verifica(DAO.atualizar(primeiro,A), "primeiro formulário grava o e-mail");
        segundo.setParentesco("Avó");
        recusa(AcessoNegadoException.class, () -> DAO.atualizarVinculo(segundo,B), "vínculo desatualizado é recusado");
        recusa(AcessoNegadoException.class, () -> DAO.atualizar(segundo,B), "chamada direta não sobrescreve e-mail a partir do formulário antigo");
        var atual = ler(B, RESPONSAVEL);
        verifica("novo@example.invalid".equals(atual.getEmail()) && "Tia".equals(atual.getParentesco()),
                "e-mail novo e parentesco anterior permanecem intactos");
        atual.setParentesco("Avó");
        verifica(DAO.atualizarVinculo(atual,B) && "Avó".equals(ler(B, RESPONSAVEL).getParentesco()),
                "após recarregar, a alteração do vínculo é aceita");
        var semOrigem = new Responsavel();
        semOrigem.setCpf(RESPONSAVEL);
        semOrigem.setNomeCompleto(atual.getNomeCompleto());
        semOrigem.setDataNascimento(atual.getDataNascimento());
        semOrigem.setEmail("sem-origem@example.invalid");
        semOrigem.setParentesco("Avó");
        recusa(IllegalArgumentException.class, () -> DAO.atualizar(semOrigem,B), "edição direta sem estado original é recusada");
    }

    private static void verificarConcorrencia() throws Exception {
        var primeiro = ler(A, RESPONSAVEL);
        var segundo = ler(B, RESPONSAVEL);
        primeiro.setEmail("primeira-concorrente@example.invalid");
        primeiro.setParentesco("Tio");
        primeiro.setContatoPrincipal(true);
        segundo.setEmail("segunda-concorrente@example.invalid");
        segundo.setParentesco("Irmã");
        try (var executor=Executors.newFixedThreadPool(2)) {
            var largada = new CountDownLatch(1);
            Future<Boolean> a = executor.submit(() -> gravarConcorrente(largada, primeiro,A));
            Future<Boolean> b = executor.submit(() -> gravarConcorrente(largada, segundo,B));
            largada.countDown();
            boolean ganhouA = a.get(12,TimeUnit.SECONDS);
            verifica(ganhouA != b.get(12,TimeUnit.SECONDS), "só uma edição pessoal concorrente é confirmada");
            verifica((ganhouA ? primeiro : segundo).getEmail().equals(ler(A,RESPONSAVEL).getEmail()) &&
                    (ganhouA ? "Tio" : "Tia").equals(ler(A,RESPONSAVEL).getParentesco()) &&
                    (ganhouA ? "Avó" : "Irmã").equals(ler(B,RESPONSAVEL).getParentesco()) &&
                    ler(A,RESPONSAVEL).isContatoPrincipal()==ganhouA &&
                    ler(A,PROTEGIDO).isContatoPrincipal()!=ganhouA, "a recusa não deixa alterações parciais nos vínculos");
        }
        verifica("".equals(ler(A,RESPONSAVEL).getContato()), "edição pessoal preserva telefone legado vazio");
    }

    private static boolean gravarConcorrente(CountDownLatch largada, Responsavel r, long cpf) throws Exception {
        if (!largada.await(5,TimeUnit.SECONDS)) throw new AssertionError("largada concorrente");
        try { return DAO.atualizar(r,cpf); }
        catch (IllegalArgumentException e) {
            if (!e.getMessage().contains("Recarregue o perfil")) throw e;
            return false;
        }
    }

    private static void verificarProtecoes() throws Exception {
        var misto = ler(A,PROTEGIDO);
        misto.setEmail("vedado@example.invalid");
        misto.setParentesco("Irmão");
        recusa(AcessoNegadoException.class, () -> DAO.atualizar(misto,A), "Equipe Técnica não altera Pessoa de conta");
        recusa(AcessoNegadoException.class, () -> DAO.atualizarVinculo(misto,A), "vínculo recusa pedido misto");
        verifica("".equals(ler(A,PROTEGIDO).getEmail()) && ler(A,PROTEGIDO).getContato()==null
                && "Tio".equals(ler(A,PROTEGIDO).getParentesco()), "preserva nulo, vazio e parentesco");
        var cpfDeAdolescente = ler(A,B);
        cpfDeAdolescente.setEmail("vedado@example.invalid");
        cpfDeAdolescente.setParentesco("Primo");
        cpfDeAdolescente.setContatoPrincipal(true);
        recusa(AcessoNegadoException.class, () -> DAO.atualizar(cpfDeAdolescente,A),
                "Equipe Técnica não altera Pessoa de adolescente por meio de vínculo legado");
        var cpfProtegido = ler(A,B);
        verifica(cpfProtegido.getEmail()==null && !cpfProtegido.isContatoPrincipal()
                && "Irmão".equals(cpfProtegido.getParentesco()), "CPF protegido mantém Pessoa e vínculo");
        var trocaCpf = ler(A,RESPONSAVEL);
        trocaCpf.setCpf(PROTEGIDO);
        recusa(IllegalArgumentException.class, () -> DAO.atualizar(trocaCpf,A),
                "edição não troca o CPF original por outro vínculo");
        entrar(NivelAcesso.EDUCADOR);
        recusa(AcessoNegadoException.class, () -> DAO.atualizar(misto,A), "Educador não edita responsável");
        recusa(AcessoNegadoException.class, () -> DAO.atualizarVinculo(misto,A), "Educador não edita vínculo");
        entrar(NivelAcesso.ADMINISTRADOR);
        var admin = ler(A,PROTEGIDO);
        admin.setEmail("administrador@example.invalid");
        admin.setParentesco("Padrinho");
        verifica(DAO.atualizar(admin,A) && "Padrinho".equals(ler(A,PROTEGIDO).getParentesco())
                && ler(A,PROTEGIDO).getContato()==null, "Administrador grava alteração pessoal e vínculo autorizados");
        var antes = ler(B,RESPONSAVEL);
        var pedido = ler(B,RESPONSAVEL);
        pedido.setEmail("rollback@example.invalid");
        pedido.setParentesco("FalhaTeste");
        pedido.setContatoPrincipal(true);
        sql("ALTER TABLE Responsabiliza ADD CHECK (parentesco_vinculo <> 'FalhaTeste')");
        recusa(IllegalStateException.class, () -> DAO.atualizar(pedido,B), "falha no vínculo após atualizar Pessoa");
        var depois = ler(B,RESPONSAVEL);
        verifica(antes.dadosPessoais().equals(depois.dadosPessoais()) && antes.getParentesco().equals(depois.getParentesco())
                && antes.isContatoPrincipal()==depois.isContatoPrincipal(), "rollback integral restaura Pessoa e vínculo");
    }

    private static void verificarFormulario() throws Exception {
        Platform.startup(() -> Platform.setImplicitExit(false));
        CompletableFuture<Void> fim = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                entrar(NivelAcesso.EQUIPE_TECNICA);
                var antigo = ler(B,RESPONSAVEL);
                var novo = ler(A,RESPONSAVEL);
                novo.setEmail("editado-no-primeiro@example.invalid");
                var loader = new FXMLLoader(VerificacaoEdicaoResponsavel.class.getResource("/View/DetalhesAdolescenteView.fxml"));
                Stage janela = new Stage();
                try {
                    janela.setScene(new Scene(loader.load(),1280,850));
                    var controller = (DetalhesAdolescenteController) loader.getController();
                    controller.carregarDados(new AdolescenteDAO().buscarResumoDTO(B));
                    var abrir = DetalhesAdolescenteController.class.getDeclaredMethod("formularioResponsavel",Responsavel.class);
                    abrir.setAccessible(true);
                    var falha = new CompletableFuture<String>();
                    Platform.runLater(() -> {
                        var painel = dialogo();
                        try {
                            DAO.atualizar(novo,A);
                            painel.lookupAll(".text-field").stream().filter(TextField.class::isInstance).map(TextField.class::cast)
                                    .filter(c -> c.getPromptText() != null && c.getPromptText().startsWith("Ex.: Mãe"))
                                    .findFirst().orElseThrow().setText("Irmão");
                            Platform.runLater(() -> {
                                try {
                                    var alerta = dialogo();
                                    falha.complete(alerta.getContentText());
                                    ((Button) alerta.lookupButton(ButtonType.OK)).fire();
                                } catch (Throwable e) { falha.completeExceptionally(e); }
                            });
                            ((Button) painel.lookupButton(painel.getButtonTypes().getFirst())).fire();
                        } catch (Throwable e) {
                            falha.completeExceptionally(e);
                            ((Button) painel.lookupButton(ButtonType.CANCEL)).fire();
                        }
                    });
                    abrir.invoke(controller,antigo);
                    verifica(falha.getNow("").contains("Recarregue o perfil")
                            && "editado-no-primeiro@example.invalid".equals(ler(A,RESPONSAVEL).getEmail())
                            && !"Irmão".equals(ler(B,RESPONSAVEL).getParentesco()),
                            "o formulário JavaFX antigo orienta a recarregar e preserva o e-mail atualizado");
                } finally { janela.close(); }
                fim.complete(null);
            } catch (Throwable e) { fim.completeExceptionally(e); }
        });
        try { fim.get(30,TimeUnit.SECONDS); } finally { Platform.exit(); }
    }

    private static DialogPane dialogo() {
        return Window.getWindows().stream().filter(Window::isShowing).map(Window::getScene)
                .map(Scene::getRoot).filter(DialogPane.class::isInstance).map(DialogPane.class::cast)
                .findFirst().orElseThrow();
    }

    private static void entrar(NivelAcesso perfil) throws Exception {
        VerificacaoContas.entrar(perfil.getCodigo().toLowerCase(java.util.Locale.ROOT), VerificacaoContas.SENHA);
        VerificacaoAutorizacao.verificarPerfil(perfil);
    }

    private static Responsavel ler(long adolescente, long responsavel) {
        return DAO.listarResponsaveis(adolescente).stream().filter(r -> r.getCpf()==responsavel).findFirst().orElseThrow();
    }

    private static void sql(String comando) throws Exception {
        try (var c=ConnectionFactory.getConnection(); var s=c.createStatement()) { s.execute(comando); }
    }

    private static void recusa(Class<? extends RuntimeException> tipo, Runnable acao, String mensagem) {
        try { acao.run(); } catch (RuntimeException e) {
            if (!tipo.isInstance(e)) throw e;
            verifica(true,mensagem);
            return;
        }
        throw new AssertionError(mensagem);
    }

    private static void verifica(boolean ok, String mensagem) {
        if (!ok) throw new AssertionError(mensagem);
        verificacoes++;
        System.out.println("OK: "+mensagem);
    }
}
