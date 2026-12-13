package br.edu.unespar.trabalho.controller;

import br.edu.unespar.trabalho.model.NivelAcesso;
import br.edu.unespar.trabalho.model.Operacao;
import br.edu.unespar.trabalho.service.PoliticaPermissoes;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

final class DialogoPermissoesIndividuais {
    private DialogoPermissoesIndividuais() { }

    static Optional<Map<Operacao, Boolean>> abrir(Window janela, NivelAcesso perfil,
                                                   Map<Operacao, Boolean> personalizacao) {
        var dialogo = new Dialog<Map<Operacao, Boolean>>();
        dialogo.initOwner(janela);
        dialogo.setTitle("Permissões individuais");
        dialogo.setHeaderText(perfil.getDescricao());

        var padrao = PoliticaPermissoes.padrao(perfil);
        var atuais = PoliticaPermissoes.efetivas(perfil, personalizacao);
        var itens = new EnumMap<Operacao, CheckBox>(Operacao.class);
        var grupos = new LinkedHashMap<String, VBox>();
        for (var operacao : Operacao.values()) {
            var item = new CheckBox(rotulo(operacao));
            item.setId("permissao_" + operacao.name());
            item.setSelected(atuais.contains(operacao));
            if (!PoliticaPermissoes.personalizavel(perfil, operacao)) {
                item.setDisable(true);
                item.setText(item.getText() + (PoliticaPermissoes.obrigatoria(perfil, operacao)
                        ? " (obrigatória)" : " (restrita para este perfil)"));
            }
            itens.put(operacao, item);
            grupos.computeIfAbsent(modulo(operacao), chave -> new VBox(6)).getChildren().add(item);
        }

        var secoes = new VBox(5);
        grupos.forEach((nome, itensDoModulo) -> {
            itensDoModulo.setPadding(new Insets(6));
            var secao = new TitledPane(nome, itensDoModulo);
            secao.setExpanded(false);
            secoes.getChildren().add(secao);
        });
        var rolagem = new ScrollPane(secoes);
        rolagem.setFitToWidth(true);
        rolagem.setPrefViewportHeight(340);
        rolagem.setPrefViewportWidth(445);
        var restaurar = new Button("Restaurar padrões");
        restaurar.setOnAction(evento -> itens.forEach((operacao, item) -> item.setSelected(padrao.contains(operacao))));
        var erro = new Label();
        erro.setWrapText(true);
        erro.setMaxWidth(445);
        erro.setStyle("-fx-text-fill: #a02020;");
        dialogo.getDialogPane().setContent(new VBox(8, rolagem, restaurar, erro));
        var confirmar = new ButtonType("Confirmar", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(confirmar, ButtonType.CANCEL);
        var confirmadas = new EnumMap<Operacao, Boolean>(Operacao.class);
        dialogo.getDialogPane().lookupButton(confirmar).addEventFilter(javafx.event.ActionEvent.ACTION, evento -> {
            var escolhidas = new EnumMap<Operacao, Boolean>(Operacao.class);
            itens.forEach((operacao, item) -> {
                if (!item.isDisable() && item.isSelected() != padrao.contains(operacao)) {
                    escolhidas.put(operacao, item.isSelected());
                }
            });
            try {
                var validadas = PoliticaPermissoes.validarPersonalizacao(perfil, escolhidas);
                confirmadas.clear();
                confirmadas.putAll(validadas);
            } catch (IllegalArgumentException ex) {
                erro.setText(ex.getMessage());
                evento.consume();
            }
        });
        dialogo.setResultConverter(botao -> botao == confirmar ? Map.copyOf(confirmadas) : null);
        return dialogo.showAndWait();
    }

    private static String modulo(Operacao operacao) {
        return switch (operacao.name().split("_", 2)[0]) {
            case "FREQUENCIA", "HORAS", "ATIVIDADE" -> "Frequência e atividades";
            case "PAINEL", "ADOLESCENTE", "REFERENCIA" -> "Painel e prontuário";
            case "FAMILIA", "SOCIAL", "SAUDE", "EDUCACAO", "SIGILOSO" -> "Família e fichas";
            case "MEDIDA" -> "Medidas socioeducativas";
            case "AGENDA" -> "Agenda";
            case "PIA", "DOCUMENTO" -> "PIA e documentos";
            case "RELATORIO" -> "Relatórios";
            case "RETENCAO" -> "Retenção";
            default -> "Contas e senhas";
        };
    }

    private static String rotulo(Operacao operacao) {
        return switch (operacao) {
            case SENHA_PROPRIA_ALTERAR -> "Alterar a própria senha";
            case FREQUENCIA_MEDIDA_VINCULAR -> "Consultar medidas elegíveis e vincular à frequência";
            case FREQUENCIA_EDITAR -> "Corrigir frequência, data e atividade";
            case FREQUENCIA_JUSTIFICATIVA_CONSULTAR -> "Consultar justificativas existentes";
            case FREQUENCIA_JUSTIFICATIVA_ALTERAR -> "Alterar justificativas existentes";
            case ATIVIDADE_CADASTRAR -> "Cadastrar atividade";
            case ATIVIDADE_GERENCIAR -> "Editar ou excluir atividades";
            case PERMISSAO_INDIVIDUAL_GERENCIAR -> "Gerenciar permissões individuais";
            case HORAS_PSC_CONSULTAR -> "Consultar horas de PSC";
            case HORAS_PSC_REGISTRAR -> "Registrar horas de PSC";
            default -> {
                var palavras = operacao.name().toLowerCase(Locale.ROOT).replace('_', ' ');
                yield Character.toUpperCase(palavras.charAt(0)) + palavras.substring(1);
            }
        };
    }
}
