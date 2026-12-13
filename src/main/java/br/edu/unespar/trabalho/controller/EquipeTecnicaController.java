package br.edu.unespar.trabalho.controller;

import br.edu.unespar.trabalho.dao.EquipeTecnicaDAO;
import br.edu.unespar.trabalho.model.*;
import br.edu.unespar.trabalho.service.AutorizacaoService;
import br.edu.unespar.trabalho.util.*;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.geometry.Insets;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Objects;
import static br.edu.unespar.trabalho.model.Operacao.*;

/** Administração de profissionais e contas, preservando vínculos ao desativar. */
public class EquipeTecnicaController {
    @FXML private TextField txtPesquisa;
    @FXML private Label lblTotalRegistros;
    @FXML private ListView<EquipeTecnica> listMembros;
    @FXML private Button btnCargoTodos,btnCargoAssistente,btnCargoPsicologo,btnCargoPedagogo,btnCargoEducadorSocial;
    private static final String EDUCADOR_SOCIAL = "Educador Social";
    private final EquipeTecnicaDAO dao=new EquipeTecnicaDAO();
    private List<EquipeTecnica> membros=List.of();
    private String cargo="";

    @FXML public void initialize() {
        AutorizacaoService.exigir(USUARIO_GERENCIAR);
        listMembros.setPlaceholder(new Label("Nenhum profissional cadastrado."));
        listMembros.setCellFactory(lista -> new ListCell<>() {
            @Override protected void updateItem(EquipeTecnica m,boolean vazio) {
                super.updateItem(m,vazio); setText(null); setGraphic(null);
                if(vazio || m==null) return;
                VBox dados=new VBox(4,new Label(m.getNomeCompleto()),new Label(m.getCargoFuncao()+" · "+m.getLogin()),
                        new Label(m.getNivelAcesso()+" · "+(m.isAtivo()?"Conta ativa":"Conta desativada")));
                if (m.getIdentificadorProfissional() != null) {
                    Label identificador = new Label("Identificador profissional: " + m.getIdentificadorProfissional());
                    identificador.setWrapText(true);
                    dados.getChildren().add(identificador);
                }
                dados.setMinWidth(0);
                Region espaco=new Region(); HBox.setHgrow(espaco,Priority.ALWAYS);
                Button editar=new Button("Editar"),senha=new Button("Redefinir senha"),ativo=new Button(m.isAtivo()?"Desativar":"Reativar");
                editar.setOnAction(e -> abrirFormulario(m)); senha.setOnAction(e -> redefinirSenha(m));
                ativo.setOnAction(e -> alterarAtivo(m));
                HBox linha=new HBox(12,dados,espaco,editar,senha,ativo); linha.setPadding(new Insets(12)); setGraphic(linha);
            }
        });
        atualizar();
    }

    private void atualizar() {
        membros=dao.listar(); filtrarMembros();
    }

    @FXML public void filtrarMembros() {
        AutorizacaoService.exigir(EQUIPE_CONSULTAR);
        String termo=txtPesquisa.getText()==null?"":txtPesquisa.getText().trim().toLowerCase(Locale.ROOT);
        String termoTextual=PesquisaTextual.normalizar(termo);
        String cargoTextual=PesquisaTextual.normalizar(cargo);
        var resultado=membros.stream().filter(m -> {
            String nomeECargo=m.getNomeCompleto()+" "+m.getCargoFuncao();
            return (PesquisaTextual.normalizar(nomeECargo).contains(termoTextual)
                    || (nomeECargo+" "+m.getLogin()).toLowerCase(Locale.ROOT).contains(termo)
                    || Objects.toString(m.getIdentificadorProfissional(),"").toLowerCase(Locale.ROOT).contains(termo))
                    && PesquisaTextual.normalizar(m.getCargoFuncao()).contains(cargoTextual);
        }).toList();
        listMembros.setItems(FXCollections.observableArrayList(resultado)); lblTotalRegistros.setText(resultado.size()+" profissional(is)");
    }
    private void filtrarCargo(String valor,Button ativo) {
        cargo=valor;
        for(Button b:List.of(btnCargoTodos,btnCargoAssistente,btnCargoPsicologo,btnCargoPedagogo,btnCargoEducadorSocial)) {
            b.getStyleClass().removeAll("filter-btn","filter-btn-active"); b.getStyleClass().add(b==ativo?"filter-btn-active":"filter-btn");
        }
        filtrarMembros();
    }
    @FXML public void filtrarCargoTodos(ActionEvent e) { filtrarCargo("",btnCargoTodos); }
    @FXML public void filtrarCargoAssistente(ActionEvent e) { filtrarCargo("assistente",btnCargoAssistente); }
    @FXML public void filtrarCargoPsicologo(ActionEvent e) { filtrarCargo("psic",btnCargoPsicologo); }
    @FXML public void filtrarCargoPedagogo(ActionEvent e) { filtrarCargo("pedagog",btnCargoPedagogo); }
    @FXML public void filtrarCargoEducadorSocial(ActionEvent e) { filtrarCargo(EDUCADOR_SOCIAL,btnCargoEducadorSocial); }
    @FXML public void novoMembro() { abrirFormulario(null); }

    private void abrirFormulario(EquipeTecnica selecionado) {
        AutorizacaoService.exigir(USUARIO_GERENCIAR);
        EquipeTecnica existente = selecionado == null ? null : dao.buscarPorCpf(selecionado.getCpf());
        if (selecionado != null && existente == null) {
            atualizar();
            return;
        }
        Dialog<ButtonType> dialogo=new Dialog<>(); dialogo.setTitle(existente==null?"Cadastrar profissional e conta":"Editar profissional e conta");
        dialogo.initOwner(listMembros.getScene().getWindow());
        GridPane grade=new GridPane(); grade.setHgap(14); grade.setVgap(10); grade.setPadding(new Insets(20));
        TextField cpf=new TextField(),nome=new TextField(),contato=new TextField(),email=new TextField(),login=new TextField();
        TextField identificador = new TextField();
        Label rotuloIdentificador = new Label("Identificador profissional");
        rotuloIdentificador.setLabelFor(identificador);
        List<String> cargos = new ArrayList<>(List.of("Assistente Social", "Psicólogo", "Pedagogo", "Educador", EDUCADOR_SOCIAL));
        for (EquipeTecnica membro : membros)
            if (membro.getCargoFuncao()!=null && !membro.getCargoFuncao().isBlank() && !cargos.contains(membro.getCargoFuncao()))
                cargos.add(membro.getCargoFuncao());
        ComboBox<String> funcao=new ComboBox<>(FXCollections.observableArrayList(cargos));
        funcao.setEditable(true);
        funcao.getEditor().setPromptText("Selecione ou digite um cargo");
        funcao.getEditor().setStyle("-fx-text-fill: #2b2b2b; -fx-background-color: white;");
        DatePicker nascimento=new DatePicker(); ComboBox<NivelAcesso> perfil=new ComboBox<>(FXCollections.observableArrayList(NivelAcesso.values()));
        perfil.setId("perfilProfissional");
        DatasFormulario.configurarDigitacao(nascimento);
        configurarSeletorPerfil(perfil);
        CheckBox ativo=new CheckBox("Conta ativa"); ativo.setSelected(true);
        FormularioNovaSenha senhas = existente == null ? new FormularioNovaSenha() : null;
        Label erro=new Label(); erro.setWrapText(true); erro.setMaxWidth(480); erro.setStyle("-fx-text-fill: #a02020;");
        String[] rotulos={"CPF *","Nome completo *","Nascimento *","Telefone com DDD","E-mail","Cargo / função *","Login *","Perfil *"};
        var configuracao = new javafx.beans.property.SimpleObjectProperty<java.util.Map<Operacao, Boolean>>();
        var personalizar = new Button("Personalizar");
        personalizar.setId("personalizarPermissoes");
        boolean propriaConta = existente != null && Sessao.getUsuarioLogado().getCpfEquipe() == existente.getCpf();
        perfil.setDisable(propriaConta);
        personalizar.disableProperty().bind(perfil.valueProperty().isNull().or(
                new javafx.beans.property.SimpleBooleanProperty(propriaConta)));
        perfil.valueProperty().addListener((obs, anterior, novo) -> configuracao.set(null));
        personalizar.setOnAction(evento -> {
            try {
                AutorizacaoService.exigir(PERMISSAO_INDIVIDUAL_GERENCIAR);
                var atuais = configuracao.get();
                if (atuais == null) atuais = existente != null && existente.getNivelAcesso() == perfil.getValue()
                        ? existente.getPermissoesIndividuais() : java.util.Map.of();
                DialogoPermissoesIndividuais.abrir(dialogo.getDialogPane().getScene().getWindow(), perfil.getValue(), atuais)
                        .ifPresent(configuracao::set);
            } catch (RuntimeException ex) {
                erro.setText(ex.getMessage());
            }
        });
        javafx.scene.Node[] campos={cpf,nome,nascimento,contato,email,funcao,login,new HBox(8,perfil,personalizar)};
        if (existente!=null) rotulos[0]="CPF";
        for(int i=0;i<campos.length;i++) grade.addRow(i,new Label(rotulos[i]),campos[i]);
        grade.addRow(campos.length, rotuloIdentificador, identificador);
        grade.add(ativo,1,campos.length+1);
        MascarasFormulario.cpf(cpf);
        MascarasFormulario.telefone(contato);
        ValidacaoFormulario.limitarTexto(nome,80,"Nome");
        ValidacaoFormulario.limitarTexto(email,90,"E-mail");
        ValidacaoFormulario.limitarTexto(funcao.getEditor(),60,"Cargo ou função");
        ValidacaoFormulario.filtrar(login,texto -> texto.matches("[a-zA-Z0-9._-]{0,100}"),
                "Login: até 100 letras sem acento, números, ponto, hífen ou sublinhado.");
        if(senhas!=null) grade.add(senhas,0,campos.length+2,2,1);
        else {
            cpf.setText(String.format("%011d",existente.getCpf()));
            cpf.setDisable(true); nome.setText(existente.getNomeCompleto());
            MascarasFormulario.carregarTelefoneExistente(contato,existente.getContato());
            nascimento.setValue(existente.getDataNascimento()); email.setText(existente.getEmail());
            identificador.setText(Objects.toString(existente.getIdentificadorProfissional(),""));
            funcao.setValue(existente.getCargoFuncao()); ValidacaoFormulario.carregarExistente(login,existente.getLogin()); perfil.setValue(existente.getNivelAcesso()); ativo.setSelected(existente.isAtivo());
        }
        grade.add(erro,0,campos.length+3,2,1);
        if (senhas == null) {
            dialogo.getDialogPane().setContent(grade);
        } else {
            ScrollPane rolagem = new ScrollPane(grade);
            rolagem.setFitToWidth(true);
            rolagem.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            rolagem.setPrefViewportHeight(Math.max(220, Math.min(610, dialogo.getOwner().getHeight() - 110)));
            dialogo.getDialogPane().setContent(rolagem);
        }
        ButtonType salvar=new ButtonType("Salvar",ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(salvar,ButtonType.CANCEL);
        if (senhas != null) dialogo.getDialogPane().lookupButton(salvar).disableProperty().bind(senhas.prontaProperty().not());
        dialogo.getDialogPane().lookupButton(salvar).addEventFilter(ActionEvent.ACTION,event -> {
            try {
                AutorizacaoService.exigir(USUARIO_GERENCIAR);
                String cpfDigitos = Formatadores.soDigitos(cpf.getText());
                if(existente==null && !MascarasFormulario.cpfValido(cpf.getText())) throw new IllegalArgumentException(MascarasFormulario.CPF_INVALIDO);
                String telefone = Objects.toString(contato.getText(),"");
                if (!telefone.isBlank() && !MascarasFormulario.telefoneValidoOuExistente(
                        telefone, existente==null ? null : existente.getContato()))
                    throw new IllegalArgumentException(MascarasFormulario.TELEFONE_INVALIDO);
                String cargoSelecionado = ValidacaoFormulario.texto(funcao.getEditor().getText(),60,"Cargo ou função",true);
                nascimento.commitValue();
                EquipeTecnica m=new EquipeTecnica(); m.setCpf(Long.parseLong(cpfDigitos)); m.setNomeCompleto(ValidacaoFormulario.texto(nome.getText(),80,"Nome",true));
                m.setDataNascimento(nascimento.getValue()); m.setContato(telefone); m.setEmail(ValidacaoFormulario.email(email.getText(),existente==null ? null : existente.getEmail()));
                m.setCargoFuncao(cargoSelecionado); m.setLogin(login.getText()); m.setNivelAcesso(perfil.getValue()); m.setAtivo(ativo.isSelected());
                m.setIdentificadorProfissional(identificador.getText());
                if(senhas!=null) m.setSenha(senhas.senhaValidada());
                try {
                    if (existente != null && existente.getNivelAcesso() != m.getNivelAcesso()) {
                        var confirmacao = new Alert(Alert.AlertType.CONFIRMATION,
                                "A troca de perfil remove as personalizações anteriores. Deseja aplicar o novo perfil?",
                                ButtonType.OK, ButtonType.CANCEL);
                        confirmacao.initOwner(dialogo.getDialogPane().getScene().getWindow());
                        if (confirmacao.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                            event.consume();
                            return;
                        }
                    }
                    if (existente == null) dao.inserir(m, configuracao.get());
                    else dao.atualizar(m, configuracao.get(), existente.getVersaoSessao());
                }
                finally { m.setSenha(null); }
                if(Sessao.validarContaAtual()) atualizar();
            } catch(java.time.DateTimeException ex) {
                erro.setText(DatasFormulario.DATA_INVALIDA); event.consume();
            } catch(RuntimeException ex) { erro.setText(ex.getMessage()); event.consume(); }
        });
        try { dialogo.showAndWait(); }
        finally { if (senhas != null) senhas.limpar(); }
    }

    private void configurarSeletorPerfil(ComboBox<NivelAcesso> perfil) {
        ListCell<NivelAcesso> valorSelecionado = new ListCell<>() {
            @Override protected void updateItem(NivelAcesso item, boolean vazio) {
                super.updateItem(item, vazio);
                setText(vazio || item == null ? null : item.getDescricao());
            }
        };
        valorSelecionado.setStyle("-fx-text-fill: #2b2b2b; -fx-background-color: white;");
        perfil.setButtonCell(valorSelecionado);
        perfil.setCellFactory(lista -> {
            ListCell<NivelAcesso> opcao = new ListCell<>() {
                @Override protected void updateItem(NivelAcesso item, boolean vazio) {
                    super.updateItem(item, vazio);
                    setText(vazio || item == null ? null : item.getDescricao());
                }
            };
            opcao.selectedProperty().addListener((observavel, anterior, selecionado) ->
                    opcao.setStyle(selecionado
                            ? "-fx-text-fill: white; -fx-background-color: #19523e;"
                            : "-fx-text-fill: #2b2b2b; -fx-background-color: white;"));
            opcao.setStyle("-fx-text-fill: #2b2b2b; -fx-background-color: white;");
            return opcao;
        });
    }

    private void alterarAtivo(EquipeTecnica m) {
        AutorizacaoService.exigir(USUARIO_GERENCIAR);
        if(new Alert(Alert.AlertType.CONFIRMATION,(m.isAtivo()?"Desativar":"Reativar")+" esta conta? Os vínculos serão preservados.",ButtonType.YES,ButtonType.NO)
                .showAndWait().orElse(ButtonType.NO)!=ButtonType.YES) return;
        try { dao.definirAtivo(m.getCpf(),!m.isAtivo()); if(Sessao.validarContaAtual()) atualizar(); }
        catch(RuntimeException ex) { new Alert(Alert.AlertType.WARNING,ex.getMessage()).showAndWait(); }
    }

    private void redefinirSenha(EquipeTecnica m) {
        AutorizacaoService.exigir(USUARIO_GERENCIAR);
        Dialog<ButtonType> dialogo=new Dialog<>(); dialogo.setTitle("Redefinir senha"); dialogo.initOwner(listMembros.getScene().getWindow());
        FormularioNovaSenha senhas = new FormularioNovaSenha();
        Label erro=new Label();
        erro.setWrapText(true);
        dialogo.getDialogPane().setContent(new VBox(8,senhas,erro));
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK,ButtonType.CANCEL);
        dialogo.getDialogPane().lookupButton(ButtonType.OK).disableProperty().bind(senhas.prontaProperty().not());
        dialogo.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION,event -> {
            try {
                dao.redefinirSenha(m.getCpf(),senhas.senhaValidada());
            } catch(RuntimeException ex) { erro.setText(ex.getMessage()); event.consume(); }
        });
        try { dialogo.showAndWait(); }
        finally { senhas.limpar(); }
    }
    @FXML public void irParaPainel(ActionEvent e) { NavegacaoUtil.mudarTela(e,"/View/Dashboard.fxml","Painel"); }
    @FXML public void irParaDashboard(ActionEvent e) { irParaPainel(e); }
    @FXML public void irParaAdolescentes(ActionEvent e) { NavegacaoUtil.mudarTela(e,"/View/AdolescentesView.fxml","Adolescentes"); }
    @FXML public void irParaAgenda(ActionEvent e) { NavegacaoUtil.mudarTela(e,"/View/AgendaView.fxml","Agenda"); }
    @FXML public void irParaRelatorios(ActionEvent e) { NavegacaoUtil.mudarTela(e,"/View/RelatoriosView.fxml","Relatórios"); }
    @FXML public void irParaEquipeTecnica(ActionEvent e) { }
    @FXML public void fazerLogout(ActionEvent e) { NavegacaoUtil.mudarTela(e,"/View/Login.fxml","Login"); }
}
