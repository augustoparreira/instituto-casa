package br.edu.unespar.trabalho.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Seleciona a conexão externa ou a configuração protegida do perfil Windows. */
public class ConnectionFactory {
    private static volatile byte[] configuracaoProtegida;

    /** Carrega a configuração desta execução sem abrir uma conexão nem executar migrações. */
    public static void prepararInicio() {
        if (!usaConfiguracaoExterna()) configuracaoProtegida = ConfiguracaoConexao.carregar();
    }

    public static boolean usaConfiguracaoExterna() {
        return configuracao("casa.db.url", "CASA_DB_URL") != null
                || configuracao("casa.db.user", "CASA_DB_USER") != null
                || configuracao("casa.db.password", "CASA_DB_PASSWORD") != null;
    }

    public static Connection getConnection() {
        String url = configuracao("casa.db.url", "CASA_DB_URL");
        String usuario = configuracao("casa.db.user", "CASA_DB_USER");
        String senha = configuracao("casa.db.password", "CASA_DB_PASSWORD");
        try {
            if (url != null || usuario != null || senha != null) {
                if (url == null || url.isBlank() || usuario == null || usuario.isBlank() || senha == null) {
                    throw new ConfiguracaoConexao.Falha("A configuração externa está incompleta. Defina a URL, o usuário e a senha do PostgreSQL.");
                }
                return DriverManager.getConnection(url, usuario, senha);
            }

            byte[] protegida = configuracaoProtegida;
            if (protegida == null) throw new ConfiguracaoConexao.Falha("Configure a conexão PostgreSQL para começar.");
            try (var credenciais = ConfiguracaoConexao.abrir(protegida)) {
                return ConfiguracaoConexao.conectar(credenciais.dados(), credenciais.senha(), credenciais.certificado(), false);
            }
        } catch (SQLException e) {
            throw ConfiguracaoConexao.diagnostico(e);
        }
    }

    private static String configuracao(String propriedade, String ambiente) {
        String valor = System.getProperty(propriedade);
        return valor != null ? valor : System.getenv(ambiente);
    }
}
