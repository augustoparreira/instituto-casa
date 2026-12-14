package br.edu.unespar.trabalho.controller;

import static br.edu.unespar.trabalho.service.AutorizacaoService.*;
import static br.edu.unespar.trabalho.model.Operacao.*;
import br.edu.unespar.trabalho.dao.AdolescenteDAO;
import br.edu.unespar.trabalho.model.FrequenciaMensalDTO;
import br.edu.unespar.trabalho.dao.ComposicaoFamiliarDAO;
import br.edu.unespar.trabalho.dao.DesligamentoInstitucionalDAO;
import br.edu.unespar.trabalho.dao.EquipeTecnicaDAO;
import br.edu.unespar.trabalho.dao.FrequenciaDAO;
import br.edu.unespar.trabalho.dao.MedidaSocioeducativaDAO;
import br.edu.unespar.trabalho.dao.PIADAO;
import br.edu.unespar.trabalho.dao.PerfilAdolescenteDAO;
import br.edu.unespar.trabalho.dao.ResponsavelDAO;
import br.edu.unespar.trabalho.dao.SaudeDAO;
import br.edu.unespar.trabalho.dao.SituacaoSocialDAO;
import br.edu.unespar.trabalho.model.Adolescente;
import br.edu.unespar.trabalho.model.AdolescenteDTO;
import br.edu.unespar.trabalho.model.EducacaoTrabalho;
import br.edu.unespar.trabalho.model.ComposicaoFamiliar;
import br.edu.unespar.trabalho.model.DesligamentoInstitucional;
import br.edu.unespar.trabalho.model.EquipeTecnica;
import br.edu.unespar.trabalho.model.EquipeTecnicaDTO;
import br.edu.unespar.trabalho.model.Frequencia;
import br.edu.unespar.trabalho.model.MedidaSocioeducativa;
import br.edu.unespar.trabalho.model.PIA;
import br.edu.unespar.trabalho.model.Responsavel;
import br.edu.unespar.trabalho.model.Saude;
import br.edu.unespar.trabalho.model.SituacaoSocial;
import br.edu.unespar.trabalho.model.StatusPresenca;
import br.edu.unespar.trabalho.model.TipoMedida;
import br.edu.unespar.trabalho.util.DatasFormulario;
import br.edu.unespar.trabalho.util.ConsultaInterface;
import br.edu.unespar.trabalho.util.Formatadores;
import br.edu.unespar.trabalho.util.MascarasFormulario;
import br.edu.unespar.trabalho.util.ValidacaoFormulario;
import br.edu.unespar.trabalho.util.IdUtil;
import br.edu.unespar.trabalho.util.NavegacaoUtil;
import br.edu.unespar.trabalho.util.Sessao;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.stage.Stage;
import java.time.YearMonth;
import br.edu.unespar.trabalho.dao.EducacaoTrabalhoDAO;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

import java.io.File;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Controla o perfil do adolescente, suas medidas, frequências, PIA e vínculos familiares.
 */
public class DetalhesAdolescenteController {

    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private Label lblNome;
    @FXML private Label lblCpf;
    @FXML private Label lblStatus;
    @FXML private Label lblTipoMedida;
    @FXML private Label lblResponsavel;
    @FXML private Label lblPorcentagem;
    @FXML private Label lblHoras;

    @FXML private Label lblInfoNome;
    @FXML private Label lblInfoCpf;
    @FXML private Label lblInfoNascimento;
    @FXML private Label lblInfoGenero;
    @FXML private Label lblInfoBairro;
    @FXML private Label lblInfoStatus;

    @FXML private Button btnAbaDados;
    @FXML private Button btnAbaMedida;
    @FXML private Button btnAbaFrequencia;
    @FXML private Button btnAbaPia;
    @FXML private Button btnAbaFamilia;

    @FXML private VBox paneDados;
    @FXML private Label lblCarregamentoPerfil;
    @FXML private VBox paneMedida;
    @FXML private VBox paneFrequencia, conteudoFrequencia;
    @FXML private Label lblCarregamentoFrequencia;
    @FXML private VBox panePia;
    @FXML private VBox paneFamilia;

    @FXML private VBox boxMedidaCadastrada;
    @FXML private VBox boxMedidaForm;
    @FXML private Label lblMedidaTipo;
    @FXML private Label lblMedidaInicio;
    @FXML private Label lblMedidaDuracao;
    @FXML private Label lblMedidaReincidencia;
    @FXML private Label lblMedidaHistorico;

    @FXML private ComboBox<TipoMedida> cmbTipoMedida;
    @FXML private DatePicker dpInicioMedida;
    @FXML private Label lblDuracaoForm;
    @FXML private TextField txtDuracao;
    @FXML private CheckBox chkReincidencia;
    @FXML private TextArea txtHistorico;
    private String historicoMedidaOriginal;
    @FXML private Button btnEditarMedida, btnDefinirReferencia;

    @FXML private Label lblTecnicoAtual;
    @FXML private ComboBox<EquipeTecnica> cmbTecnico;

    @FXML private Label lblFreqPresencas;
    @FXML private Label lblFreqFaltas;
    @FXML private Label lblFreqHoras;
    @FXML private Label lblFreqMeses;
    @FXML private VBox cardFreqHoras;
    @FXML private VBox cardFreqMeses;
    @FXML private Label lblFreqPercentual;
    @FXML private ListView<Frequencia> listaFrequenciaPerfil;
    @FXML private Button btnCorrigirFrequencia;
    @FXML private ComboBox<MedidaSocioeducativa> cmbMedidaFrequenciaGeral;
    @FXML private VBox boxFrequenciaGeral;
    private List<MedidaSocioeducativa> medidasFrequenciaGeral = List.of();
    private List<Frequencia> registrosFrequenciaGeral = List.of();

    @FXML private Label lblPiaStatus;

    @FXML private VBox boxResponsaveis;
    @FXML private VBox boxComposicao;
    @FXML private VBox boxSocialVazio;
    @FXML private GridPane gridSocial;
    @FXML private Button btnEditarSocial;
    @FXML private Label lblSocBairro;
    @FXML private Label lblSocRenda;
    @FXML private Label lblSocBeneficios;
    @FXML private Label lblSocCras;
    @FXML private Label lblSocNis;
    @FXML private Label lblSocUbs;
    @FXML private Label lblSocEndereco;
    @FXML private Label lblSocTelefone;
    private final AdolescenteDAO adolescenteDAO = new AdolescenteDAO();
    private final MedidaSocioeducativaDAO medidaDAO = new MedidaSocioeducativaDAO();
    private final PerfilAdolescenteDAO perfilDAO = new PerfilAdolescenteDAO();
    private final EquipeTecnicaDAO equipeDAO = new EquipeTecnicaDAO();
    private final FrequenciaDAO frequenciaDAO = new FrequenciaDAO();
    private final PIADAO piaDAO = new PIADAO();
    private final ResponsavelDAO responsavelDAO = new ResponsavelDAO();
    private final ComposicaoFamiliarDAO composicaoDAO = new ComposicaoFamiliarDAO();
    private final SituacaoSocialDAO situacaoSocialDAO = new SituacaoSocialDAO();
    private final SaudeDAO saudeDAO = new SaudeDAO();
    private final DesligamentoInstitucionalDAO desligamentoDAO = new DesligamentoInstitucionalDAO();
    @FXML private VBox boxRetencao;
    @FXML private Label lblRetencao, lblMedidaVigenteRetencao;
    @FXML private Button btnDesligar, btnCorrigirDesligamento, btnRegistrarRetorno, btnHistoricoDesligamento;
    private DesligamentoInstitucionalDAO.Situacao situacaoRetencao;
    private long geracaoRetencao;

    /** Limite de 1.000 caracteres por campo textual do PIA, conforme o DDL ajustado. */

    @FXML private Label lblInfoIdade, lblInfoAniversario, lblInfoNaturalidade, lblInfoCorRaca;
    @FXML private Label lblInfoTelefone, lblInfoEmail, lblInfoEstuda, lblInfoEscola, lblInfoSerie;
    @FXML private Label lblInfoTrabalha, lblInfoLocalTrabalho, lblInfoFuncao, lblInfoVinculo;
    @FXML private Label lblInfoUbs, lblInfoUsoSpa, lblInfoSubstancias, lblInfoImm;
    @FXML private Label lblInfoValeTransporte, lblInfoObservacoes;
    @FXML private ComboBox<MedidaSocioeducativa> cmbMedidaPerfil;
    @FXML private DatePicker dpFimMedida, dpMesFrequencia;
    private Integer idMedidaEdicao;
    private long cpfAtual;
    private AdolescenteDTO jovemAtual;
    @FXML private CheckBox chkEnvioPia;
    private boolean piaEnviadoAtual;
    private final java.util.Set<VBox> abasCarregadas = new java.util.HashSet<>();
    private Saude saudePerfil;
    private boolean atualizandoMedidas;
    private long geracaoFrequencia;
    private javafx.concurrent.Task<DadosFrequencia> cargaFrequencia;

    @FXML
    public void initialize() {
        exigir(ADOLESCENTE_CONSULTAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnAbaPia,PIA_CONSULTAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnAbaMedida,MEDIDA_CONSULTAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnAbaFrequencia,FREQUENCIA_CONSULTAR);
        alternar(btnAbaFamilia, pode(FAMILIA_CONSULTAR) || pode(SOCIAL_CONSULTAR) || pode(SAUDE_CONSULTAR));
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnCorrigirFrequencia,FREQUENCIA_EDITAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnDefinirReferencia, REFERENCIA_DEFINIR);
        btnEditarMedida.setText(pode(MEDIDA_ENCERRAR) ? "Editar / encerrar" : "Editar medida");
        dpFimMedida.setDisable(!pode(MEDIDA_ENCERRAR));
        txtHistorico.setDisable(!pode(SIGILOSO_ALTERAR));
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnEditarSocial, SOCIAL_ALTERAR);
        dpMesFrequencia.setValue(LocalDate.now().withDayOfMonth(1));
        btnCorrigirFrequencia.disableProperty().bind(listaFrequenciaPerfil.getSelectionModel().selectedItemProperty().isNull());
        listaFrequenciaPerfil.setPlaceholder(textoVazio("Nenhum lançamento neste mês. Dias sem lançamento não são faltas."));
        listaFrequenciaPerfil.setCellFactory(lista -> new ListCell<>() {
            @Override
            protected void updateItem(Frequencia frequencia, boolean vazio) {
                super.updateItem(frequencia, vazio);
                setText(vazio || frequencia == null ? null : frequencia.getDataPresenca().format(FORMATO_DATA)
                        + " · " + frequencia + "\n" + Formatadores.textoOuTraco(frequencia.getObservacoes())
                        + (frequencia.getIdMedida() == null && frequencia.getHorasContabilizadas() > 0
                        ? " · Horas sem vínculo com PSC: revise." : ""));
            }
        });
        cmbMedidaPerfil.valueProperty().addListener((o,a,b)-> {
            if (atualizandoMedidas) return;
            exibirMedidaSelecionada();
            if (b!=null && b.getDataFim()!=null && !pode(MEDIDA_ENCERRAR)) cancelarMedida();
        });
        cmbMedidaFrequenciaGeral.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(MedidaSocioeducativa medida,boolean vazio) {
                super.updateItem(medida,vazio);
                setText(medida==null ? "Medidas vigentes (LA e PSC)" : medida.toString());
            }
        });
        cmbMedidaFrequenciaGeral.valueProperty().addListener((o,a,b)->exibirFrequenciaGeral());
        cmbTipoMedida.setItems(FXCollections.observableArrayList(TipoMedida.values()));

        DatasFormulario.configurarDigitacao(dpInicioMedida);
        DatasFormulario.configurarDigitacao(dpFimMedida);
        DatasFormulario.configurar(dpMesFrequencia);
        ValidacaoFormulario.limitarInteiro(txtDuracao,Integer.MAX_VALUE,"Duração");
        ValidacaoFormulario.limitarTexto(txtHistorico,256,"Histórico infracional");


        cmbTecnico.setConverter(new StringConverter<>() {
            @Override
            public String toString(EquipeTecnica t) {
                if (t == null) return "";
                String cargo = t.getCargoFuncao() != null ? " (" + t.getCargoFuncao() + ")" : "";
                return t.getNomeCompleto() + cargo;
            }

            @Override
            public EquipeTecnica fromString(String texto) {
                return null;
            }
        });
    }


    static void abrirPerfil(Stage stage, AdolescenteDTO jovem) throws java.io.IOException {
        FXMLLoader loader = new FXMLLoader(DetalhesAdolescenteController.class.getResource("/View/DetalhesAdolescenteView.fxml"));
        Parent raiz = loader.load();
        DetalhesAdolescenteController controller = loader.getController();
        controller.prepararPerfil(jovem);
        NavegacaoUtil.trocarRaiz(stage,raiz,"Instituto C.A.S.A. - Perfil de "+jovem.getNome());
        controller.carregarDadosEmSegundoPlano();
    }

    public void carregarDados(AdolescenteDTO jovem) {
        exigir(ADOLESCENTE_CONSULTAR);
        if (jovem==null) return;
        prepararPerfil(jovem);
        try { exibirDadosPessoais(consultarDadosPessoais(cpfAtual)); }
        catch (RuntimeException e) { erroBanco(e); }
        carregarRetencao();
    }

    private void prepararPerfil(AdolescenteDTO jovem) {
        abasCarregadas.clear();
        geracaoFrequencia++;
        cargaFrequencia = null;
        conteudoFrequencia.setDisable(true);
        alternar(conteudoFrequencia,false);
        alternar(lblCarregamentoFrequencia,false);
        saudePerfil = null;
        jovemAtual = jovem;
        cpfAtual = Long.parseLong(jovem.getCpf().replaceAll("\\D", ""));

        lblNome.setText(jovem.getNome());
        lblCpf.setText(jovem.getCpf());
        lblStatus.setText(jovem.getStatus());
        lblTipoMedida.setText(jovem.getMedida());
        lblResponsavel.setText("Técnico de referência: " + jovem.getTecnico());
        lblPorcentagem.setText((int) (jovem.getProgresso() * 100) + "%");
        lblHoras.setText(jovem.getTextoProgresso());

        lblInfoNome.setText(jovem.getNome());
        lblInfoCpf.setText(jovem.getCpf());
        lblInfoNascimento.setText(jovem.getDataNascimento());
        lblInfoGenero.setText(jovem.getGenero());
        lblInfoBairro.setText(jovem.getBairro());
        lblInfoStatus.setText(jovem.getStatus());

    }

    private void carregarDadosEmSegundoPlano() {
        carregarRetencao();
        long cpf = cpfAtual;
        paneDados.setDisable(true);
        var abas = List.of(btnAbaMedida,btnAbaFrequencia,btnAbaPia,btnAbaFamilia);
        abas.forEach(botao -> botao.setDisable(true));
        lblCarregamentoPerfil.setText("Carregando dados pessoais…");
        alternar(lblCarregamentoPerfil,true);
        br.edu.unespar.trabalho.util.ConsultaInterface.iniciar(lblNome,() -> consultarDadosPessoais(cpf),dados -> {
            exibirDadosPessoais(dados);
            alternar(lblCarregamentoPerfil,false);
            paneDados.setDisable(false);
            abas.forEach(botao -> botao.setDisable(false));
        },falha -> lblCarregamentoPerfil.setText("Não foi possível carregar os dados. Volte à lista e tente novamente."));
    }

    private DadosPessoais consultarDadosPessoais(long cpf) {
        var cadastro = adolescenteDAO.buscarPorCpf(cpf);
        if (cadastro==null) throw new IllegalArgumentException("Adolescente não encontrado.");
        var estudo = pode(EDUCACAO_CONSULTAR) ? new EducacaoTrabalhoDAO().buscarPorCpf(cpf) : null;
        boolean acessoSaude = pode(SAUDE_CONSULTAR);
        Saude saude = acessoSaude ? saudeDAO.buscarPorCpf(cpf) : null;
        return new DadosPessoais(cadastro,estudo,saude,acessoSaude,pode(SIGILOSO_CONSULTAR));
    }

    private record DadosPessoais(Adolescente cadastro, EducacaoTrabalho estudo,
                                Saude saude, boolean acessoSaude, boolean acessoObservacoes) { }

    private void exibirDadosPessoais(DadosPessoais dados) {
        var cadastro = dados.cadastro();
        var estudo = dados.estudo();
        var saude = dados.saude();
        boolean acessoSaude = dados.acessoSaude();
        saudePerfil = saude;
        lblInfoNome.setText(Formatadores.textoOuTraco(cadastro.getNomeCompleto()));
        lblInfoCpf.setText(cadastro.getCpfFormatado());
        lblInfoNascimento.setText(Formatadores.dataCurta(cadastro.getDataNascimento()));
        lblInfoGenero.setText(Formatadores.textoOuTraco(cadastro.getGenero()));
        lblInfoBairro.setText(Formatadores.textoOuTraco(cadastro.getBairro()));
        lblInfoStatus.setText(cadastro.getStatus().getDescricao());
        lblInfoIdade.setText(cadastro.getIdade()+" anos");
        lblInfoAniversario.setText(cadastro.getDataNascimento().format(DateTimeFormatter.ofPattern("dd/MM")));
        lblInfoNaturalidade.setText(Formatadores.textoOuTraco(cadastro.getNaturalidade()));
        lblInfoCorRaca.setText(Formatadores.textoOuTraco(cadastro.getCorRaca()));
        lblInfoTelefone.setText(Formatadores.textoOuTraco(cadastro.getContato()));
        lblInfoEmail.setText(Formatadores.textoOuTraco(cadastro.getEmail()));
        lblInfoEstuda.setText(estudo!=null && estudo.isEstuda()?"Sim":"Não");
        lblInfoEscola.setText(estudo!=null && estudo.isEstuda()?Formatadores.textoOuTraco(estudo.getEscola()):"—");
        lblInfoSerie.setText(estudo!=null && estudo.isEstuda()?Formatadores.textoOuTraco(estudo.getSerie()):"—");
        lblInfoTrabalha.setText(estudo!=null && estudo.isTrabalha()?"Sim":"Não");
        lblInfoLocalTrabalho.setText(estudo!=null && estudo.isTrabalha()?Formatadores.textoOuTraco(estudo.getLocalTrabalho()):"—");
        lblInfoFuncao.setText(estudo!=null && estudo.isTrabalha()?Formatadores.textoOuTraco(estudo.getFuncao()):"—");
        lblInfoVinculo.setText(estudo!=null && estudo.isTrabalha()?Formatadores.textoOuTraco(estudo.getVinculoEmpregaticio()):"—");
        lblInfoUbs.setText(!acessoSaude?"Acesso restrito":saude==null?"—":Formatadores.textoOuTraco(saude.getUbsReferencia()));
        lblInfoUsoSpa.setText(!acessoSaude?"Acesso restrito":saude!=null && saude.isUsoSpa()?"Sim":"Não");
        lblInfoSubstancias.setText(!acessoSaude?"Acesso restrito":saude!=null && saude.isUsoSpa()
                ?Formatadores.textoOuTraco(saude.getSubstanciasUtilizadas()):"—");
        lblInfoImm.setText(cadastro.isImm()?"Sim":"Não");
        lblInfoValeTransporte.setText(cadastro.isValeTransporte()?"Sim":"Não");
        lblInfoObservacoes.setText(dados.acessoObservacoes()
                ?Formatadores.textoOuTraco(cadastro.getObservacoes()):"Acesso restrito");
        for (VBox painel : List.of(paneMedida, paneFrequencia, panePia, paneFamilia))
            if (painel.isVisible()) carregarAba(painel);
    }

    private void carregarAbaMedida() {
        var anterior=cmbMedidaPerfil.getValue();
        var medidas=medidaDAO.listarPorAdolescente(cpfAtual);
        atualizandoMedidas = true;
        try {
            cmbMedidaPerfil.setItems(FXCollections.observableArrayList(medidas));
            cmbMedidaPerfil.setValue(medidas.stream().filter(m->anterior!=null && m.getIdMedida()==anterior.getIdMedida()).findFirst().orElse(medidas.isEmpty()?null:medidas.getFirst()));
        } finally {
            atualizandoMedidas = false;
        }
        alternar(boxMedidaForm,medidas.isEmpty());
        alternar(boxMedidaCadastrada,!medidas.isEmpty());
        exibirMedidaSelecionada();

        boolean defineReferencia = pode(REFERENCIA_DEFINIR);
        cmbTecnico.setDisable(!defineReferencia);
        if (!defineReferencia) {
            lblTecnicoAtual.setText(jovemAtual.getTecnico());
            return;
        }
        cmbTecnico.setItems(FXCollections.observableArrayList(equipeDAO.listarParaReferencia()));
        Long cpfReferencia = perfilDAO.buscarCpfTecnicoReferencia(cpfAtual);
        EquipeTecnica atual = null;
        if (cpfReferencia != null) {
            for (EquipeTecnica t : cmbTecnico.getItems()) {
                if (t.getCpf() == cpfReferencia) {
                    atual = t;
                    break;
                }
            }
        }
        lblTecnicoAtual.setText(atual != null ? atual.getNomeCompleto() : "Sem técnico vinculado");
        cmbTecnico.setValue(atual);
    }

    private void exibirMedidaSelecionada() {
        var m=cmbMedidaPerfil.getValue();
        boolean editavel = m!=null && pode(MEDIDA_EDITAR) && (m.getDataFim()==null || pode(MEDIDA_ENCERRAR));
        btnEditarMedida.setVisible(editavel);
        btnEditarMedida.setManaged(editavel);
        if (m==null) return;
        lblMedidaTipo.setText(m.getTipoMedida().getDescricao());
        lblMedidaInicio.setText(m.getDataInicio().format(FORMATO_DATA)+(m.getDataFim()==null?"":" · encerrada em "+m.getDataFim().format(FORMATO_DATA)));
        lblMedidaDuracao.setText(m.isPSC()
                ? (pode(HORAS_PSC_CONSULTAR)
                    ? medidaDAO.consultarHorasDaMedida(m.getIdMedida(),LocalDate.now())+" de "+m.getDuracaoHoras()+" horas cumpridas"
                    : m.getDuracaoHoras()+" horas previstas")
                : m.getDuracaoMeses()+" meses");
        lblMedidaReincidencia.setText(m.isReincidencia()?"Sim":"Não"); lblMedidaHistorico.setText(Formatadores.textoOuTraco(m.getHistoricoInfracional()));
    }

    @FXML public void novaMedida() {
        exigir(MEDIDA_CADASTRAR);
        historicoMedidaOriginal = "";
        idMedidaEdicao=null; cmbTipoMedida.setValue(null); dpInicioMedida.setValue(null); dpFimMedida.setValue(null);
        txtDuracao.clear(); txtHistorico.clear(); chkReincidencia.setSelected(false); alternar(boxMedidaForm,true);
    }
    @FXML public void editarMedida() {
        var m=cmbMedidaPerfil.getValue();
        if (m==null || !pode(MEDIDA_EDITAR) || (m.getDataFim()!=null && !pode(MEDIDA_ENCERRAR))) return;
        idMedidaEdicao=m.getIdMedida(); cmbTipoMedida.setValue(m.getTipoMedida());
        dpInicioMedida.setValue(m.getDataInicio()); dpFimMedida.setValue(m.getDataFim());
        txtDuracao.setText(String.valueOf(m.isPSC()?m.getDuracaoHoras():m.getDuracaoMeses()));
        historicoMedidaOriginal = java.util.Objects.toString(m.getHistoricoInfracional(), "");
        txtHistorico.setText(historicoMedidaOriginal); chkReincidencia.setSelected(m.isReincidencia()); alternar(boxMedidaForm,true);
    }
    @FXML public void cancelarMedida() { idMedidaEdicao=null; alternar(boxMedidaForm,cmbMedidaPerfil.getItems().isEmpty()); }

    @FXML public void editarCadastro() {
        try {
            FXMLLoader loader=new FXMLLoader(getClass().getResource("/View/CadastroAdolescenteView.fxml"));
            Parent root=loader.load(); CadastroAdolescenteController controller=loader.getController();
            controller.carregarParaEdicao(cpfAtual);
            NavegacaoUtil.trocarRaiz((Stage)lblNome.getScene().getWindow(),root,"Instituto C.A.S.A. - Editar cadastro");
        } catch(Exception e) { e.printStackTrace(); mostrarAlerta(Alert.AlertType.ERROR,"Erro ao abrir cadastro",e.getMessage()); }
    }
    @FXML public void abrirFrequenciaMensal(ActionEvent e) { NavegacaoUtil.mudarTela(e,"/View/FrequenciaView.fxml","Frequência mensal"); }

    private void recarregarPerfil() {
        try {
            carregarDados(adolescenteDAO.buscarResumoDTO(cpfAtual));
        } catch (RuntimeException e) {
            erroBanco(e);
        }
    }

    @FXML
    public void mostrarAba(ActionEvent event) {
        Object origem = event.getSource();
        if (origem == btnAbaMedida) exigir(MEDIDA_CONSULTAR);
        if (origem == btnAbaFrequencia) exigir(FREQUENCIA_CONSULTAR);
        if (origem == btnAbaPia) exigir(PIA_CONSULTAR);
        if (origem == btnAbaFamilia && !pode(SOCIAL_CONSULTAR) && !pode(SAUDE_CONSULTAR)) exigir(FAMILIA_CONSULTAR);
        if (origem == btnAbaDados) ativarAba(btnAbaDados, paneDados);
        else if (origem == btnAbaMedida) ativarAba(btnAbaMedida, paneMedida);
        else if (origem == btnAbaFrequencia) ativarAba(btnAbaFrequencia, paneFrequencia);
        else if (origem == btnAbaPia) ativarAba(btnAbaPia, panePia);
        else if (origem == btnAbaFamilia) ativarAba(btnAbaFamilia, paneFamilia);
    }

    private void carregarAba(VBox painel) {
        if (jovemAtual==null || painel==paneDados || abasCarregadas.contains(painel)) return;
        if (painel==paneFrequencia) {
            iniciarFrequencia();
            return;
        }
        if (painel==paneMedida) carregarAbaMedida();
        else if (painel==panePia) carregarAbaPia();
        else if (painel==paneFamilia) carregarAbaFamilia();
        abasCarregadas.add(painel);
    }

    private void ativarAba(Button botaoAtivo, VBox painelAtivo) {
        if (painelAtivo!=paneFrequencia) {
            try { carregarAba(painelAtivo); }
            catch (RuntimeException e) { erroBanco(e); return; }
        }
        for (VBox painel : new VBox[]{paneDados, paneMedida, paneFrequencia, panePia, paneFamilia}) {
            alternar(painel, painel == painelAtivo);
        }
        for (Button botao : new Button[]{btnAbaDados, btnAbaMedida, btnAbaFrequencia, btnAbaPia, btnAbaFamilia}) {
            botao.getStyleClass().remove("tab-btn-active");
            if (!botao.getStyleClass().contains("tab-btn")) {
                botao.getStyleClass().add("tab-btn");
            }
        }
        botaoAtivo.getStyleClass().remove("tab-btn");
        botaoAtivo.getStyleClass().add("tab-btn-active");
        if (painelAtivo==paneFrequencia) carregarAba(painelAtivo);
    }

    private void alternar(Node caixa, boolean mostrar) {
        caixa.setVisible(mostrar);
        caixa.setManaged(mostrar);
    }

    @FXML
    public void tipoMedidaSelecionado() {
        TipoMedida tipo = cmbTipoMedida.getValue();
        if (tipo == TipoMedida.PSC) {
            lblDuracaoForm.setText("DURAÇÃO EM HORAS *");
            txtDuracao.setPromptText("Ex.: 120");
        } else if (tipo == TipoMedida.LA) {
            lblDuracaoForm.setText("DURAÇÃO EM MESES *");
            txtDuracao.setPromptText("Ex.: 12");
        }
    }

    @FXML
    public void salvarMedida() {
        try { exigir(idMedidaEdicao==null ? MEDIDA_CADASTRAR : MEDIDA_EDITAR); if(dpFimMedida.getValue()!=null) exigir(MEDIDA_ENCERRAR); }
        catch(br.edu.unespar.trabalho.service.AcessoNegadoException negado) {
            new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.WARNING,negado.getMessage()).showAndWait();
            return;
        }

        try { dpInicioMedida.commitValue(); dpFimMedida.commitValue(); }
        catch(RuntimeException e) {
            mostrarAlerta(Alert.AlertType.WARNING,"Data inválida","A data informada está incompleta ou inválida. Verifique o dia, mês e ano.");
            return;
        }
        TipoMedida tipo = cmbTipoMedida.getValue();
        if (tipo == null || dpInicioMedida.getValue() == null || txtDuracao.getText().trim().isEmpty()) {
            mostrarAlerta(Alert.AlertType.WARNING, "Campos obrigatórios",
                    "Informe o tipo da medida, a data de início e a duração.");
            return;
        }

        int duracao;
        try {
            duracao = Integer.parseInt(txtDuracao.getText().trim());
        } catch (NumberFormatException e) {
            mostrarAlerta(Alert.AlertType.WARNING, "Duração inválida", "A duração deve ser um número inteiro.");
            return;
        }

        try {
            MedidaSocioeducativa medida = new MedidaSocioeducativa();
            medida.setIdMedida(idMedidaEdicao==null?0:idMedidaEdicao);
            medida.setDataFim(dpFimMedida.getValue());
            medida.setCpfAdolescente(cpfAtual);
            medida.setTipoMedida(tipo);
            medida.setDataInicio(dpInicioMedida.getValue());
            medida.setReincidencia(chkReincidencia.isSelected());
            if (pode(SIGILOSO_ALTERAR) && !java.util.Objects.equals(historicoMedidaOriginal, txtHistorico.getText()))
                medida.setHistoricoInfracional(txtHistorico.getText());
            if (tipo == TipoMedida.PSC) {
                medida.setDuracaoHoras(duracao);
            } else {
                medida.setDuracaoMeses(duracao);
            }

            if (idMedidaEdicao==null ? medidaDAO.inserir(medida) : medidaDAO.atualizar(medida)) {
                idMedidaEdicao=null;
                mostrarAlerta(Alert.AlertType.INFORMATION, "Sucesso", "Medida salva com sucesso!");
                recarregarPerfil();
            } else {
                mostrarAlerta(Alert.AlertType.ERROR, "Erro ao salvar",
                        "Não foi possível salvar a medida. Verifique os dados e tente novamente.");
            }
        } catch (IllegalArgumentException e) {
            mostrarAlerta(Alert.AlertType.WARNING, "Dados inválidos", e.getMessage());
        } catch (RuntimeException e) {
            erroBanco(e);
        }
    }

    @FXML
    public void definirTecnico() {
        try { exigir(REFERENCIA_DEFINIR); }
        catch(br.edu.unespar.trabalho.service.AcessoNegadoException negado) {
            new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.WARNING,negado.getMessage()).showAndWait();
            return;
        }

        EquipeTecnica tecnico = cmbTecnico.getValue();
        if (tecnico == null) {
            mostrarAlerta(Alert.AlertType.WARNING, "Técnico não selecionado", "Selecione um membro da equipe.");
            return;
        }

        try {
            if (perfilDAO.definirTecnicoReferencia(cpfAtual, tecnico.getCpf())) {
                mostrarAlerta(Alert.AlertType.INFORMATION, "Sucesso", "Técnico de referência definido!");
                recarregarPerfil();
            } else {
                mostrarAlerta(Alert.AlertType.ERROR, "Erro", "Não foi possível definir o técnico de referência.");
            }
        } catch (RuntimeException e) {
            erroBanco(e);
        }
    }

    private void iniciarFrequencia() {
        if (cargaFrequencia!=null) return;
        LocalDate data = dpMesFrequencia.getValue();
        if (data==null) {
            data = LocalDate.now().withDayOfMonth(1);
            dpMesFrequencia.setValue(data);
        }
        YearMonth mes = YearMonth.from(data);
        long cpf = cpfAtual;
        long geracao = ++geracaoFrequencia;
        avisarFrequencia("Carregando frequência…");
        cargaFrequencia = br.edu.unespar.trabalho.util.ConsultaInterface.iniciar(paneFrequencia,
                () -> consultarFrequencia(cpf,mes),dados -> {
                    if (geracao!=geracaoFrequencia || cpf!=cpfAtual) return;
                    cargaFrequencia = null;
                    try {
                        exibirFrequencia(dados);
                        abasCarregadas.add(paneFrequencia);
                        alternar(lblCarregamentoFrequencia,false);
                        conteudoFrequencia.setDisable(false);
                        alternar(conteudoFrequencia,true);
                    } catch (RuntimeException e) {
                        avisarFalhaFrequencia();
                    }
                },falha -> {
                    if (geracao!=geracaoFrequencia || cpf!=cpfAtual) return;
                    cargaFrequencia = null;
                    avisarFalhaFrequencia();
                });
    }

    private void avisarFalhaFrequencia() {
        avisarFrequencia("Não foi possível carregar a frequência. Abra a aba novamente para tentar.");
    }

    private void avisarFrequencia(String mensagem) {
        conteudoFrequencia.setDisable(true);
        alternar(conteudoFrequencia,false);
        lblCarregamentoFrequencia.setText(mensagem);
        alternar(lblCarregamentoFrequencia,true);
    }

    @FXML public void atualizarFrequenciaMes() {
        if (!abasCarregadas.contains(paneFrequencia)) return;
        try {
            dpMesFrequencia.commitValue();
            if (dpMesFrequencia.getValue()==null) throw new IllegalArgumentException("Informe o mês da frequência.");
            exibirFrequencia(consultarFrequencia(cpfAtual,YearMonth.from(dpMesFrequencia.getValue())));
        } catch(RuntimeException e) { erroBanco(e); }
    }

    private DadosFrequencia consultarFrequencia(long cpf, YearMonth mes) {
        List<Frequencia> registros = frequenciaDAO.listar(cpf,mes.atDay(1),mes.atEndOfMonth());
        if (!pode(MEDIDA_CONSULTAR)) return new DadosFrequencia(mes, registros, List.of(), List.of());
        List<MedidaSocioeducativa> medidas = medidaDAO.listarPorAdolescente(cpf);
        LocalDate hoje = LocalDate.now();
        LocalDate inicioGeral = medidas.stream().map(MedidaSocioeducativa::getDataInicio)
                .min(LocalDate::compareTo).orElse(hoje);
        List<Frequencia> historico = inicioGeral.isAfter(hoje) ? List.of() : frequenciaDAO.listar(cpf,inicioGeral,hoje);
        return new DadosFrequencia(mes,registros,medidas,historico);
    }

    private record DadosFrequencia(YearMonth mes, List<Frequencia> registros,
                                   List<MedidaSocioeducativa> medidas, List<Frequencia> historico) { }

    private void exibirFrequencia(DadosFrequencia dados) {
        YearMonth mes = dados.mes();
        List<Frequencia> registros = dados.registros();
        long presencas=registros.stream().filter(Frequencia::isPresente).count();
        long faltas=registros.stream().filter(f->!f.isPresente()).count();
        long injustificadas=registros.stream().filter(f->f.getStatusPresenca()==StatusPresenca.FALTA_INJUSTIFICADA).map(Frequencia::getDataPresenca).distinct().count();
        int horas=registros.stream().filter(f->f.getIdMedida()!=null).mapToInt(Frequencia::getHorasContabilizadas).sum();
        lblFreqPresencas.setText(Long.toString(presencas)); lblFreqFaltas.setText(Long.toString(faltas));
        lblFreqHoras.setText(horas+"h");
        lblFreqPercentual.setText(injustificadas>=FrequenciaMensalDTO.LIMITE_FALTAS_INJUSTIFICADAS?"Irregular":"Regular");


        medidasFrequenciaGeral=dados.medidas();
        var resumoMes=new FrequenciaMensalDTO(null,medidasFrequenciaGeral,registros,mes,false);
        boolean temPsc=resumoMes.getMedidasDoMes().stream().anyMatch(MedidaSocioeducativa::isPSC);
        boolean temLa=resumoMes.getMedidasDoMes().stream().anyMatch(MedidaSocioeducativa::isLA);
        lblFreqMeses.setText(resumoMes.getMeses().isBlank()?"-":resumoMes.getMeses());
        alternar(cardFreqHoras,temPsc && pode(HORAS_PSC_CONSULTAR));
        alternar(cardFreqMeses,temLa);
        listaFrequenciaPerfil.setItems(FXCollections.observableArrayList(registros));
        registrosFrequenciaGeral=dados.historico();
        MedidaSocioeducativa anterior=cmbMedidaFrequenciaGeral.getValue();
        cmbMedidaFrequenciaGeral.setItems(FXCollections.observableArrayList(medidasFrequenciaGeral));
        cmbMedidaFrequenciaGeral.setValue(anterior==null ? null : medidasFrequenciaGeral.stream()
                .filter(m->m.getIdMedida()==anterior.getIdMedida()).findFirst().orElse(null));
        exibirFrequenciaGeral();
    }

    @FXML public void mostrarMedidasVigentesFrequencia() {
        if (!abasCarregadas.contains(paneFrequencia)) return;
        cmbMedidaFrequenciaGeral.setValue(null);
        exibirFrequenciaGeral();
    }

    private void exibirFrequenciaGeral() {
        boxFrequenciaGeral.getChildren().clear();
        if (!pode(MEDIDA_CONSULTAR)) return;
        MedidaSocioeducativa selecionada=cmbMedidaFrequenciaGeral.getValue();
        List<MedidaSocioeducativa> medidas=selecionada==null ? medidasFrequenciaGeral.stream()
                .filter(m->m.vigenteEm(LocalDate.now())).toList() : List.of(selecionada);
        if(medidas.isEmpty()) {
            Label vazio=new Label("Nenhuma medida vigente. Selecione uma medida para consultar seu histórico.");
            vazio.getStyleClass().add("page-subtitle"); vazio.setWrapText(true);
            boxFrequenciaGeral.getChildren().add(vazio);
        }
        for(MedidaSocioeducativa medida:medidas) {
            List<Frequencia> vinculados=registrosFrequenciaGeral.stream()
                    .filter(f->f.getIdMedida()!=null && f.getIdMedida()==medida.getIdMedida()).toList();
            Label titulo=new Label(medida.getTipoMedida().getCodigo()+" · Início: "+medida.getDataInicio().format(FORMATO_DATA)
                    +(medida.getDataFim()==null ? "" : " · Encerramento: "+medida.getDataFim().format(FORMATO_DATA)));
            titulo.getStyleClass().add("form-value-normal"); titulo.setWrapText(true);
            HBox indicadores=new HBox(12);
            if(medida.isPSC()) {
                int cumpridas=vinculados.stream().mapToInt(Frequencia::getHorasContabilizadas).sum();
                indicadores.getChildren().addAll(indicadorFrequenciaGeral(medida.getDuracaoHoras()+"h","Horas exigidas","stat-number-dark"),
                        indicadorFrequenciaGeral(cumpridas+"h","Horas cumpridas","stat-number-green"),
                        indicadorFrequenciaGeral(Math.max(0,medida.getDuracaoHoras()-cumpridas)+"h","Horas pendentes","stat-number-orange"));
            } else {
                indicadores.getChildren().add(indicadorFrequenciaGeral(medida.getMesesCorridos()+" / "+medida.getDuracaoMeses(),
                        "Meses decorridos / previstos","stat-number-dark"));
            }
            indicadores.getChildren().addAll(indicadorFrequenciaGeral(Long.toString(vinculados.stream().filter(Frequencia::isPresente).count()),"Presenças registradas","stat-number-green"),
                    indicadorFrequenciaGeral(Long.toString(vinculados.stream().filter(f->!f.isPresente()).count()),"Faltas registradas","stat-number-red"));
            boxFrequenciaGeral.getChildren().add(new VBox(8,titulo,indicadores));
        }
    }

    private VBox indicadorFrequenciaGeral(String valor,String descricao,String estilo) {
        Label numero=new Label(valor); numero.getStyleClass().add(estilo);
        Label legenda=new Label(descricao); legenda.getStyleClass().add("stat-label"); legenda.setWrapText(true);
        VBox card=new VBox(4,numero,legenda); card.getStyleClass().add("stat-box"); card.setAlignment(Pos.CENTER);
        HBox.setHgrow(card,Priority.ALWAYS);
        return card;
    }

    @FXML public void corrigirFrequenciaSelecionada() {
        if (!abasCarregadas.contains(paneFrequencia)) return;
        Frequencia frequencia = listaFrequenciaPerfil.getSelectionModel().getSelectedItem();
        if (frequencia != null) RegistroFrequenciaController.abrir(frequencia, this::recarregarPerfil);
    }

    @FXML public void registrarPresenca() {
        if (!abasCarregadas.contains(paneFrequencia)) return;
        RegistroFrequenciaController.abrir(cpfAtual,LocalDate.now(),this::recarregarPerfil);
    }

    private void carregarAbaPia() {
        br.edu.unespar.trabalho.service.AutorizacaoService.exigir(br.edu.unespar.trabalho.model.Operacao.PIA_CONSULTAR);
        piaEnviadoAtual = piaDAO.consultarEnvio(cpfAtual);
        chkEnvioPia.setSelected(piaEnviadoAtual);
        lblPiaStatus.setText(piaEnviadoAtual ? "Documento enviado" : "Documento pendente");
        lblPiaStatus.getStyleClass().removeAll("badge-enviado", "badge-pendente");
        lblPiaStatus.getStyleClass().add(piaEnviadoAtual ? "badge-enviado" : "badge-pendente");
    }

    @FXML public void salvarConfirmacaoPia() {
        br.edu.unespar.trabalho.service.AutorizacaoService.exigir(br.edu.unespar.trabalho.model.Operacao.PIA_ALTERAR);
        try {
            piaDAO.confirmarEnvio(cpfAtual, chkEnvioPia.isSelected());
            carregarAbaPia();
            mostrarAlerta(Alert.AlertType.INFORMATION,"Envio do PIA","Confirmação salva.");
        } catch(RuntimeException e) { erroBanco(e); }
    }

    private void carregarAbaFamilia() {
        boxResponsaveis.getChildren().clear();
        boolean familia = pode(FAMILIA_CONSULTAR);
        List<Responsavel> responsaveis = familia ? responsavelDAO.listarResponsaveis(cpfAtual) : List.of();
        if (familia && responsaveis.isEmpty()) {
            boxResponsaveis.getChildren().add(textoVazio("Nenhum responsável cadastrado."));
        }
        for (Responsavel r : responsaveis) {
            String contato = r.getContato() != null && !r.getContato().isBlank() ? " · " + r.getContato() : "";
            HBox cartao=cartaoPessoa(r.getNomeCompleto(),Formatadores.textoOuTraco(r.getParentesco())+contato,r.isContatoPrincipal()?"Contato principal":null);
            Button editar=new Button("Editar"); editar.setOnAction(e->formularioResponsavel(r));
            Button remover=new Button("Desvincular"); remover.setOnAction(e->{
                if(confirmarRemocao("Remover o vínculo deste responsável? O cadastro da pessoa será preservado.")) {
                    try { responsavelDAO.desvincular(cpfAtual,r.getCpf()); carregarAbaFamilia(); } catch(RuntimeException ex) { erroBanco(ex); }
                }
            });
            if (pode(FAMILIA_ALTERAR)) cartao.getChildren().add(editar);
            if (pode(FAMILIA_REMOVER)) cartao.getChildren().add(remover); boxResponsaveis.getChildren().add(cartao);
        }

        boxComposicao.getChildren().clear();
        List<ComposicaoFamiliar> familiares = familia ? composicaoDAO.listarPorAdolescente(cpfAtual) : List.of();
        if (familia && familiares.isEmpty()) {
            boxComposicao.getChildren().add(textoVazio("Nenhum familiar cadastrado."));
        }
        for (ComposicaoFamiliar f : familiares) {
            StringBuilder sub = new StringBuilder(Formatadores.textoOuTraco(f.getParentesco()));
            if (f.getIdade() != null) sub.append(" · ").append(f.getIdade()).append(" anos");
            if (f.getProfissao() != null && !f.getProfissao().isBlank()) sub.append(" · ").append(f.getProfissao());
            if (f.getRenda() != null) sub.append(" · ").append(Formatadores.moeda(f.getRenda()));
            HBox cartao=cartaoPessoa(f.getNome(),sub.toString(),null);
            Button editar=new Button("Editar"); editar.setOnAction(e->formularioFamiliar(f));
            Button remover=new Button("Excluir"); remover.setOnAction(e->{
                if(confirmarRemocao("Excluir este integrante da composição familiar?")) {
                    try { composicaoDAO.excluir(f.getIdComposicaoFamiliar(),cpfAtual); carregarAbaFamilia(); } catch(RuntimeException ex) { erroBanco(ex); }
                }
            });
            if (pode(FAMILIA_ALTERAR)) cartao.getChildren().add(editar);
            if (pode(FAMILIA_REMOVER)) cartao.getChildren().add(remover); boxComposicao.getChildren().add(cartao);
        }

        SituacaoSocial social = pode(SOCIAL_CONSULTAR)?situacaoSocialDAO.buscarPorCpf(cpfAtual):null;
        Saude saude = pode(SAUDE_CONSULTAR)?saudePerfil:null;
        boolean temDados = social != null || saude != null;

        alternar(boxSocialVazio, !temDados);
        alternar(gridSocial, temDados);
        btnEditarSocial.setText(temDados ? "Editar" : "Cadastrar");

        if (temDados) {
            lblSocBairro.setText(social != null ? Formatadores.textoOuTraco(social.getBairro()) : "-");
            lblSocRenda.setText(social != null ? String.format(new java.util.Locale("pt","BR"),"%.2f salários mínimos",social.getRendaFamiliar()) : "-");
            lblSocBeneficios.setText(social != null ? Formatadores.textoOuTraco(social.getBeneficioSocial()) : "-");
            lblSocCras.setText(social == null ? "—" : Formatadores.textoOuTraco(social.getCrasNome()));
            lblSocNis.setText(social != null ? String.valueOf(social.getNumeroNis()) : "-");
            lblSocUbs.setText(saude != null ? Formatadores.textoOuTraco(saude.getUbsReferencia()) : "-");
            lblSocEndereco.setText(social != null ? Formatadores.textoOuTraco(social.getEndereco()) : "-");
            lblSocTelefone.setText(social != null ? Formatadores.textoOuTraco(social.getTelefone()) : "-");
        }
    }

    private boolean confirmarRemocao(String mensagem) {
        Alert a=new Alert(Alert.AlertType.CONFIRMATION,mensagem,ButtonType.YES,ButtonType.NO);
        return a.showAndWait().orElse(ButtonType.NO)==ButtonType.YES;
    }

    private HBox cartaoPessoa(String nome, String detalhe, String selo) {
        Label lblNomePessoa = new Label(nome);
        lblNomePessoa.getStyleClass().add("pessoa-nome");
        Label lblDetalhe = new Label(detalhe);
        lblDetalhe.getStyleClass().add("pessoa-sub");

        HBox cartao = new HBox(10, new VBox(2, lblNomePessoa, lblDetalhe));
        cartao.getStyleClass().add("pessoa-card");
        cartao.setAlignment(Pos.CENTER_LEFT);

        if (selo != null) {
            Region espaco = new Region();
            HBox.setHgrow(espaco, Priority.ALWAYS);
            Label lblSelo = new Label(selo);
            lblSelo.getStyleClass().add("badge-principal");
            cartao.getChildren().addAll(espaco, lblSelo);
        }
        return cartao;
    }

    private Label textoVazio(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("empty-text");
        return l;
    }

    @FXML public void adicionarResponsavel() { formularioResponsavel(null); }
    private void formularioResponsavel(Responsavel existente) {
        exigir(FAMILIA_ALTERAR);

        Dialog<ButtonType> dialogo = criarDialogo(existente==null?"Adicionar responsável":"Editar responsável");

        TextField txtNome = new TextField();
        TextField txtCpf = new TextField();
        txtCpf.setPromptText("000.000.000-00");
        DatePicker dpNascimento = new DatePicker();
        dpNascimento.setMaxWidth(Double.MAX_VALUE);
        DatasFormulario.configurarDigitacao(dpNascimento);

        TextField txtContato = new TextField();
        txtContato.setPromptText("(41) 99999-9999");
        TextField txtEmail = new TextField();
        TextField txtParentesco = new TextField();
        txtParentesco.setPromptText("Ex.: Mãe, Pai, Avó (até 80 caracteres)");
        CheckBox chkPrincipal = new CheckBox("É o contato principal");
        Label erro = rotuloErro();

        GridPane grade = formulario();
        linhaFormulario(grade, 0, "NOME COMPLETO *", txtNome);
        linhaFormulario(grade, 1, "CPF *", txtCpf);
        linhaFormulario(grade, 2, "NASCIMENTO *", dpNascimento);
        linhaFormulario(grade, 3, "PARENTESCO *", txtParentesco);
        linhaFormulario(grade, 4, "CONTATO", txtContato);
        linhaFormulario(grade, 5, "E-MAIL", txtEmail);
        linhaFormulario(grade, 6, "", chkPrincipal);
        Label aviso=new Label("Parentesco e contato principal são definidos para este adolescente. Dados pessoais de um responsável existente são compartilhados.");
        aviso.setWrapText(true); linhaFormulario(grade,7,"",aviso);
        boolean apenasVinculo = existente != null && !responsavelDAO.podeEditarDadosPessoais(existente.getCpf());
        if(existente!=null) {
            txtNome.setText(existente.getNomeCompleto()); txtCpf.setText(String.format("%011d",existente.getCpf())); txtCpf.setDisable(true);
            dpNascimento.setValue(existente.getDataNascimento()); txtContato.setText(Objects.toString(existente.getContato(),"")); txtEmail.setText(Objects.toString(existente.getEmail(),""));
            txtParentesco.setText(existente.getParentesco()); chkPrincipal.setSelected(existente.isContatoPrincipal());
            if (apenasVinculo) {
                for (Node campo : List.of(txtNome,dpNascimento,txtContato,txtEmail)) campo.setDisable(true);
                aviso.setText("Edite o parentesco e o contato principal deste vínculo. Dados pessoais compartilhados são administrados separadamente.");
            }
        } else txtCpf.focusedProperty().addListener((o,a,focused)-> {
            String numero=Formatadores.soDigitos(txtCpf.getText());
            if(!focused && MascarasFormulario.cpfValido(txtCpf.getText())) {
                try {
                    Responsavel r=responsavelDAO.buscarPessoa(Long.parseLong(numero));
                    boolean estavaReutilizando=txtNome.isDisabled();
                    boolean reutilizado=r!=null;
                    erro.setText("");
                    txtNome.setDisable(reutilizado); dpNascimento.setDisable(reutilizado); txtContato.setDisable(reutilizado); txtEmail.setDisable(reutilizado);
                    if(r!=null) {
                        txtNome.setText(r.getNomeCompleto()); dpNascimento.setValue(r.getDataNascimento());
                        MascarasFormulario.carregarTelefoneExistente(txtContato,r.getContato());
                        txtEmail.setText(Objects.toString(r.getEmail(),""));
                        aviso.setText("CPF já cadastrado: os dados pessoais serão reutilizados sem alteração.");
                    } else if (estavaReutilizando) {
                        txtNome.clear(); dpNascimento.setValue(null); txtContato.clear(); txtEmail.clear();
                        aviso.setText("Informe os dados do novo responsável.");
                    }
                } catch(RuntimeException e) { erro.setText(e.getMessage()); }
            }
        });

        MascarasFormulario.cpf(txtCpf);
        MascarasFormulario.telefone(txtContato);
        ValidacaoFormulario.limitarTexto(txtNome,80,"Nome");
        ValidacaoFormulario.limitarTexto(txtEmail,90,"E-mail");
        ValidacaoFormulario.limitarTexto(txtParentesco,80,"Parentesco");
        String nomeInicial = txtNome.getText().trim();
        String contatoInicial = nuloSeVazio(txtContato.getText());
        String emailInicial = nuloSeVazio(txtEmail.getText());
        boolean salvar = exibirFormulario(dialogo, grade, erro, () -> {
            try { dpNascimento.commitValue(); }
            catch(java.time.DateTimeException invalida) { return DatasFormulario.DATA_INVALIDA; }
            try {
                ValidacaoFormulario.texto(txtNome.getText(),80,"Nome",true);
                ValidacaoFormulario.texto(txtParentesco.getText(),80,"Parentesco",true);
            } catch (IllegalArgumentException e) { return e.getMessage(); }
            String cpf = Formatadores.soDigitos(txtCpf.getText());
            if (existente==null && !MascarasFormulario.cpfValido(txtCpf.getText())) return MascarasFormulario.CPF_INVALIDO;
            if (Long.parseLong(cpf) == cpfAtual) return "O responsável não pode ter o mesmo CPF do adolescente.";
            if (dpNascimento.getValue() == null || !dpNascimento.getValue().isBefore(LocalDate.now()))
                return "Informe uma data de nascimento válida.";
            if (!txtContato.isDisabled() && !txtContato.getText().isBlank()
                    && (existente == null || !Objects.equals(contatoInicial, nuloSeVazio(txtContato.getText())))
                    && !MascarasFormulario.telefoneValidoOuExistente(
                            txtContato.getText(), existente==null ? null : existente.getContato()))
                return MascarasFormulario.TELEFONE_INVALIDO;
            if (!txtEmail.isDisabled()
                    && (existente == null || !Objects.equals(emailInicial, nuloSeVazio(txtEmail.getText())))) {
                try { ValidacaoFormulario.email(txtEmail.getText(), existente==null ? null : existente.getEmail()); }
                catch (IllegalArgumentException e) { return e.getMessage(); }
            }
            return null;
        });
        if (!salvar) return;

        try {
            Responsavel r = existente == null ? new Responsavel() : new Responsavel(existente.getDadosOriginais());
            r.setCpf(Long.parseLong(Formatadores.soDigitos(txtCpf.getText())));
            if (!apenasVinculo) {
                String nome = txtNome.getText().trim();
                String contato = nuloSeVazio(txtContato.getText());
                String email = nuloSeVazio(txtEmail.getText());
                if (existente == null || !nomeInicial.equals(nome)) r.setNomeCompleto(nome);
                if (existente == null || !Objects.equals(contatoInicial, contato)) r.setContato(contato);
                if (existente == null || !Objects.equals(emailInicial, email)) r.setEmail(email);
                r.setDataNascimento(dpNascimento.getValue());
            }
            r.setParentesco(txtParentesco.getText().trim());
            r.setContatoPrincipal(chkPrincipal.isSelected());

            boolean salvo;
            if (existente == null) salvo = responsavelDAO.inserir(r, cpfAtual);
            else if (r.getDadosOriginais().equals(r.dadosPessoais())) salvo = responsavelDAO.atualizarVinculo(r, cpfAtual);
            else salvo = responsavelDAO.atualizar(r, cpfAtual);
            if (salvo) {
                carregarAbaFamilia();
            } else {
                mostrarAlerta(Alert.AlertType.ERROR, "Erro ao salvar",
                        "Não foi possível salvar o responsável.\nVerifique se esse CPF já não está cadastrado.");
            }
        } catch (br.edu.unespar.trabalho.service.AcessoNegadoException e) {
            mostrarAlerta(Alert.AlertType.WARNING, "Alteração não autorizada",
                    e.getMessage() + "\nRecarregue o perfil antes de tentar novamente.");
        } catch (IllegalArgumentException e) {
            mostrarAlerta(Alert.AlertType.WARNING, "Dados inválidos", e.getMessage());
        } catch (RuntimeException e) {
            erroBanco(e);
        }
    }

    @FXML public void adicionarFamiliar() { formularioFamiliar(null); }
    private void formularioFamiliar(ComposicaoFamiliar existente) {
        exigir(FAMILIA_ALTERAR);

        Dialog<ButtonType> dialogo = criarDialogo(existente==null?"Adicionar familiar":"Editar familiar");

        TextField txtNome = new TextField();
        TextField txtParentesco = new TextField();
        TextField txtIdade = new TextField();
        TextField txtRenda = new TextField();
        txtRenda.setPromptText("Ex.: 1500,00");
        txtRenda.setDisable(!pode(SOCIAL_ALTERAR));
        TextField txtEscolaridade = new TextField();
        txtEscolaridade.setPromptText("Ex.: Ensino médio");
        TextField txtProfissao = new TextField();
        Label erro = rotuloErro();

        GridPane grade = formulario();
        linhaFormulario(grade, 0, "NOME *", txtNome);
        linhaFormulario(grade, 1, "PARENTESCO *", txtParentesco);
        linhaFormulario(grade, 2, "IDADE", txtIdade);
        linhaFormulario(grade, 3, "RENDA (R$)", txtRenda);
        linhaFormulario(grade, 4, "ESCOLARIDADE", txtEscolaridade);
        linhaFormulario(grade, 5, "PROFISSÃO", txtProfissao);
        if(existente!=null) {
            txtNome.setText(existente.getNome()); txtParentesco.setText(existente.getParentesco());
            txtIdade.setText(existente.getIdade()==null?"":existente.getIdade().toString());
            txtRenda.setText(existente.getRenda()==null?"":Formatadores.decimal(existente.getRenda()));
            txtEscolaridade.setText(existente.getEscolaridade()); txtProfissao.setText(existente.getProfissao());
        }
        ValidacaoFormulario.limitarTexto(txtNome,80,"Nome");
        ValidacaoFormulario.limitarTexto(txtParentesco,80,"Parentesco");
        ValidacaoFormulario.limitarInteiro(txtIdade,120,"Idade");
        ValidacaoFormulario.limitarDecimal(txtRenda,true);
        ValidacaoFormulario.limitarTexto(txtEscolaridade,80,"Escolaridade");
        ValidacaoFormulario.limitarTexto(txtProfissao,120,"Profissão");

        boolean salvar = exibirFormulario(dialogo, grade, erro, () -> {
            try {
                ValidacaoFormulario.texto(txtNome.getText(),80,"Nome",true);
                ValidacaoFormulario.texto(txtParentesco.getText(),80,"Parentesco",true);
            } catch (IllegalArgumentException e) { return e.getMessage(); }
            if (!txtIdade.getText().isBlank()) {
                try {
                    int idade = Integer.parseInt(txtIdade.getText().trim());
                    if (idade < 0 || idade > 120) return "Idade inválida.";
                } catch (NumberFormatException ex) {
                    return "A idade deve ser um número inteiro.";
                }
            }
            if (!txtRenda.getText().isBlank()) {
                try {
                    Formatadores.lerDecimal(txtRenda.getText());
                } catch (NumberFormatException ex) {
                    return "Renda inválida. Use o formato 1500,00.";
                }
            }
            try {
                ValidacaoFormulario.texto(txtEscolaridade.getText(),80,"Escolaridade",false);
                ValidacaoFormulario.texto(txtProfissao.getText(),120,"Profissão",false);
            } catch (IllegalArgumentException e) { return e.getMessage(); }
            return null;
        });
        if (!salvar) return;

        try {
            ComposicaoFamiliar f = new ComposicaoFamiliar();
            f.setIdComposicaoFamiliar(existente==null?0:existente.getIdComposicaoFamiliar());
            f.setNome(txtNome.getText().trim());
            f.setParentesco(txtParentesco.getText().trim());
            f.setIdade(txtIdade.getText().isBlank() ? null : Integer.valueOf(txtIdade.getText().trim()));
            f.setRenda(txtRenda.getText().isBlank() ? null : Double.valueOf(Formatadores.lerDecimal(txtRenda.getText())));
            f.setEscolaridade(nuloSeVazio(txtEscolaridade.getText()));
            f.setProfissao(nuloSeVazio(txtProfissao.getText()));
            f.setCpfAdolescente(cpfAtual);

            if (existente==null ? composicaoDAO.inserir(f) : composicaoDAO.atualizar(f, !txtRenda.isDisabled())) {
                carregarAbaFamilia();
            } else {
                mostrarAlerta(Alert.AlertType.ERROR, "Erro ao salvar", "Não foi possível salvar o familiar.");
            }
        } catch (IllegalArgumentException e) {
            mostrarAlerta(Alert.AlertType.WARNING, "Dados inválidos", e.getMessage());
        } catch (RuntimeException e) {
            erroBanco(e);
        }
    }

    @FXML public void editarSituacaoSocial() { editarCadastro(); }

    private void carregarRetencao() {
        long geracao = ++geracaoRetencao;
        situacaoRetencao = null;
        boolean consultar = pode(RETENCAO_CONSULTAR);
        boolean historico = pode(RETENCAO_HISTORICO_CONSULTAR);
        alternar(boxRetencao, consultar || historico);
        atualizarAcoesRetencao();
        lblRetencao.setText(consultar ? "Consultando desligamento…" : "");
        alternar(lblRetencao, consultar);
        if (!consultar) return;
        long cpf = cpfAtual;
        ConsultaInterface.iniciar(lblNome, () -> desligamentoDAO.consultar(cpf), situacao -> {
            if (geracao != geracaoRetencao) return;
            situacaoRetencao = situacao;
            var periodo = situacao.ultimo();
            if (periodo == null || !periodo.vigente()) {
                lblRetencao.setText(periodo == null ? "Sem desligamento comprovado registrado."
                        : "Último retorno em " + periodo.dataRetorno().format(FORMATO_DATA) + ".");
            } else {
                String prazo = periodo.requerRevisao(DesligamentoInstitucional.hoje())
                        ? "Revisão de retenção desde " : "Prazo de revisão em ";
                lblRetencao.setText("Desligamento vigente desde " + periodo.dataDesligamento().format(FORMATO_DATA)
                        + " · " + prazo + periodo.dataRevisao().format(FORMATO_DATA) + ".");
            }
            atualizarAcoesRetencao();
        }, falha -> {
            if (geracao == geracaoRetencao) lblRetencao.setText("Não foi possível consultar o desligamento.");
        });
    }

    private void atualizarAcoesRetencao() {
        boolean carregou = situacaoRetencao != null;
        boolean vigente = carregou && situacaoRetencao.ultimo() != null && situacaoRetencao.ultimo().vigente();
        alternar(btnDesligar, carregou && !vigente && pode(RETENCAO_DESLIGAR));
        alternar(btnCorrigirDesligamento, vigente && pode(RETENCAO_CORRIGIR_DATA));
        alternar(btnRegistrarRetorno, vigente && pode(RETENCAO_REGISTRAR_RETORNO));
        alternar(btnHistoricoDesligamento, pode(RETENCAO_HISTORICO_CONSULTAR));
        alternar(lblMedidaVigenteRetencao, carregou && situacaoRetencao.medidaVigente());
    }

    @FXML private void registrarDesligamento() {
        exigir(RETENCAO_DESLIGAR);
        if (situacaoRetencao == null) return;
        var esperado = situacaoRetencao.ultimo();
        long cpf = cpfAtual;
        String aviso = "Informe a data comprovada. O cadastro passará para Inativo.";
        if (situacaoRetencao.medidaVigente())
            aviso += " Há medida vigente. A medida permanece como está e deve ser conferida separadamente.";
        editarDataRetencao("Registrar desligamento", "Data efetiva de desligamento", null, aviso,
                data -> desligamentoDAO.registrar(cpf, data, esperado));
    }

    @FXML private void corrigirDesligamento() {
        exigir(RETENCAO_CORRIGIR_DATA);
        if (situacaoRetencao != null && situacaoRetencao.ultimo() != null)
            corrigirDesligamento(situacaoRetencao.ultimo());
    }

    private void corrigirDesligamento(DesligamentoInstitucional esperado) {
        long cpf = cpfAtual;
        editarDataRetencao("Corrigir data de desligamento", "Data efetiva de desligamento",
                esperado.dataDesligamento(), "Informe a data comprovada do período selecionado.",
                data -> desligamentoDAO.corrigirData(cpf, data, esperado));
    }

    @FXML private void registrarRetornoInstitucional() {
        exigir(RETENCAO_REGISTRAR_RETORNO);
        if (situacaoRetencao == null || situacaoRetencao.ultimo() == null) return;
        var esperado = situacaoRetencao.ultimo();
        long cpf = cpfAtual;
        editarDataRetencao("Registrar retorno", "Data efetiva de retorno", null,
                "O período será encerrado e o cadastro voltará a Ativo.",
                data -> desligamentoDAO.registrarRetorno(cpf, data, esperado));
    }

    @FXML private void verHistoricoDesligamento() {
        exigir(RETENCAO_HISTORICO_CONSULTAR);
        List<DesligamentoInstitucional> periodos;
        try { periodos = desligamentoDAO.listarHistorico(cpfAtual); }
        catch (IllegalStateException e) {
            mostrarAlerta(Alert.AlertType.ERROR, "Histórico indisponível", e.getMessage());
            return;
        }
        Dialog<ButtonType> dialogo = criarDialogo("Histórico de desligamentos");
        var lista = new ListView<>(FXCollections.observableArrayList(periodos));
        lista.setPrefSize(480, 240);
        lista.setPlaceholder(new Label("Nenhum período registrado."));
        lista.setCellFactory(view -> new ListCell<DesligamentoInstitucional>() {
            @Override protected void updateItem(DesligamentoInstitucional periodo, boolean vazio) {
                super.updateItem(periodo, vazio);
                setText(vazio || periodo == null ? null : "Desligamento em "
                        + periodo.dataDesligamento().format(FORMATO_DATA) + (periodo.vigente()
                        ? " · Vigente" : " · Retorno em " + periodo.dataRetorno().format(FORMATO_DATA)));
            }
        });
        dialogo.getDialogPane().setContent(lista);
        ButtonType corrigir = new ButtonType("Corrigir data", ButtonBar.ButtonData.OTHER);
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        if (!periodos.isEmpty() && pode(RETENCAO_CORRIGIR_DATA)) {
            dialogo.getDialogPane().getButtonTypes().add(0, corrigir);
            dialogo.getDialogPane().lookupButton(corrigir).disableProperty()
                    .bind(lista.getSelectionModel().selectedItemProperty().isNull());
        }
        if (dialogo.showAndWait().orElse(ButtonType.CLOSE) == corrigir)
            corrigirDesligamento(lista.getSelectionModel().getSelectedItem());
    }

    private void editarDataRetencao(String titulo, String rotulo, LocalDate inicial, String aviso,
                                    java.util.function.Consumer<LocalDate> salvar) {
        var dialogo = criarDialogo(titulo);
        var data = new DatePicker(inicial);
        DatasFormulario.configurarDigitacao(data);
        var grade = formulario();
        var instrucao = new Label(aviso);
        instrucao.setWrapText(true);
        linhaFormulario(grade, 0, rotulo, data);
        linhaFormulario(grade, 1, "", instrucao);
        if (!exibirFormulario(dialogo, grade, rotuloErro(), () -> {
            try {
                data.commitValue();
                salvar.accept(data.getValue());
                return null;
            } catch (java.time.DateTimeException e) { return DatasFormulario.DATA_INVALIDA; }
            catch (SecurityException e) { return "A sessão ou a permissão não permite salvar esta alteração."; }
            catch (IllegalArgumentException | IllegalStateException e) { return e.getMessage(); }
        })) {
            carregarRetencao();
            return;
        }
        try { carregarDados(adolescenteDAO.buscarResumoDTO(cpfAtual)); }
        catch (RuntimeException e) {
            mostrarAlerta(Alert.AlertType.WARNING, "Alteração registrada", "Reabra o perfil para atualizar a situação.");
        }
    }

    private Dialog<ButtonType> criarDialogo(String titulo) {
        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle(titulo);
        dialogo.setHeaderText(null);
        if (lblNome.getScene() != null) {
            dialogo.initOwner(lblNome.getScene().getWindow());
        }
        dialogo.getDialogPane().getStylesheets()
                .add(getClass().getResource("/View/adolescentes-style.css").toExternalForm());
        return dialogo;
    }

    private boolean exibirFormulario(Dialog<ButtonType> dialogo, Node conteudo, Label erro, Supplier<String> validador) {
        VBox raiz = new VBox(12, conteudo, erro);
        raiz.setPrefWidth(500);
        dialogo.getDialogPane().setContent(raiz);

        ButtonType salvar = new ButtonType("Salvar", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(salvar, ButtonType.CANCEL);

        dialogo.getDialogPane().lookupButton(salvar).addEventFilter(ActionEvent.ACTION, evento -> {
            String mensagem = validador.get();
            if (mensagem != null) {
                erro.setText(mensagem);
                evento.consume();
            }
        });

        Optional<ButtonType> resposta = dialogo.showAndWait();
        return resposta.isPresent() && resposta.get() == salvar;
    }

    private GridPane formulario() {
        GridPane grade = new GridPane();
        grade.setHgap(14);
        grade.setVgap(10);
        ColumnConstraints rotulos = new ColumnConstraints();
        rotulos.setMinWidth(150);
        ColumnConstraints campos = new ColumnConstraints();
        campos.setHgrow(Priority.ALWAYS);
        grade.getColumnConstraints().addAll(rotulos, campos);
        return grade;
    }

    private void linhaFormulario(GridPane grade, int linha, String rotulo, Node campo) {
        Label l = new Label(rotulo);
        l.getStyleClass().add("form-label-mini");
        grade.add(l, 0, linha);
        grade.add(campo, 1, linha);
        GridPane.setHgrow(campo, Priority.ALWAYS);
    }

    private Label rotuloErro() {
        Label erro = new Label();
        erro.getStyleClass().add("error-text");
        erro.setWrapText(true);
        return erro;
    }

    private String textoOuVazio(String texto) {
        return texto == null ? "" : texto;
    }

    private String nuloSeVazio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    private String nomeParaArquivo(String nome) {
        String semAcento = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.trim().replaceAll("[^A-Za-z0-9]+", "_");
    }

    @FXML public void voltarParaLista(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/AdolescentesView.fxml", "Adolescentes"); }
    @FXML public void irParaPainel(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/Dashboard.fxml", "Painel de Controle"); }
    @FXML public void irParaAgenda(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/AgendaView.fxml", "Agenda institucional"); }
    @FXML public void irParaRelatorios(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/RelatoriosView.fxml", "Relatórios"); }
    @FXML public void irParaEquipeTecnica(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/EquipeTecnicaView.fxml", "Equipe Técnica"); }
    @FXML public void fazerLogout(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/Login.fxml", "Login"); }

    private void erroBanco(RuntimeException e) {
        e.printStackTrace();
        mostrarAlerta(Alert.AlertType.ERROR, "Banco de dados indisponível",
                "Não foi possível acessar o banco de dados.\nVerifique se o PostgreSQL está ligado e tente novamente.");
    }

    private void mostrarAlerta(Alert.AlertType tipo, String titulo, String mensagem) {
        Alert alert = new Alert(tipo);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensagem);
        alert.showAndWait();
    }
}
