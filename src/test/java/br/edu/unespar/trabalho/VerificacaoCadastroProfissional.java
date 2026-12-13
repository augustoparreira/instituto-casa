package br.edu.unespar.trabalho;

import br.edu.unespar.trabalho.dao.EquipeTecnicaDAO;
import br.edu.unespar.trabalho.model.EquipeTecnica;
import br.edu.unespar.trabalho.model.NivelAcesso;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.Sessao;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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
        executarSql("sql/usuarios_seguranca.sql");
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
        executarSql(MIGRACAO);
    }

    private static void testarInterface() throws Exception {
        Platform.startup(() -> {});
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
            return null;
        });
        try {
            Platform.runLater(teste);
            teste.get(30, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
        String relatorios = Files.readString(Path.of("src/main/resources/View/RelatoriosView.fxml"));
        verifica(!relatorios.contains("#exportarTexto") && relatorios.contains("#imprimirRelatorio"),
                "tela sem ação TXT e com ação de impressão/PDF");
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
