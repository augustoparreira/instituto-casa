package br.edu.unespar.trabalho.util;

import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/** Avatar decorativo para identificações que já exibem o nome ao lado. */
public final class AvatarIniciais extends StackPane {
    private final Label iniciais = new Label();

    public AvatarIniciais() {
        Circle fundo = new Circle(18, Color.web("#e8f3ee"));
        iniciais.setStyle("-fx-text-fill: #19523e; -fx-font-weight: bold; -fx-font-size: 12px;");
        getChildren().addAll(fundo, iniciais);
        setMouseTransparent(true);
    }

    public void setNome(String nome) {
        iniciais.setText(nome == null || nome.isBlank() ? "" : Formatadores.iniciais(nome));
    }
}
