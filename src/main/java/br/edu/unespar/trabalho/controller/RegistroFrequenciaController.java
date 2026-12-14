package br.edu.unespar.trabalho.controller;

import static br.edu.unespar.trabalho.service.AutorizacaoService.*;
import static br.edu.unespar.trabalho.model.Operacao.*;
import br.edu.unespar.trabalho.dao.*;
import br.edu.unespar.trabalho.model.*;
import br.edu.unespar.trabalho.util.ValidacaoFormulario;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.util.StringConverter;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Controla o registro, a correção e a exclusão de frequências pelo perfil ou pela planilha mensal.
 */
public class RegistroFrequenciaController {
    @FXML private Label lblAdolescente, lblMensagem;
    @FXML private DatePicker dpData, dpDataCorrecao;
    @FXML private javafx.scene.layout.HBox linhaDataCorrecao;
    @FXML private ListView<Frequencia> listaRegistros;
    @FXML private ComboBox<Atividade> cmbAtividade;
    @FXML private ComboBox<MedidaSocioeducativa> cmbMedida;
    @FXML private ComboBox<StatusPresenca> cmbStatus;
    @FXML private TextField txtHoras;
    @FXML private Button btnNovaAtividade, btnSemMedida, btnExcluirLancamento, btnSalvar;
    @FXML private Label lblHoras, lblMedida, lblObservacoes;
    @FXML private TextArea txtObservacoes;
    private long cpf;
    private Frequencia selecionada;
    private Integer medidaNaoElegivel;
    private boolean recarregandoMedidas;
    private Runnable aoSalvar = () -> {};
    private final FrequenciaDAO dao = new FrequenciaDAO();

    @FXML public void initialize() {
        br.edu.unespar.trabalho.util.DatasFormulario.configurar(dpData);
        br.edu.unespar.trabalho.util.DatasFormulario.configurar(dpDataCorrecao);
        ValidacaoFormulario.limitarInteiro(txtHoras,24,"Horas de PSC");


        exigir(FREQUENCIA_CONSULTAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnNovaAtividade, ATIVIDADE_CADASTRAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnExcluirLancamento, FREQUENCIA_EXCLUIR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(btnSemMedida, FREQUENCIA_MEDIDA_VINCULAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(cmbMedida, FREQUENCIA_MEDIDA_VINCULAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(lblMedida, FREQUENCIA_MEDIDA_VINCULAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(lblHoras, HORAS_PSC_CONSULTAR);
        br.edu.unespar.trabalho.util.ApresentacaoAcesso.aplicar(txtHoras, HORAS_PSC_CONSULTAR);
        if (!pode(FREQUENCIA_EDITAR)) {
            listaRegistros.setCellFactory(lista -> new ListCell<>() {
                @Override protected void updateItem(Frequencia item, boolean vazio) {
                    super.updateItem(item, vazio);
                    setText(vazio || item==null ? null : item.getNomeAtividade()+" · "+item.getStatusPresenca());
                }
            });
        }
        cmbStatus.setItems(FXCollections.observableArrayList(StatusPresenca.values()));
        cmbMedida.setConverter(new StringConverter<>() {
            public String toString(MedidaSocioeducativa m) { return m == null ? "" : m.getTipoMedida() + " · #" + m.getIdMedida(); }
            public MedidaSocioeducativa fromString(String s) { return null; }
        });
        cmbAtividade.setConverter(new StringConverter<>() {
            public String toString(Atividade a) { return a==null?"":a.getNomeAtividade(); }
            public Atividade fromString(String s) { return null; }
        });
        cmbStatus.valueProperty().addListener((o,a,b)-> {
            atualizarHoras(selecionada==null);
            atualizarJustificativa();
        });
        cmbAtividade.valueProperty().addListener((o,a,b)-> {
            atualizarHoras(selecionada==null);
        });
        cmbMedida.valueProperty().addListener((o,a,b)-> {
            if (recarregandoMedidas) return;
            if (b != null) medidaNaoElegivel = null;
            atualizarHoras(selecionada==null);
        });
        dpData.valueProperty().addListener((o,a,b)-> { if(cpf!=0 && b!=null) carregarDia(); });
        dpDataCorrecao.valueProperty().addListener((o,a,b) -> {
            if (selecionada == null || b == null) return;
            Integer medida = cmbMedida.getValue() == null ? medidaNaoElegivel
                    : Integer.valueOf(cmbMedida.getValue().getIdMedida());
            try { carregarMedidas(b, medida); }
            catch (RuntimeException e) { erro(e); }
        });
        listaRegistros.getSelectionModel().selectedItemProperty().addListener((o,a,b)-> {
            if (b != null && (pode(FREQUENCIA_EDITAR) || pode(FREQUENCIA_EXCLUIR))) preencher(b);
        });
    }

    private void atualizarHoras(boolean sugerir) {
        boolean contabiliza=pode(HORAS_PSC_REGISTRAR) && cmbStatus.getValue()==StatusPresenca.PRESENTE
                && cmbMedida.getValue()!=null && cmbMedida.getValue().isPSC();
        txtHoras.setDisable(!contabiliza);
        if(!contabiliza && medidaNaoElegivel == null) txtHoras.setText(selecionada != null && !pode(HORAS_PSC_REGISTRAR)
                ? Integer.toString(selecionada.getHorasContabilizadas()) : "0");
        else if(contabiliza && sugerir) ValidacaoFormulario.carregarExistente(txtHoras,
                cmbAtividade.getValue()==null ? "0" : Integer.toString(cmbAtividade.getValue().getCargaHoraria()));
    }

    public void carregar(long cpf,LocalDate data,Runnable retorno) {
        exigir(FREQUENCIA_CONSULTAR);

        this.cpf=cpf; this.aoSalvar=retorno;
        Adolescente a=new AdolescenteDAO().listarParaFrequencia().stream().filter(p -> p.getCpf()==cpf).findFirst().orElse(null);
        if(a==null) throw new IllegalArgumentException("Adolescente não encontrado.");
        String identificador = a.getCpfFormatado();
        if (!pode(ADOLESCENTE_CONSULTAR))
            identificador = "final do CPF " + String.format("%011d",a.getCpf()).substring(7);
        lblAdolescente.setText(a.getNomeCompleto()+" · "+identificador);
        cmbAtividade.setItems(FXCollections.observableArrayList(new AtividadeDAO().listar()));
        dpData.setValue(data);
    }

    private void carregarDia() {
        try {
            selecionada=null;
            listaRegistros.setItems(FXCollections.observableArrayList(dao.listar(cpf,dpData.getValue(),dpData.getValue())));
            novo();
        } catch(RuntimeException e) { erro(e); }
    }

    private void carregarMedidas(LocalDate data, Integer medidaAtual) {
        boolean podeVincular = pode(FREQUENCIA_MEDIDA_VINCULAR);
        var elegiveis = podeVincular
                ? new MedidaSocioeducativaDAO().listarElegiveisParaFrequencia(cpf, data)
                : java.util.List.<MedidaSocioeducativa>of();
        var medida = elegiveis.stream().filter(m -> Objects.equals(medidaAtual,m.getIdMedida())).findFirst().orElse(null);
        medidaNaoElegivel = medida == null && podeVincular ? medidaAtual : null;
        recarregandoMedidas = true;
        try {
            cmbMedida.setItems(FXCollections.observableArrayList(elegiveis));
            cmbMedida.setValue(medida);
        } finally {
            recarregandoMedidas = false;
        }
        atualizarHoras(false);
        if (medidaNaoElegivel != null)
            lblMensagem.setText("A medida anterior não abrange essa data. Selecione uma medida vigente ou use Sem vínculo.");
    }

    private void atualizarJustificativa() {
        boolean podeLer = pode(FREQUENCIA_JUSTIFICATIVA_CONSULTAR);
        boolean editavel = selecionada == null ? pode(FREQUENCIA_REGISTRAR) : pode(FREQUENCIA_EDITAR)
                && (pode(FREQUENCIA_JUSTIFICATIVA_ALTERAR) || podeInformarJustificativa());
        boolean mostrar = editavel || selecionada != null && podeLer;
        txtObservacoes.setVisible(mostrar);
        txtObservacoes.setManaged(mostrar);
        lblObservacoes.setVisible(mostrar);
        lblObservacoes.setManaged(mostrar);
        txtObservacoes.setEditable(editavel);
    }

    private boolean podeInformarJustificativa() {
        return selecionada != null && selecionada.getStatusPresenca() != StatusPresenca.FALTA_JUSTIFICADA
                && cmbStatus.getValue() == StatusPresenca.FALTA_JUSTIFICADA;
    }

    private void modoEdicao(boolean correcao) {
        boolean gravar = pode(correcao ? FREQUENCIA_EDITAR : FREQUENCIA_REGISTRAR);
        linhaDataCorrecao.setVisible(correcao && gravar);
        linhaDataCorrecao.setManaged(linhaDataCorrecao.isVisible());
        btnSalvar.setDisable(!gravar);
        btnExcluirLancamento.setDisable(!correcao);
        cmbAtividade.setDisable(!gravar);
        cmbMedida.setDisable(!gravar);
        btnSemMedida.setDisable(!gravar);
        cmbStatus.setDisable(!gravar);
    }

    @FXML public void novo() {
        selecionada=null; listaRegistros.getSelectionModel().clearSelection();
        modoEdicao(false);
        carregarMedidas(dpData.getValue(), null);
        cmbAtividade.setValue(null); cmbMedida.setValue(cmbMedida.getItems().size()==1?cmbMedida.getItems().getFirst():null);
        cmbStatus.setValue(StatusPresenca.PRESENTE); txtHoras.setText("0"); txtObservacoes.clear();
        atualizarHoras(false);
        atualizarJustificativa();
        lblMensagem.setText(pode(FREQUENCIA_EDITAR) ? "Novo lançamento. Para corrigir um existente, selecione-o na lista." : "Novo lançamento.");
    }

    private void preencher(Frequencia f) {
        selecionada=f; cmbAtividade.setValue(cmbAtividade.getItems().stream().filter(a->a.getIdAtividade()==f.getIdAtividade()).findFirst().orElse(null));
        modoEdicao(true);
        dpDataCorrecao.setValue(f.getDataPresenca());
        carregarMedidas(f.getDataPresenca(), f.getIdMedida());
        cmbStatus.setValue(f.getStatusPresenca());
        ValidacaoFormulario.carregarExistente(txtHoras,Integer.toString(f.getHorasContabilizadas()));
        atualizarHoras(false);
        txtObservacoes.setText(f.getObservacoes()==null ? "" : f.getObservacoes());
        atualizarJustificativa();
        if (medidaNaoElegivel == null)
            lblMensagem.setText(pode(FREQUENCIA_EDITAR) ? "Corrija os campos necessários e salve." : "Lançamento selecionado.");
    }

    @FXML public void semMedida() { medidaNaoElegivel = null; cmbMedida.setValue(null); atualizarHoras(false); }

    @FXML public void salvar() {
        try { exigir(selecionada==null ? FREQUENCIA_REGISTRAR : FREQUENCIA_EDITAR); }
        catch(br.edu.unespar.trabalho.service.AcessoNegadoException negado) {
            new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.WARNING,negado.getMessage()).showAndWait();
            return;
        }

        try {
            LocalDate dataAnterior = dpData.getValue();
            dpData.commitValue();
            if (dpData.getValue() == null) throw new IllegalArgumentException("Informe a data do encontro.");
            if (!dpData.getValue().equals(dataAnterior)) {
                lblMensagem.setText("Data alterada. Confira os registros do dia e preencha o lançamento.");
                return;
            }
            if(cmbAtividade.getValue()==null) throw new IllegalArgumentException("Selecione uma atividade.");
            if (selecionada != null) dpDataCorrecao.commitValue();
            if (medidaNaoElegivel != null)
                throw new IllegalArgumentException("A medida anterior não abrange essa data. Selecione uma medida vigente ou use Sem vínculo.");
            boolean novo = selecionada == null;
            int atividade = cmbAtividade.getValue().getIdAtividade();
            LocalDate data = novo ? dpData.getValue() : dpDataCorrecao.getValue();
            if (data == null) throw new IllegalArgumentException("Informe a data corrigida.");
            StatusPresenca status = cmbStatus.getValue();
            if (status == null) throw new IllegalArgumentException("Informe a situação da frequência.");
            var medida = cmbMedida.getValue();
            Integer idMedida = medida == null ? null : medida.getIdMedida();
            boolean alterarVinculo = novo || pode(FREQUENCIA_MEDIDA_VINCULAR)
                    && !Objects.equals(idMedida, selecionada.getIdMedida());
            if (!novo && alterarVinculo && status == StatusPresenca.PRESENTE
                    && selecionada.getHorasContabilizadas() > 0 && (medida == null || !medida.isPSC())) {
                var aviso = new Alert(Alert.AlertType.CONFIRMATION,
                        "O novo vínculo não contabiliza as horas de PSC deste lançamento. Deseja continuar?",
                        ButtonType.YES, ButtonType.NO);
                if (lblMensagem.getScene() != null) aviso.initOwner(lblMensagem.getScene().getWindow());
                if (aviso.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
            }
            Frequencia f = new Frequencia();
            f.setCpfAdolescente(cpf);
            if (novo || atividade != selecionada.getIdAtividade()) f.setIdAtividade(atividade);
            if (novo || !data.equals(selecionada.getDataPresenca())) f.setDataPresenca(data);
            if (novo || status != selecionada.getStatusPresenca()) f.setStatusPresenca(status);
            if (alterarVinculo) f.setIdMedida(idMedida);
            if (pode(HORAS_PSC_REGISTRAR)) {
                int horas = status == StatusPresenca.PRESENTE && medida != null && medida.isPSC()
                        ? Integer.parseInt(txtHoras.getText().trim()) : 0;
                if (novo || horas != selecionada.getHorasContabilizadas()) f.setHorasCumpridas(horas);
            }
            if (txtObservacoes.isEditable() && txtObservacoes.isVisible()
                    && (novo || !Objects.toString(selecionada.getObservacoes(), "").equals(txtObservacoes.getText())))
                f.setObservacoes(txtObservacoes.getText());
            if (novo) dao.registrar(f); else dao.atualizar(selecionada, f, alterarVinculo);
            carregarDia(); aoSalvar.run(); lblMensagem.setText("Frequência salva. Totais recalculados.");
        } catch(NumberFormatException e) { lblMensagem.setText("Informe horas inteiras entre 0 e 24."); }
        catch(java.time.DateTimeException e) { lblMensagem.setText("Informe uma data existente no formato DD/MM/AAAA."); }
        catch(RuntimeException e) { erro(e); }
    }

    @FXML public void excluir() {
        try { exigir(FREQUENCIA_EXCLUIR); }
        catch(br.edu.unespar.trabalho.service.AcessoNegadoException negado) {
            new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.WARNING,negado.getMessage()).showAndWait();
            return;
        }

        if(selecionada==null) { lblMensagem.setText("Selecione o lançamento a excluir."); return; }
        Alert aviso=new Alert(Alert.AlertType.CONFIRMATION,"Excluir este lançamento? As horas serão recalculadas.",ButtonType.YES,ButtonType.NO);
        if(aviso.showAndWait().orElse(ButtonType.NO)!=ButtonType.YES) return;
        try {
            boolean excluiu=dao.excluir(selecionada);
            carregarDia(); aoSalvar.run();
            lblMensagem.setText(excluiu ? "Frequência excluída. Totais recalculados."
                    : "O lançamento já foi removido. A lista foi atualizada.");
        }
        catch(RuntimeException e) { erro(e); }
    }

    @FXML public void novaAtividade() {
        try { exigir(ATIVIDADE_CADASTRAR); }
        catch(br.edu.unespar.trabalho.service.AcessoNegadoException negado) {
            new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.WARNING,negado.getMessage()).showAndWait();
            return;
        }

        TextInputDialog nome=new TextInputDialog(); nome.setHeaderText("Nome da atividade (até 25 caracteres)");
        ValidacaoFormulario.limitarTexto(nome.getEditor(),25,"Nome da atividade");
        var n=nome.showAndWait(); if(n.isEmpty()) return;
        TextInputDialog carga=new TextInputDialog("4"); carga.setHeaderText("Carga horária do encontro (1 a 24 horas inteiras)");
        ValidacaoFormulario.limitarInteiro(carga.getEditor(),24,"Carga horária");
        var h=carga.showAndWait(); if(h.isEmpty()) return;
        try {
            int horas=Integer.parseInt(h.get().trim());
            if(horas<1 || horas>24) throw new IllegalArgumentException("Informe uma carga horária de 1 a 24 horas.");
            Atividade a=new Atividade(); a.setNomeAtividade(ValidacaoFormulario.texto(n.get(),25,"Nome da atividade",true)); a.setCargaHoraria(horas);
            if(!new AtividadeDAO().inserir(a)) throw new IllegalStateException("Não foi possível cadastrar a atividade.");
            cmbAtividade.setItems(FXCollections.observableArrayList(new AtividadeDAO().listar()));
            cmbAtividade.setValue(cmbAtividade.getItems().stream().filter(x->x.getIdAtividade()==a.getIdAtividade()).findFirst().orElse(null));
        } catch(RuntimeException e) { erro(e); }
    }

    private void erro(RuntimeException e) { lblMensagem.setText(e.getMessage()); if(!(e instanceof IllegalArgumentException)) e.printStackTrace(); }

    public static void abrir(long cpf,LocalDate data,Runnable retorno) {
        abrir(cpf, data, retorno, null);
    }

    public static void abrir(Frequencia frequencia, Runnable retorno) {
        abrir(frequencia.getCpfAdolescente(), frequencia.getDataPresenca(), retorno, frequencia);
    }

    private static void abrir(long cpf, LocalDate data, Runnable retorno, Frequencia frequencia) {
        try {
            FXMLLoader loader=new FXMLLoader(RegistroFrequenciaController.class.getResource("/View/RegistroFrequenciaView.fxml"));
            Parent root=loader.load();
            RegistroFrequenciaController controller=loader.getController(); controller.carregar(cpf,data,retorno);
            if (frequencia != null) {
                controller.listaRegistros.getItems().stream()
                        .filter(f -> f.getIdAtividade() == frequencia.getIdAtividade())
                        .findFirst().ifPresent(f -> controller.listaRegistros.getSelectionModel().select(f));
            }
            Dialog<ButtonType> dialogo=new Dialog<>(); dialogo.setTitle(pode(FREQUENCIA_EDITAR) ? "Registrar / corrigir frequência" : "Registrar frequência");
            dialogo.getDialogPane().setContent(root); dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            dialogo.setResizable(true); dialogo.showAndWait();
        } catch(Exception e) { e.printStackTrace(); new Alert(Alert.AlertType.ERROR,"Não foi possível abrir a frequência: "+e.getMessage()).showAndWait(); }
    }
}
