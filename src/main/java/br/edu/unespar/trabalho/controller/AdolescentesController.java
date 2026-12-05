package br.edu.unespar.trabalho.controller;

import static br.edu.unespar.trabalho.service.AutorizacaoService.*;
import static br.edu.unespar.trabalho.model.Operacao.*;
import br.edu.unespar.trabalho.dao.AdolescenteDAO;
import br.edu.unespar.trabalho.dao.DesligamentoInstitucionalDAO;
import br.edu.unespar.trabalho.model.AdolescenteDTO;
import br.edu.unespar.trabalho.model.DesligamentoInstitucional;
import br.edu.unespar.trabalho.util.ApresentacaoAcesso;
import br.edu.unespar.trabalho.util.ConsultaInterface;
import br.edu.unespar.trabalho.util.NavegacaoUtil;
import br.edu.unespar.trabalho.util.PesquisaTextual;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Controla a listagem, os filtros e a navegação para o cadastro e o perfil dos adolescentes.
 */
public class AdolescentesController {
    private static final DateTimeFormatter DATA_RETENCAO = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    @FXML private TextField txtPesquisa;
    @FXML private Label lblTotalRegistros;
    @FXML private ListView<AdolescenteDTO> listAdolescentes;

    @FXML private Button btnTipoTodos;
    @FXML private Button btnTipoPsc;
    @FXML private Button btnTipoLa;

    @FXML private Button btnStatusTodos;
    @FXML private Button btnStatusAtivo;
    @FXML private Button btnStatusSuspenso;
    @FXML private Button btnStatusEncerrado;
    @FXML private CheckBox chkRevisaoRetencao;

    private ObservableList<AdolescenteDTO> listaOriginal;
    private FilteredList<AdolescenteDTO> listaFiltrada;

    private String filtroTipoAtual = "Todos";
    private String filtroStatusAtual = "Todos";
    private Map<Long, DesligamentoInstitucional> revisaoRetencao = Map.of();

    @FXML private Button btnNovoAdolescente;

    @FXML
    public void initialize() {
        exigir(ADOLESCENTE_CONSULTAR);
        ApresentacaoAcesso.aplicar(chkRevisaoRetencao, RETENCAO_CONSULTAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnNovoAdolescente, ADOLESCENTE_CADASTRAR);
        listaOriginal = FXCollections.observableArrayList();

        listaFiltrada = new FilteredList<>(listaOriginal, p -> true);

        listAdolescentes.setItems(listaFiltrada);
        listAdolescentes.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(AdolescenteDTO item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    HBox box = new HBox(15);
                    box.setStyle("-fx-alignment: center-left; -fx-padding: 10px; -fx-background-color: white; -fx-background-radius: 8px; -fx-border-color: #e5e5e0; -fx-border-radius: 8px; -fx-cursor: hand;");

                    Circle avatar = new Circle(20);
                    avatar.setStyle("-fx-fill: #d1dcd5;");

                    VBox info = new VBox(2);
                    Label lblNome = new Label(item.getNome());
                    lblNome.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #2b2b2b;");
                    Label lblCpf = new Label(item.getCpf() + " • " + item.getBairro());
                    lblCpf.setStyle("-fx-text-fill: #777777; -fx-font-size: 11px;");
                    info.getChildren().addAll(lblNome, lblCpf);
                    if (chkRevisaoRetencao.isSelected()) {
                        var periodo = periodoParaRevisao(item);
                        if (periodo != null) {
                            Label retencao = new Label("Revisão de retenção · desligamento em "
                                    + periodo.dataDesligamento().format(DATA_RETENCAO));
                            retencao.getStyleClass().add("page-subtitle");
                            retencao.setWrapText(true);
                            info.getChildren().add(retencao);
                        }
                    }

                    Region spacer = new Region();
                    HBox.setHgrow(spacer, Priority.ALWAYS);

                    Label badgeMedida = new Label(item.getMedida());
                    badgeMedida.setStyle(item.getMedida().equals("PSC") ?
                            "-fx-background-color: #e3edf7; -fx-text-fill: #2a75bb; -fx-font-weight: bold; -fx-font-size: 10px; -fx-padding: 3px 8px; -fx-background-radius: 10px;" :
                            "-fx-background-color: #f3e8f9; -fx-text-fill: #7b4397; -fx-font-weight: bold; -fx-font-size: 10px; -fx-padding: 3px 8px; -fx-background-radius: 10px;");

                    Label lblProgresso = new Label(item.getTextoProgresso());
                    lblProgresso.setStyle("-fx-text-fill: #555555; -fx-font-size: 12px; -fx-font-weight: bold;");

                    Label lblTecnico = new Label(item.getTecnico());
                    lblTecnico.setStyle("-fx-text-fill: #777777; -fx-font-size: 12px;");
                    lblTecnico.setPrefWidth(160);

                    Label badgeStatus = new Label(item.getStatus());
                    String corStatus = switch (item.getStatus()) {
                        case "Ativo" -> "-fx-background-color: #e8f8f0; -fx-text-fill: #27ae60;";
                        case "Suspenso" -> "-fx-background-color: #fef9e7; -fx-text-fill: #d4ac0d;";
                        default -> "-fx-background-color: #f2f2f2; -fx-text-fill: #777777;";
                    };
                    badgeStatus.setStyle(corStatus + " -fx-font-weight: bold; -fx-font-size: 10px; -fx-padding: 3px 8px; -fx-background-radius: 10px;");

                    box.getChildren().addAll(avatar, info, spacer, badgeMedida, lblProgresso, lblTecnico, badgeStatus);
                    setGraphic(box);
                }
            }
        });

        listAdolescentes.sceneProperty().addListener((obs, anterior, cena) -> {
            if (cena==null) return;
            if (listaOriginal.isEmpty()) lblTotalRegistros.setText("Carregando adolescentes…");
            ConsultaInterface.iniciar(listAdolescentes,
                    () -> new AdolescenteDAO().listarResumoDTO(),jovens -> {
                apresentarLista(jovens);
            }, falha -> {
                listaOriginal.clear();
                lblTotalRegistros.setText("Não foi possível carregar os adolescentes.");
            });
        });
    }

    void apresentarLista(java.util.List<AdolescenteDTO> jovens) {
        var selecionado = listAdolescentes.getSelectionModel().getSelectedItem();
        listaOriginal.setAll(jovens);
        if (selecionado!=null) listaFiltrada.stream().filter(jovem -> jovem.getCpf().equals(selecionado.getCpf()))
                .findFirst().ifPresent(listAdolescentes.getSelectionModel()::select);
        atualizarContador();
    }

    @FXML
    public void filtrarAdolescentes() {
        String termo = txtPesquisa.getText();
        String termoTextual = PesquisaTextual.normalizar(termo);

        listaFiltrada.setPredicate(jovem -> {
            boolean combinaTexto = termo.isEmpty() ||
                    PesquisaTextual.normalizar(jovem.getNome()).contains(termoTextual) ||
                    jovem.getCpf().contains(termo) ||
                    (termo.matches("[0-9]+") && jovem.getCpf().replaceAll("\\D", "").contains(termo)) ||
                    PesquisaTextual.normalizar(jovem.getBairro()).contains(termoTextual);

            boolean combinaTipo = filtroTipoAtual.equals("Todos") || jovem.getMedida().contains(filtroTipoAtual);
            boolean combinaStatus = filtroStatusAtual.equals("Todos") || jovem.getStatus().equalsIgnoreCase(filtroStatusAtual);

            return combinaTexto && combinaTipo && combinaStatus
                    && (!chkRevisaoRetencao.isSelected() || periodoParaRevisao(jovem) != null);
        });

        atualizarContador();
    }

    private DesligamentoInstitucional periodoParaRevisao(AdolescenteDTO jovem) {
        return revisaoRetencao.get(Long.parseLong(jovem.getCpf().replaceAll("\\D", "")));
    }

    @FXML private void filtrarRetencao() {
        revisaoRetencao = Map.of();
        if (!chkRevisaoRetencao.isSelected()) {
            habilitarSituacoes(true);
            filtrarAdolescentes();
            listAdolescentes.refresh();
            return;
        }
        exigir(RETENCAO_CONSULTAR);
        habilitarSituacoes(false);
        filtroStatusAtual = "Todos";
        atualizarEstiloBotoesStatus(btnStatusTodos);
        filtrarAdolescentes();
        chkRevisaoRetencao.setDisable(true);
        lblTotalRegistros.setText("Consultando revisão de retenção…");
        ConsultaInterface.iniciar(chkRevisaoRetencao, new DesligamentoInstitucionalDAO()::listarParaRevisao, periodos -> {
            revisaoRetencao = periodos;
            chkRevisaoRetencao.setDisable(false);
            filtrarAdolescentes();
            listAdolescentes.refresh();
        }, falha -> {
            chkRevisaoRetencao.setSelected(false);
            chkRevisaoRetencao.setDisable(false);
            habilitarSituacoes(true);
            filtrarAdolescentes();
            lblTotalRegistros.setText("Não foi possível consultar a revisão de retenção.");
        });
    }

    private void habilitarSituacoes(boolean habilitado) {
        btnStatusAtivo.setDisable(!habilitado);
        btnStatusSuspenso.setDisable(!habilitado);
        btnStatusEncerrado.setDisable(!habilitado);
    }

    private void atualizarContador() {
        if (lblTotalRegistros != null) {
            lblTotalRegistros.setText(listaFiltrada.size() + " registro(s) encontrado(s)");
        }
    }

    @FXML public void filtrarTipoTodos(ActionEvent e) { filtroTipoAtual = "Todos"; atualizarEstiloBotoesTipo(btnTipoTodos); filtrarAdolescentes(); }
    @FXML public void filtrarTipoPsc(ActionEvent e) { filtroTipoAtual = "PSC"; atualizarEstiloBotoesTipo(btnTipoPsc); filtrarAdolescentes(); }
    @FXML public void filtrarTipoLa(ActionEvent e) { filtroTipoAtual = "LA"; atualizarEstiloBotoesTipo(btnTipoLa); filtrarAdolescentes(); }

    private void atualizarEstiloBotoesTipo(Button ativo) {
        btnTipoTodos.getStyleClass().remove("filter-btn-active"); btnTipoTodos.getStyleClass().add("filter-btn");
        btnTipoPsc.getStyleClass().remove("filter-btn-active"); btnTipoPsc.getStyleClass().add("filter-btn");
        btnTipoLa.getStyleClass().remove("filter-btn-active"); btnTipoLa.getStyleClass().add("filter-btn");
        ativo.getStyleClass().remove("filter-btn"); ativo.getStyleClass().add("filter-btn-active");
    }

    @FXML public void filtrarStatusTodos(ActionEvent e) { filtroStatusAtual = "Todos"; atualizarEstiloBotoesStatus(btnStatusTodos); filtrarAdolescentes(); }
    @FXML public void filtrarStatusAtivo(ActionEvent e) { filtroStatusAtual = "Ativo"; atualizarEstiloBotoesStatus(btnStatusAtivo); filtrarAdolescentes(); }
    @FXML public void filtrarStatusSuspenso(ActionEvent e) { filtroStatusAtual = "Em descumprimento"; atualizarEstiloBotoesStatus(btnStatusSuspenso); filtrarAdolescentes(); }
    @FXML public void filtrarStatusEncerrado(ActionEvent e) { filtroStatusAtual = "Em análise para extinção da medida"; atualizarEstiloBotoesStatus(btnStatusEncerrado); filtrarAdolescentes(); }

    private void atualizarEstiloBotoesStatus(Button ativo) {
        btnStatusTodos.getStyleClass().remove("filter-btn-active"); btnStatusTodos.getStyleClass().add("filter-btn");
        btnStatusAtivo.getStyleClass().remove("filter-btn-active"); btnStatusAtivo.getStyleClass().add("filter-btn");
        btnStatusSuspenso.getStyleClass().remove("filter-btn-active"); btnStatusSuspenso.getStyleClass().add("filter-btn");
        btnStatusEncerrado.getStyleClass().remove("filter-btn-active"); btnStatusEncerrado.getStyleClass().add("filter-btn");
        ativo.getStyleClass().remove("filter-btn"); ativo.getStyleClass().add("filter-btn-active");
    }

    @FXML
    public void clicarAdolescente(MouseEvent event) {
        AdolescenteDTO selecionado = listAdolescentes.getSelectionModel().getSelectedItem();
        if (selecionado != null) {
            try {
                Stage stage = (Stage) listAdolescentes.getScene().getWindow();
                DetalhesAdolescenteController.abrirPerfil(stage,selecionado);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @FXML public void abrirFrequencia(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/FrequenciaView.fxml", "Frequência mensal"); }

    @FXML public void irParaPainel(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/Dashboard.fxml", "Painel de Controle"); }
    @FXML public void irParaAgenda(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/AgendaView.fxml", "Agenda institucional"); }
    @FXML public void fazerLogout(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/Login.fxml", "Login"); }
    @FXML public void irParaRelatorios(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/RelatoriosView.fxml", "Relatórios"); }
    @FXML public void irParaEquipeTecnica(ActionEvent e) { NavegacaoUtil.mudarTela(e, "/View/EquipeTecnicaView.fxml", "Equipe Técnica"); }
    @FXML
    public void abrirTelaCadastro(ActionEvent event) {
        try { exigir(ADOLESCENTE_CADASTRAR); }
        catch(br.edu.unespar.trabalho.service.AcessoNegadoException negado) {
            new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.WARNING,negado.getMessage()).showAndWait();
            return;
        }

        NavegacaoUtil.mudarTela(event, "/View/CadastroAdolescenteView.fxml", "Novo Cadastro");
    }
}
