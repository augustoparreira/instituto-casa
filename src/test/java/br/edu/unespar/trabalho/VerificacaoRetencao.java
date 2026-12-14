package br.edu.unespar.trabalho;

import br.edu.unespar.trabalho.controller.CadastroAdolescenteController;
import br.edu.unespar.trabalho.controller.DetalhesAdolescenteController;
import br.edu.unespar.trabalho.dao.AdolescenteDAO;
import br.edu.unespar.trabalho.dao.DesligamentoInstitucionalDAO;
import br.edu.unespar.trabalho.dao.EquipeTecnicaDAO;
import br.edu.unespar.trabalho.model.*;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.ConsultaInterface;
import br.edu.unespar.trabalho.util.Sessao;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.concurrent.WorkerStateEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Ensaio de migração e retenção numa base PostgreSQL nova, fictícia e reservada. */
public final class VerificacaoRetencao {
    private static final long CPF = 91234567001L;
    private static final long LEGADO = 91234567002L;
    private static final long FALHA = 91234567003L;
    private static final long ADMIN = 91234567101L;
    private static final long TECNICA = 91234567102L;
    private static final long EDUCADOR = 91234567103L;
    private static final LocalDate HOJE = DesligamentoInstitucional.hoje();
    private static final DesligamentoInstitucionalDAO DAO = new DesligamentoInstitucionalDAO();
    private static int verificacoes;

    public static void main(String[] args) throws Exception {
        if (!"casa_retencao_teste|127.0.0.1|public|true".equals(valor("""
                SELECT current_database() || '|' || host(inet_server_addr()) || '|' ||
                    current_schema() || '|' ||
                    (to_regclass('public.pessoa') IS NULL)::text
                """))) {
            throw new IllegalArgumentException("Use somente a base nova casa_retencao_teste em PostgreSQL de loopback.");
        }
        preparar();
        testarCiclos();
        testarRollbackEConcorrencia();
        testarPermissoes();
        testarSituacaoPelaEquipeTecnica();
        if (List.of(args).contains("--interface")) testarInterface();
        Sessao.limparSessao();
        System.out.println("OK: " + verificacoes + " verificações de retenção.");
    }

    private static void preparar() throws Exception {
        for (String arquivo : List.of("src/test/resources/schema_original.sql", "sql/ajustes_cadastro_frequencia.sql",
                "sql/agenda.sql", "sql/relatorios_acompanhamento.sql", "sql/usuarios_seguranca.sql",
                "sql/identificador_profissional.sql", "sql/permissoes_individuais.sql", "sql/controle_versao_frequencia.sql"))
            sql(Files.readString(Path.of(arquivo)));
        sql("""
                INSERT INTO Pessoa(cpf,nome_completo,data_nascimento,contato) VALUES
                (91234567001,'Caso fictício elegível','2008-02-29','11987654321'),
                (91234567002,'Inativo fictício sem data','2009-02-28','11987654322'),
                (91234567003,'Caso fictício de concorrência','2009-03-01','11987654323');
                INSERT INTO Adolescente(cpf_adolescente,naturalidade,cor_raca,status) VALUES
                (91234567001,'Apucarana','Parda','ATIVO'),
                (91234567002,'Apucarana','Parda','INATIVO'),
                (91234567003,'Apucarana','Parda','ATIVO');
                INSERT INTO MedidaSocioeducativa(id_medida,reincidencia,tipo_medida,data_inicio,duracao_horas,cpf_adolescente)
                VALUES(123,false,'PSC','%s',48,%d);
                """.formatted(HOJE.minusDays(2), CPF));
        var contas = new EquipeTecnicaDAO();
        verifica(contas.criarPrimeiroAdministrador(VerificacaoContas.conta(ADMIN, "retencao-admin", NivelAcesso.ADMINISTRADOR)),
                "conta fictícia de Administrador");
        entrar("admin");
        verifica(contas.inserir(VerificacaoContas.conta(TECNICA, "retencao-tecnica", NivelAcesso.EQUIPE_TECNICA))
                && contas.inserir(VerificacaoContas.conta(EDUCADOR, "retencao-educador", NivelAcesso.EDUCADOR)),
                "contas fictícias de Equipe Técnica e Educador");
        String cadastroAntes = valor("SELECT string_agg(a::text, ',' ORDER BY cpf_adolescente) FROM Adolescente a");
        String pessoaAntes = valor("SELECT string_agg(p::text, ',' ORDER BY cpf) FROM Pessoa p");
        migrar();
        verifica(cadastroAntes.equals(valor("SELECT string_agg(a::text, ',' ORDER BY cpf_adolescente) FROM Adolescente a"))
                && pessoaAntes.equals(valor("SELECT string_agg(p::text, ',' ORDER BY cpf) FROM Pessoa p")),
                "migração preserva integralmente as linhas anteriores");
        verifica(DAO.consultar(LEGADO).ultimo() == null && DAO.listarParaRevisao().isEmpty(),
                "legado inativo sem comprovação fica fora da revisão");
    }

    private static void testarCiclos() throws Exception {
        LocalDate bissexto = LocalDate.of(2024, 2, 29);
        var limite = new DesligamentoInstitucional(1, CPF, bissexto, null, 0);
        verifica(limite.dataRevisao().equals(LocalDate.of(2029, 2, 28))
                && !limite.requerRevisao(LocalDate.of(2029, 2, 27)) && limite.requerRevisao(LocalDate.of(2029, 2, 28))
                && limite.dataRevisao().toString().equals(valor("SELECT (DATE '2024-02-29' + INTERVAL '5 years')::date")),
                "29 de fevereiro, véspera, dia exato e equivalência com PostgreSQL");
        LocalDate aniversario = HOJE.minusYears(5);
        if (!aniversario.plusDays(1).plusYears(5).isAfter(HOJE)) aniversario = aniversario.plusDays(1);
        final LocalDate comprovada = aniversario;
        recusa(IllegalArgumentException.class, () -> DAO.registrar(CPF, HOJE.plusDays(1), null), "desligamento futuro");
        recusa(IllegalArgumentException.class, () -> DAO.registrar(CPF, null, null), "data ausente");
        DAO.registrar(CPF, comprovada.minusYears(1), null);
        var primeiro = DAO.consultar(CPF).ultimo();
        verifica(primeiro.vigente() && DAO.consultar(CPF).medidaVigente() && "INATIVO".equals(situacao(CPF)),
                "desligamento retroativo inativa o cadastro e sinaliza medida vigente");
        verifica("PSC|48|t".equals(valor("SELECT tipo_medida || '|' || duracao_horas || '|' || CASE WHEN data_fim IS NULL THEN 't' ELSE 'f' END "
                + "FROM MedidaSocioeducativa WHERE id_medida=123")), "desligamento preserva a medida");
        recusa(IllegalArgumentException.class, () -> DAO.registrar(CPF, comprovada, primeiro), "segundo período simultâneo");

        var cadastro = new AdolescenteDAO().buscarPorCpf(CPF);
        String nome = cadastro.getNomeCompleto();
        cadastro.setNomeCompleto("Edição comum que deve reverter");
        cadastro.setStatus(StatusAdolescente.ATIVO);
        var social = new SituacaoSocial();
        social.setEndereco("Rua fictícia");
        social.setBairro("Bairro fictício");
        social.setRendaFamiliar(1.0);
        social.setCrasNome("CRAS fictício");
        recusa(IllegalArgumentException.class, () -> new AdolescenteDAO().salvarCadastro(
                cadastro, social, new Saude(), new EducacaoTrabalho(), true), "cadastro comum não registra retorno");
        verifica(nome.equals(new AdolescenteDAO().buscarPorCpf(CPF).getNomeCompleto())
                && "INATIVO".equals(situacao(CPF)) && primeiro.equals(DAO.consultar(CPF).ultimo()), "recusa reverte o cadastro comum");
        cadastro.setNomeCompleto("Caso fictício elegível");
        verifica(new AdolescenteDAO().salvarCadastro(cadastro, social, new Saude(), new EducacaoTrabalho(), true, false)
                && primeiro.equals(DAO.consultar(CPF).ultimo()), "edição sem mudança de situação continua permitida");

        DAO.registrarRetorno(CPF, comprovada, primeiro);
        var encerrado = DAO.consultar(CPF).ultimo();
        verifica(!encerrado.vigente() && encerrado.versao() == primeiro.versao() + 1
                && "ATIVO".equals(situacao(CPF)) && !DAO.listarParaRevisao().containsKey(CPF), "retorno reativa e retira da revisão");
        recusa(IllegalArgumentException.class, () -> DAO.registrarRetorno(CPF, comprovada, primeiro), "retorno com versão antiga");
        recusa(IllegalArgumentException.class, () -> DAO.registrar(CPF, comprovada.minusDays(1), encerrado), "novo período sobreposto");
        DAO.registrar(CPF, comprovada.plusDays(1), encerrado);
        var segundo = DAO.consultar(CPF).ultimo();
        verifica(!DAO.listarParaRevisao().containsKey(CPF) && DAO.listarHistorico(CPF).size() == 2,
                "novo ciclo inicia contagem e preserva o anterior");
        recusa(IllegalArgumentException.class, () -> DAO.corrigirData(CPF, comprovada.minusDays(1), segundo), "correção sobreposta");
        recusa(IllegalArgumentException.class, () -> DAO.corrigirData(CPF, HOJE.plusDays(1), segundo), "correção futura");
        recusa(IllegalArgumentException.class, () -> DAO.registrarRetorno(CPF, comprovada, segundo), "retorno anterior ao novo desligamento");
        DAO.corrigirData(CPF, comprovada, segundo);
        var corrigido = DAO.consultar(CPF).ultimo();
        verifica(corrigido.dataDesligamento().equals(comprovada) && corrigido.versao() == segundo.versao() + 1
                && DAO.listarParaRevisao().containsKey(CPF), "correção entra na revisão na data-limite e registra nova versão");
        recusa(IllegalArgumentException.class, () -> DAO.corrigirData(CPF, comprovada, segundo), "correção com versão antiga");
        DAO.corrigirData(CPF, encerrado.dataDesligamento().minusDays(1), encerrado);
        verifica(DAO.listarHistorico(CPF).getLast().dataDesligamento().equals(encerrado.dataDesligamento().minusDays(1))
                && "2".equals(valor("SELECT count(*) FROM DesligamentoInstitucional WHERE corrigido_por=" + ADMIN
                + " AND corrigido_em IS NOT NULL")), "correção histórica preserva ciclo vigente e registra responsável");
        recusaSql("23P01", """
                INSERT INTO DesligamentoInstitucional(cpf_adolescente,data_desligamento,data_retorno,registrado_por,retorno_por,retorno_em)
                VALUES(%d,'%s','%s',%d,%d,CURRENT_TIMESTAMP)
                """.formatted(CPF, comprovada.plusDays(1), comprovada.plusDays(2), ADMIN, ADMIN), "banco recusa sobreposição direta");
        recusaSql("23", "DELETE FROM EquipeTecnica WHERE cpf_equipe=" + ADMIN, "histórico preserva integridade da conta");
        migrar();
        verifica(DAO.listarHistorico(CPF).size() == 2 && corrigido.equals(DAO.consultar(CPF).ultimo()),
                "reaplicar migração conserva períodos e versões");
    }

    private static void testarRollbackEConcorrencia() throws Exception {
        sql("ALTER TABLE Adolescente ADD CONSTRAINT retencao_falha_teste CHECK (cpf_adolescente<>" + FALHA + " OR status<>'INATIVO')");
        try {
            recusa(IllegalStateException.class, () -> DAO.registrar(FALHA, HOJE, null), "falha após inserir período");
            verifica(DAO.consultar(FALHA).ultimo() == null && "ATIVO".equals(situacao(FALHA)), "rollback da inclusão e situação");
        } finally { sql("ALTER TABLE Adolescente DROP CONSTRAINT retencao_falha_teste"); }
        try (var conexao = ConnectionFactory.getConnection(); var s = conexao.createStatement();
             var executor = Executors.newFixedThreadPool(2)) {
            conexao.setAutoCommit(false);
            int pid;
            try (var r = s.executeQuery("SELECT pg_backend_pid()")) { r.next(); pid = r.getInt(1); }
            try (var r = s.executeQuery("SELECT 1 FROM Adolescente WHERE cpf_adolescente=" + FALHA + " FOR UPDATE")) {
                if (!r.next()) throw new AssertionError("cadastro fictício ausente");
            }
            var primeiro = executor.submit(() -> tentarRegistrar());
            var segundo = executor.submit(() -> tentarRegistrar());
            boolean bloqueados = false;
            try {
                long ate = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
                while (System.nanoTime() < ate) {
                    if (!"0".equals(valor("SELECT count(*) FROM pg_stat_activity WHERE " + pid + "=ANY(pg_blocking_pids(pid))"))) {
                        bloqueados = true;
                        break;
                    }
                    Thread.sleep(50);
                }
            } finally { conexao.commit(); }
            verifica(bloqueados && primeiro.get(8, TimeUnit.SECONDS) != segundo.get(8, TimeUnit.SECONDS)
                    && DAO.listarHistorico(FALHA).size() == 1, "chamadas concorrentes aguardam trava e gravam um único período");
        }
        var atual = DAO.consultar(FALHA).ultimo();
        sql("ALTER TABLE Adolescente ADD CONSTRAINT retencao_falha_teste CHECK (cpf_adolescente<>" + FALHA + " OR status<>'ATIVO')");
        try {
            recusa(IllegalStateException.class, () -> DAO.registrarRetorno(FALHA, HOJE, atual), "falha após marcar retorno");
            verifica(atual.equals(DAO.consultar(FALHA).ultimo()) && "INATIVO".equals(situacao(FALHA)), "rollback integral do retorno");
        } finally { sql("ALTER TABLE Adolescente DROP CONSTRAINT retencao_falha_teste"); }
        DAO.registrarRetorno(FALHA, HOJE, atual);
        verifica("ATIVO".equals(situacao(FALHA)), "retorno legítimo após remover falha do ensaio");
    }

    private static boolean tentarRegistrar() {
        try { DAO.registrar(FALHA, HOJE, null); return true; }
        catch (IllegalArgumentException esperado) { return false; }
    }

    private static void testarPermissoes() throws Exception {
        var periodo = DAO.consultar(CPF).ultimo();
        for (String perfil : List.of("tecnica", "educador", "sem-sessao")) {
            if ("sem-sessao".equals(perfil)) Sessao.limparSessao(); else entrar(perfil);
            recusa(AcessoNegadoException.class, () -> DAO.consultar(CPF), perfil + " não lê situação");
            recusa(AcessoNegadoException.class, DAO::listarParaRevisao, perfil + " não lista revisão");
            recusa(AcessoNegadoException.class, () -> DAO.listarHistorico(CPF), perfil + " não lê histórico");
            recusa(AcessoNegadoException.class, () -> DAO.registrar(CPF, HOJE, null), perfil + " não registra desligamento");
            recusa(AcessoNegadoException.class, () -> DAO.corrigirData(CPF, HOJE, periodo), perfil + " não corrige");
            recusa(AcessoNegadoException.class, () -> DAO.registrarRetorno(CPF, HOJE, periodo), perfil + " não registra retorno");
        }
        entrar("admin");
    }

    private static void testarSituacaoPelaEquipeTecnica() throws Exception {
        var adolescentes = new AdolescenteDAO();
        var periodo = DAO.consultar(CPF).ultimo();
        var desligado = adolescentes.buscarPorCpf(CPF);
        var nomeOriginal = desligado.getNomeCompleto();
        var social = new br.edu.unespar.trabalho.dao.SituacaoSocialDAO().buscarPorCpf(CPF);
        entrar("tecnica");
        try {
            desligado.setNomeCompleto("Alteração fictícia que deve reverter");
            for (var status : List.of(StatusAdolescente.ATIVO, StatusAdolescente.EM_DESCUMPRIMENTO,
                    StatusAdolescente.EM_ANALISE_EXTINCAO)) {
                desligado.setStatus(status);
                try {
                    adolescentes.salvarCadastro(desligado, social, new Saude(), new EducacaoTrabalho(), true);
                    throw new AssertionError("Equipe Técnica alterou a situação de adolescente desligado.");
                } catch (IllegalArgumentException e) {
                    verifica("Não foi possível alterar a situação pelo cadastro. Consulte o Administrador.".equals(e.getMessage()),
                            "Equipe Técnica não grava " + status + " nem recebe detalhes da retenção");
                }
            }
            verifica("INATIVO".equals(situacao(CPF)) && nomeOriginal.equals(adolescentes.buscarPorCpf(CPF).getNomeCompleto()),
                    "recusa reverte também os dados pessoais incluídos no mesmo pedido");
            desligado.setNomeCompleto(nomeOriginal);
            verifica(adolescentes.salvarCadastro(desligado, social, new Saude(), new EducacaoTrabalho(), true, false)
                    && "INATIVO".equals(situacao(CPF)), "edição técnica legítima sem alterar situação segue disponível");

            var legado = adolescentes.buscarPorCpf(LEGADO);
            legado.setStatus(StatusAdolescente.ATIVO);
            verifica(adolescentes.salvarCadastro(legado, social, new Saude(), new EducacaoTrabalho(), true)
                    && "ATIVO".equals(situacao(LEGADO)), "inatividade comum continua editável pela Equipe Técnica");
            verifica(adolescentes.excluir(LEGADO), "inativação comum continua disponível");
        } finally { entrar("admin"); }
        verifica(periodo.equals(DAO.consultar(CPF).ultimo()) && DAO.consultar(LEGADO).ultimo() == null,
                "as edições comuns preservam o histórico de retenção e não criam desligamento");
    }

    private static void testarInterface() throws Exception {
        Platform.startup(() -> Platform.setImplicitExit(false));
        Stage janela = fx(Stage::new);
        try {
            fx(() -> { janela.show(); return null; });
            testarAberturasDoPerfil(janela);

            Parent lista = fx(() -> carregar(janela, "AdolescentesView").getRoot());
            var filtro = (CheckBox) lista.lookup("#chkRevisaoRetencao");
            var itens = (ListView<?>) lista.lookup("#listAdolescentes");
            aguardar(() -> itens.getItems().size() == 3);
            fx(() -> { filtro.fire(); return null; });
            aguardar(() -> !filtro.isDisabled() && itens.getItems().size() == 1);
            verifica(fx(() -> filtro.isVisible() && ((AdolescenteDTO) itens.getItems().getFirst()).getNome().contains("elegível")
                    && lista.lookup("#btnStatusAtivo").isDisabled()), "JavaFX filtra revisão, omite legado e suspende situações incompatíveis");
            fx(() -> { ((Button) lista.lookup("#btnTipoLa")).fire(); return null; });
            verifica(fx(() -> itens.getItems().isEmpty()), "filtro de retenção combina com tipo de medida");
            fx(() -> { ((Button) lista.lookup("#btnTipoTodos")).fire(); return null; });
            fx(() -> {
                ((TextField) lista.lookup("#txtPesquisa")).setText("sem data");
                ((Button) lista.lookup("#btnStatusTodos")).fire();
                return null;
            });
            verifica(fx(() -> itens.getItems().isEmpty()), "filtro de retenção combina com busca");
            fx(() -> {
                filtro.fire();
                return null;
            });
            verifica(fx(() -> itens.getItems().size() == 1 && !lista.lookup("#btnStatusAtivo").isDisabled()),
                    "desativar retenção restaura os filtros comuns");

            Parent perfil = fx(() -> carregarPerfil(janela));
            aguardar(() -> perfil.lookup("#btnRegistrarRetorno").isVisible());
            verifica(fx(() -> perfil.lookup("#boxRetencao").isVisible() && perfil.lookup("#btnCorrigirDesligamento").isVisible()
                    && perfil.lookup("#btnHistoricoDesligamento").isVisible() && !perfil.lookup("#btnDesligar").isVisible()
                    && perfil.lookup("#lblMedidaVigenteRetencao").isVisible()),
                    "perfil JavaFX exibe situação, histórico e ações aplicáveis");
            verifica(fx(() -> {
                var cadastro = carregar(janela, "CadastroAdolescenteView");
                ((CadastroAdolescenteController) cadastro.getController()).carregarParaEdicao(CPF);
                Parent raiz = cadastro.getRoot();
                return raiz.lookup("#cmbStatus").isDisabled() && raiz.lookup("#lblSituacao").isVisible();
            }), "cadastro JavaFX protege a situação de quem tem desligamento vigente");
            entrar("tecnica");
            Parent listaTecnica = fx(() -> carregar(janela, "AdolescentesView").getRoot());
            Parent perfilTecnico = fx(() -> carregarPerfil(janela));
            verifica(fx(() -> !listaTecnica.lookup("#chkRevisaoRetencao").isVisible()
                    && !perfilTecnico.lookup("#boxRetencao").isVisible()
                    && !perfilTecnico.lookup("#btnHistoricoDesligamento").isVisible()), "perfil técnico não recebe nem exibe controles administrativos");
            entrar("admin");
        } finally {
            fx(() -> { janela.close(); return null; });
            Platform.exit();
        }
    }

    private static void testarAberturasDoPerfil(Stage janela) throws Exception {
        Parent peloPainel = fx(() -> {
            var painel = carregar(janela, "Dashboard");
            var linhas = (Pane) painel.getNamespace().get("vboxAdolescentes");
            Node linha = linhas.getChildren().stream()
                    .filter(no -> no.getUserData() instanceof AdolescenteDTO jovem && cpf(jovem) == CPF)
                    .findFirst().orElseThrow();
            clicar(linha);
            return janela.getScene().getRoot();
        });
        conferirPerfilVigente(peloPainel, "abertura pelo Painel");

        var lista = fx(() -> {
            var loader = carregar(janela, "AdolescentesView");
            @SuppressWarnings("unchecked")
            var itens = (ListView<AdolescenteDTO>) loader.getNamespace().get("listAdolescentes");
            return itens;
        });
        aguardar(() -> lista.getItems().stream().anyMatch(jovem -> cpf(jovem) == CPF));
        Parent pelaLista = fx(() -> {
            var jovem = lista.getItems().stream().filter(item -> cpf(item) == CPF).findFirst().orElseThrow();
            lista.getSelectionModel().select(jovem);
            clicar(lista);
            return janela.getScene().getRoot();
        });
        conferirPerfilVigente(pelaLista, "abertura pela lista de Adolescentes");

        Parent aposSalvar = fx(() -> {
            var cadastro = carregar(janela, "CadastroAdolescenteView");
            ((CadastroAdolescenteController) cadastro.getController()).carregarParaEdicao(CPF);
            ((TextField) cadastro.getNamespace().get("txtEndereco")).setText("Rua Fictícia, 10");
            ((TextField) cadastro.getNamespace().get("txtBairro")).setText("Bairro Fictício");
            ((TextField) cadastro.getNamespace().get("txtRenda")).setText("1");
            ((TextField) cadastro.getNamespace().get("txtNome")).setText("Caso fictício elegível revisado");
            Parent raiz = cadastro.getRoot();
            Button salvar = raiz.lookupAll(".button").stream().filter(Button.class::isInstance)
                    .map(Button.class::cast).filter(botao -> "Salvar Cadastro".equals(botao.getText()))
                    .findFirst().orElseThrow();
            var titulo = new CompletableFuture<String>();
            Platform.runLater(() -> {
                for (Window janelaModal : List.copyOf(Window.getWindows())) {
                    if (janelaModal instanceof Stage modal && modal.isShowing()
                            && modal.getScene().getRoot() instanceof DialogPane pane) {
                        titulo.complete(modal.getTitle());
                        ((Button) pane.lookupButton(ButtonType.OK)).fire();
                        return;
                    }
                }
            });
            salvar.fire();
            verifica("Cadastro salvo".equals(titulo.getNow("")), "gravação pelo formulário real");
            return janela.getScene().getRoot();
        });
        conferirPerfilVigente(aposSalvar, "reabertura após salvar o cadastro");
        verifica(fx(() -> ((Label) aposSalvar.lookup("#lblNome")).getText().endsWith("revisado")),
                "perfil reaberto mostra os dados gravados");

        conferirDescarte(janela, aposSalvar, true);
        Parent outroPerfil = fx(() -> carregarPerfil(janela));
        conferirPerfilVigente(outroPerfil, "perfil antes da troca de sessão");
        conferirDescarte(janela, outroPerfil, false);
    }

    private static long cpf(AdolescenteDTO jovem) {
        return Long.parseLong(jovem.getCpf().replaceAll("[^0-9]", ""));
    }

    private static void clicar(Node no) {
        no.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, false, false, false, false, false, true, null));
    }

    private static void conferirPerfilVigente(Parent perfil, String caminho) throws Exception {
        try {
            aguardar(() -> perfil.lookup("#btnRegistrarRetorno") instanceof Button botao && botao.isVisible());
        } catch (AssertionError erro) {
            throw new AssertionError(caminho + ": a consulta de retenção não concluiu.", erro);
        }
        verifica(fx(() -> ((Label) perfil.lookup("#lblRetencao")).getText().startsWith("Desligamento vigente desde ")
                && perfil.lookup("#btnCorrigirDesligamento").isVisible()
                && perfil.lookup("#btnHistoricoDesligamento").isVisible()
                && !perfil.lookup("#btnDesligar").isVisible()), caminho + " exibe as ações do desligamento vigente");
    }

    private static void conferirDescarte(Stage janela, Parent perfil, boolean trocarTela) throws Exception {
        var resultadoLido = new CountDownLatch(1);
        var liberarResultado = new CountDownLatch(1);
        var consultaTerminou = new CountDownLatch(1);
        var entregou = new AtomicBoolean(false);
        var tarefa = fx(() -> {
            var consulta = ConsultaInterface.iniciar(perfil.lookup("#lblNome"), () -> {
                var situacao = DAO.consultar(CPF);
                resultadoLido.countDown();
                try {
                    if (!liberarResultado.await(10, TimeUnit.SECONDS))
                        throw new IllegalStateException("O teste não liberou a consulta.");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                return situacao;
            }, situacao -> entregou.set(true), falha -> entregou.set(true));
            consulta.addEventHandler(WorkerStateEvent.WORKER_STATE_SUCCEEDED, evento -> consultaTerminou.countDown());
            return consulta;
        });
        try {
            if (!resultadoLido.await(10, TimeUnit.SECONDS))
                throw new AssertionError("A consulta de retenção não leu o resultado.");
            if (trocarTela) {
                fx(() -> { janela.getScene().setRoot(new Pane()); return null; });
            } else {
                entrar("admin");
            }
        } finally {
            liberarResultado.countDown();
        }
        if (!consultaTerminou.await(10, TimeUnit.SECONDS))
            throw new AssertionError("A consulta de retenção não terminou com sucesso.");
        verifica(fx(() -> tarefa.getValue().ultimo().vigente() && !entregou.get()),
                trocarTela ? "resultado descartado após trocar a tela" : "resultado descartado após iniciar outra sessão");
    }

    private static FXMLLoader carregar(Stage janela, String tela) throws Exception {
        var loader = new FXMLLoader(VerificacaoRetencao.class.getResource("/View/" + tela + ".fxml"));
        Parent raiz = loader.load();
        janela.setScene(new Scene(raiz, 1120, 760));
        raiz.applyCss();
        raiz.layout();
        return loader;
    }

    private static Parent carregarPerfil(Stage janela) throws Exception {
        var loader = carregar(janela, "DetalhesAdolescenteView");
        ((DetalhesAdolescenteController) loader.getController()).carregarDados(new AdolescenteDAO().buscarResumoDTO(CPF));
        return loader.getRoot();
    }

    private static <T> T fx(Callable<T> operacao) throws Exception {
        var tarefa = new FutureTask<>(operacao);
        Platform.runLater(tarefa);
        return tarefa.get(20, TimeUnit.SECONDS);
    }

    private static void aguardar(BooleanSupplier pronto) throws Exception {
        long fim = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < fim) {
            if (fx(pronto::getAsBoolean)) return;
            Thread.sleep(30);
        }
        throw new AssertionError("Carregamento JavaFX não concluído.");
    }

    private static void entrar(String perfil) throws Exception {
        VerificacaoContas.entrar("retencao-" + perfil, VerificacaoContas.SENHA);
    }

    private static void migrar() throws Exception {
        sql(Files.readString(Path.of("sql/desligamento_institucional.sql")));
    }

    private static String situacao(long cpf) throws SQLException {
        return valor("SELECT status FROM Adolescente WHERE cpf_adolescente=" + cpf);
    }

    private static String valor(String consulta) throws SQLException {
        try (var c = ConnectionFactory.getConnection(); var s = c.createStatement(); var r = s.executeQuery(consulta)) {
            if (!r.next()) throw new AssertionError("A consulta deveria retornar um resultado.");
            return r.getString(1);
        }
    }

    private static void sql(String comando) throws SQLException {
        try (var c = ConnectionFactory.getConnection(); var s = c.createStatement()) { s.execute(comando); }
    }

    private static void recusaSql(String estado, String comando, String mensagem) throws SQLException {
        try { sql(comando); }
        catch (SQLException e) {
            if (!e.getSQLState().startsWith(estado)) throw e;
            verifica(true, mensagem);
            return;
        }
        throw new AssertionError(mensagem);
    }

    private static void recusa(Class<? extends RuntimeException> esperado, Runnable acao, String mensagem) {
        try { acao.run(); }
        catch (RuntimeException e) {
            if (!esperado.isInstance(e)) throw e;
            verifica(true, mensagem);
            return;
        }
        throw new AssertionError(mensagem);
    }

    private static void verifica(boolean ok, String mensagem) {
        if (!ok) throw new AssertionError(mensagem);
        verificacoes++;
        System.out.println("OK: " + mensagem);
    }
}
