package br.edu.unespar.trabalho;

import br.edu.unespar.trabalho.dao.*;
import br.edu.unespar.trabalho.model.*;
import br.edu.unespar.trabalho.service.AcessoNegadoException;
import br.edu.unespar.trabalho.service.AutorizacaoService;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import br.edu.unespar.trabalho.util.Sessao;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static br.edu.unespar.trabalho.VerificacaoContas.SENHA;
import static br.edu.unespar.trabalho.VerificacaoContas.conta;
import static br.edu.unespar.trabalho.VerificacaoContas.entrar;
import static br.edu.unespar.trabalho.model.Operacao.*;

/** Casos adicionais sobre a base isolada da verificação de cadastro profissional. */
final class VerificacaoPermissoesIndividuais {
    private static final long A = 91555555554L;
    private static final long B = 91555555555L;
    private static final long ADOLESCENTE = 91655555550L;
    private static final String EDUCADOR_A = "permissoes-a";
    private static final String EDUCADOR_B = "permissoes-b";
    private static final String ADMIN = "cadastro-admin";
    private static final LocalDate DIA = LocalDate.of(2025, 1, 9);
    private static final EquipeTecnicaDAO CONTAS = new EquipeTecnicaDAO();
    private static int verificacoes;

    public static void main(String[] args) throws Exception {
        if (args.length != 1 || !args[0].equals("--sessao-educador")) throw new IllegalArgumentException();
        entrar(EDUCADOR_A, SENHA);
        if (!AutorizacaoService.pode(FREQUENCIA_EXCLUIR)) throw new AssertionError();
        System.out.println("sessao-pronta");
        if (System.in.read() == -1) return;
        recusa(AcessoNegadoException.class, () -> AutorizacaoService.exigir(FREQUENCIA_EXCLUIR), "sessão anterior à revogação");
        if (Sessao.getUsuarioLogado() != null) throw new AssertionError();
        System.out.println("sessao-revogada");
    }

    static void executar() throws Exception {
        entrar(ADMIN, SENHA);
        var a = conta(A, EDUCADOR_A, NivelAcesso.EDUCADOR);
        a.setCargoFuncao("Educador Social");
        a.setIdentificadorProfissional("000A");
        var b = conta(B, EDUCADOR_B, NivelAcesso.EDUCADOR);
        recusa(AcessoNegadoException.class, () -> CONTAS.inserir(b, Map.of(USUARIO_GERENCIAR, true)), "não concede administração");
        recusa(IllegalArgumentException.class, () -> CONTAS.inserir(b, Map.of(FREQUENCIA_JUSTIFICATIVA_ALTERAR, true)),
                "alteração de justificativa depende da consulta");
        verifica(CONTAS.buscarPorCpf(B) == null, "recusa atômica da criação");
        verifica(CONTAS.inserir(a, Map.of(FREQUENCIA_EXCLUIR, true, ATIVIDADE_CADASTRAR, true)), "cria e personaliza A");
        verifica(CONTAS.inserir(b), "B herda os padrões");
        a = CONTAS.buscarPorCpf(A);
        verifica("000A".equals(a.getIdentificadorProfissional()) && "Educador Social".equals(a.getCargoFuncao()),
                "personalização preserva dados profissionais");
        a.setNomeCompleto("Profissional fictício A atualizado");
        CONTAS.atualizar(a);
        verifica(CONTAS.buscarPorCpf(A).getPermissoesIndividuais().size() == 2, "editar cadastro preserva personalização");

        entrar(EDUCADOR_B, SENHA);
        verifica(!AutorizacaoService.pode(FREQUENCIA_EXCLUIR) && !AutorizacaoService.pode(ATIVIDADE_CADASTRAR),
                "concessão em A não altera B");
        recusa(AcessoNegadoException.class, () -> CONTAS.atualizar(b, Map.of(FREQUENCIA_EXCLUIR, true), 0L),
                "não permite autoconcessão");
        iniciarDadosDeFrequencia();
        testarFrequencia();

        entrar(ADMIN, SENHA);
        testarJustificativaOpcionalEVirada();
        testarRevogacaoEmOutroProcesso();
        a = CONTAS.buscarPorCpf(A);
        var copiaDesatualizada = a;
        CONTAS.atualizar(a, Map.of(ATIVIDADE_CADASTRAR, true), a.getVersaoSessao());
        recusa(IllegalArgumentException.class, () -> CONTAS.atualizar(copiaDesatualizada, Map.of(),
                copiaDesatualizada.getVersaoSessao()), "edição concorrente recusa versão antiga");
        a = CONTAS.buscarPorCpf(A);
        a.setNivelAcesso(NivelAcesso.EQUIPE_TECNICA);
        CONTAS.atualizar(a);
        verifica(CONTAS.buscarPorCpf(A).getPermissoesIndividuais().isEmpty(),
                "trocar perfil limpa personalização e mantém cadastro");
        var tecnica = CONTAS.buscarPorCpf(A);
        CONTAS.atualizar(tecnica, Map.of(SOCIAL_CONSULTAR, false, SOCIAL_ALTERAR, false,
                RELATORIO_CONSULTAR, false, RELATORIO_ALTERAR, false, RELATORIO_EXCLUIR, false,
                RELATORIO_EXPORTAR, false), tecnica.getVersaoSessao());
        entrar(EDUCADOR_A, SENHA);
        recusa(AcessoNegadoException.class, () -> new SituacaoSocialDAO().buscarPorCpf(ADOLESCENTE), "nega ficha revogada");
        recusa(AcessoNegadoException.class, () -> new RelatorioAcompanhamentoDAO().listar(), "nega acesso indireto por relatório");
        var cadastro = new AdolescenteDAO().buscarPorCpf(ADOLESCENTE);
        cadastro.setObservacoes("Observação que não foi solicitada");
        new AdolescenteDAO().salvarCadastroParcial(cadastro, null, null, null, true, false, false, false);
        entrar(ADMIN, SENHA);
        verifica("Observação fictícia".equals(new AdolescenteDAO().buscarPorCpf(ADOLESCENTE).getObservacoes()),
                "edição parcial preserva observações");
        verifica(contar("SELECT count(*) FROM HistoricoPermissaoIndividual WHERE cpf_alvo=" + A) >= 5,
                "grava histórico de concessão, revogação e perfil");
        var semOperacoes = new java.util.EnumMap<Operacao, Boolean>(Operacao.class);
        br.edu.unespar.trabalho.service.PoliticaPermissoes.padrao(NivelAcesso.EDUCADOR).forEach(operacao -> {
            if (operacao != SENHA_PROPRIA_ALTERAR) semOperacoes.put(operacao, false);
        });
        var semTelas = CONTAS.buscarPorCpf(B);
        CONTAS.atualizar(semTelas, semOperacoes, semTelas.getVersaoSessao());
        entrar(EDUCADOR_B, SENHA);
        verifica(Sessao.getUsuarioLogado().getPermissoes().equals(java.util.Set.of(SENHA_PROPRIA_ALTERAR)),
                "conta sem operações mantém a troca da própria senha");
        recusa(AcessoNegadoException.class, () -> AutorizacaoService.exigir(FREQUENCIA_CONSULTAR), "revogação de frequência");
        System.out.println("OK: " + verificacoes + " verificações dirigidas de permissões individuais e frequência.");
    }

    private static void testarJustificativaOpcionalEVirada() throws Exception {
        var membro = CONTAS.buscarPorCpf(B);
        CONTAS.atualizar(membro, Map.of(FREQUENCIA_JUSTIFICATIVA_CONSULTAR, true,
                FREQUENCIA_JUSTIFICATIVA_ALTERAR, true), membro.getVersaoSessao());
        entrar(EDUCADOR_B, SENHA);
        var dao = new FrequenciaDAO();
        LocalDate diaJustificado = DIA.plusDays(4);
        var falta = dao.listar(ADOLESCENTE, diaJustificado, diaJustificado).getFirst();
        verifica("Justificativa fictícia privada".equals(falta.getObservacoes()), "concessão permite consultar a justificativa");
        falta.setObservacoes("Justificativa fictícia corrigida");
        verifica(dao.atualizar(falta), "concessão permite editar justificativa existente");

        var janeiro = frequencia(11, LocalDate.of(2025, 1, 31), StatusPresenca.FALTA_INJUSTIFICADA, 0);
        var fevereiro = frequencia(11, LocalDate.of(2025, 2, 3), StatusPresenca.FALTA_INJUSTIFICADA, 0);
        verifica(dao.registrar(janeiro) && dao.registrar(fevereiro), "lança faltas na virada do mês");
        entrar(ADMIN, SENHA);
        verifica(new AdolescenteDAO().buscarPorCpf(ADOLESCENTE).getStatus() == StatusAdolescente.EM_DESCUMPRIMENTO,
                "mantém regra das faltas na virada");
        entrar(EDUCADOR_B, SENHA);
        var depois = frequencia(11, LocalDate.of(2025, 2, 20), StatusPresenca.FALTA_INJUSTIFICADA, 0);
        verifica(dao.atualizar(fevereiro, depois), "corrige falta que compunha a virada");
        entrar(ADMIN, SENHA);
        verifica(new AdolescenteDAO().buscarPorCpf(ADOLESCENTE).getStatus() == StatusAdolescente.ATIVO,
                "correção recompõe a situação pelo mês anterior e pelo destino");
    }

    private static void iniciarDadosDeFrequencia() throws Exception {
        try (var conexao = ConnectionFactory.getConnection(); var s = conexao.createStatement()) {
            s.execute("""
                    INSERT INTO Pessoa(cpf,nome_completo,data_nascimento,contato)
                    VALUES(91655555550,'Adolescente fictício da frequência','2010-01-01','43900001234');
                    INSERT INTO Adolescente(cpf_adolescente,naturalidade,cor_raca,status,observacoes)
                    VALUES(91655555550,'Apucarana','Parda','ATIVO','Observação fictícia');
                    INSERT INTO Atividade(id_atividade,nome_atividade,carga_horaria)
                    VALUES(11,'Atividade fictícia',4),(12,'Outra fictícia',6);
                    INSERT INTO MedidaSocioeducativa(id_medida,reincidencia,tipo_medida,data_inicio,duracao_horas,cpf_adolescente)
                    VALUES(21,false,'PSC','2025-01-01',50,91655555550);
                    INSERT INTO MedidaSocioeducativa(id_medida,reincidencia,tipo_medida,data_inicio,duracao_meses,cpf_adolescente)
                    VALUES(22,false,'LA','2025-01-11',6,91655555550);
                    """);
        }
    }

    private static void testarFrequencia() throws Exception {
        var dao = new FrequenciaDAO();
        var medidas = new MedidaSocioeducativaDAO();
        var elegiveis = medidas.listarElegiveisParaFrequencia(ADOLESCENTE, DIA);
        verifica(elegiveis.size() == 1 && elegiveis.getFirst().getIdMedida() == 21
                && elegiveis.getFirst().getHistoricoInfracional() == null, "só consulta medida vigente com projeção mínima");
        recusa(AcessoNegadoException.class, () -> medidas.listarPorAdolescente(ADOLESCENTE), "nega prontuário de medidas");
        recusa(AcessoNegadoException.class, () -> new AtividadeDAO().inserir(new Atividade()), "criação de atividade depende de concessão");
        var presenca = frequencia(11, DIA, StatusPresenca.PRESENTE, 4);
        verifica(dao.registrar(presenca), "Educador registra PSC sem Agenda");
        recusa(IllegalArgumentException.class, () -> dao.registrar(presenca), "recusa duplicidade");
        var outro = frequencia(12, DIA.plusDays(1), StatusPresenca.PRESENTE, 21);
        verifica(dao.registrar(outro), "registra outra presença");
        recusa(IllegalArgumentException.class, () -> dao.atualizar(presenca, frequencia(11, DIA.plusDays(1),
                StatusPresenca.PRESENTE, 4)), "recusa excesso no dia de destino");
        verifica(dao.atualizar(presenca, frequencia(12, DIA.plusDays(2), StatusPresenca.PRESENTE, 4)),
                "corrige data e atividade sem excluir");
        verifica(medidas.consultarHorasDaMedida(21, DIA.plusDays(2)) == 25, "preserva total PSC");
        var la = frequencia(11, DIA.plusDays(2), StatusPresenca.PRESENTE, 1);
        la.setIdMedida(22);
        recusa(IllegalArgumentException.class, () -> dao.registrar(la), "LA continua sem contabilizar horas de PSC");
        la.setHorasCumpridas(0);
        verifica(dao.registrar(la), "presença vinculada à LA continua disponível");

        var falta = frequencia(12, DIA.plusDays(3), StatusPresenca.FALTA_JUSTIFICADA, 0);
        falta.setObservacoes("Justificativa fictícia privada");
        verifica(dao.registrar(falta), "Educador registra falta justificada");
        var leitura = dao.listar(ADOLESCENTE, falta.getDataPresenca(), falta.getDataPresenca()).getFirst();
        verifica(leitura.getObservacoes() == null, "justificativa fica oculta");
        var mudanca = frequencia(12, DIA.plusDays(4), StatusPresenca.FALTA_JUSTIFICADA, 0);
        verifica(dao.atualizar(leitura, mudanca), "correção preserva justificativa oculta");
        mudanca.setObservacoes("");
        recusa(AcessoNegadoException.class, () -> dao.atualizar(mudanca), "não apaga justificativa sem concessão");
        recusa(AcessoNegadoException.class, () -> dao.excluir(mudanca), "B não exclui");
        entrar(EDUCADOR_A, SENHA);
        var atividade = new Atividade();
        atividade.setNomeAtividade("Atividade autorizada");
        atividade.setCargaHoraria(2);
        verifica(new AtividadeDAO().inserir(atividade), "A cadastra atividade");
        recusa(AcessoNegadoException.class, () -> new AtividadeDAO().atualizar(atividade), "cadastrar não concede editar catálogo");
        verifica(dao.excluir(outro), "A exclui com concessão");
        verifica(contar("SELECT count(*) FROM HistoricoCorrecaoFrequencia WHERE cpf_ator=" + B) == 2,
                "correções registram autoria sem alterar a estrutura do lançamento");
        entrar(ADMIN, SENHA);
        verifica("Justificativa fictícia privada".equals(
                dao.listar(ADOLESCENTE, mudanca.getDataPresenca(), mudanca.getDataPresenca()).getFirst().getObservacoes()),
                "texto da justificativa permanece íntegro");
    }

    private static void testarRevogacaoEmOutroProcesso() throws Exception {
        var java = Path.of(System.getProperty("java.home"), "bin", "java.exe");
        var processo = new ProcessBuilder(java.toString(), "--module-path", System.getProperty("jdk.module.path"),
                "--add-modules", "javafx.controls,javafx.fxml", "-cp", System.getProperty("java.class.path"),
                VerificacaoPermissoesIndividuais.class.getName(), "--sessao-educador")
                .redirectErrorStream(true).start();
        try (var linhas = processo.inputReader()) {
            verifica("sessao-pronta".equals(CompletableFuture.supplyAsync(linhas.lines()::findFirst).get(20, TimeUnit.SECONDS).orElse("")),
                    "segundo processo autenticado");
            var alvo = CONTAS.buscarPorCpf(A);
            CONTAS.atualizar(alvo, Map.of(), alvo.getVersaoSessao());
            processo.getOutputStream().write('\n');
            processo.getOutputStream().flush();
            verifica(processo.waitFor(20, TimeUnit.SECONDS) && processo.exitValue() == 0
                    && "sessao-revogada".equals(linhas.readLine()), "restauração dos padrões invalida sessão em outro processo");
        } finally {
            if (processo.isAlive()) processo.destroyForcibly();
        }
    }

    private static Frequencia frequencia(int atividade, LocalDate data, StatusPresenca status, int horas) {
        var frequencia = new Frequencia();
        frequencia.setCpfAdolescente(ADOLESCENTE);
        frequencia.setIdAtividade(atividade);
        frequencia.setDataPresenca(data);
        frequencia.setStatusPresenca(status);
        frequencia.setIdMedida(21);
        frequencia.setHorasCumpridas(horas);
        return frequencia;
    }

    private static int contar(String sql) throws Exception {
        try (var conexao = ConnectionFactory.getConnection(); var s = conexao.createStatement(); var r = s.executeQuery(sql)) {
            r.next();
            return r.getInt(1);
        }
    }

    private static void recusa(Class<? extends RuntimeException> tipo, Runnable acao, String mensagem) {
        try { acao.run(); }
        catch (RuntimeException erro) {
            if (!tipo.isInstance(erro)) throw erro;
            verificacoes++;
            return;
        }
        throw new AssertionError(mensagem);
    }

    private static void verifica(boolean condicao, String mensagem) {
        if (!condicao) throw new AssertionError(mensagem);
        verificacoes++;
    }
}
