package br.edu.unespar.trabalho.dao;

import static br.edu.unespar.trabalho.service.AutorizacaoService.*;
import static br.edu.unespar.trabalho.model.Operacao.*;
import br.edu.unespar.trabalho.model.RelatorioItem;
import br.edu.unespar.trabalho.util.ConnectionFactory;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Mantém a listagem legada de documentos; a remoção altera apenas a coleção em memória.
 */
public class RelatorioDAO {

    private static RelatorioDAO instance;
    private final ObservableList<RelatorioItem> listaRelatorios;
    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private RelatorioDAO() {
        listaRelatorios = FXCollections.observableArrayList();
        carregarDoBanco();
    }

    public static synchronized RelatorioDAO getInstance() {
        if (instance == null) {
            instance = new RelatorioDAO();
        }
        return instance;
    }

    public ObservableList<RelatorioItem> getListaRelatorios() {
        exigir(RELATORIO_CONSULTAR);

        return listaRelatorios;
    }

    private void carregarDoBanco() {
        exigir(RELATORIO_CONSULTAR);

        listaRelatorios.clear();
        String sql = "SELECT id_documento, tipo, data_geracao, status_envio FROM Documento ORDER BY data_geracao DESC";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                String titulo = "Documento Institucional #" + rs.getInt("id_documento");
                String categoria = rs.getString("tipo");
                String parecer = rs.getString("status_envio");
                String data = rs.getDate("data_geracao").toLocalDate().format(formatter);

                listaRelatorios.add(new RelatorioItem(titulo, categoria, parecer, data));
            }
        } catch (SQLException e) {
            System.err.println("Erro ao carregar relatórios: " + e.getMessage());
        }
    }

    public void adicionar(RelatorioItem item) {
        exigir(RELATORIO_ALTERAR);

        String sql = "INSERT INTO Documento (id_documento, tipo, data_geracao, status_envio, cpf_adolescente) VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = ConexaoEscrita.abrir(RELATORIO_ALTERAR);
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            // Identificador legado derivado do relógio, sem sequência no banco.
            int novoId = (int) (System.currentTimeMillis() % 100000);

            stmt.setInt(1, novoId);
            stmt.setString(2, item.getCategoria());
            stmt.setDate(3, Date.valueOf(LocalDate.now()));
            stmt.setString(4, item.getParecer());
            stmt.setLong(5, 11122233344L); // CPF fixo do fluxo legado.

            if (stmt.executeUpdate() > 0) {
                conn.commit();
                listaRelatorios.add(0, item);
            }
        } catch (SQLException e) {
            System.err.println("Erro ao inserir relatório: " + e.getMessage());
        }
    }

    public void remover(RelatorioItem item) {
        exigir(RELATORIO_EXCLUIR);

        // Remove apenas da coleção; o documento permanece no banco.
        listaRelatorios.remove(item);
    }
}
