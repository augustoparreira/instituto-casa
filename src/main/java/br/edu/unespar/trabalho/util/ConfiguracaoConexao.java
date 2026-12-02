package br.edu.unespar.trabalho.util;

import org.postgresql.util.GT;

import javax.net.ssl.SSLException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Properties;

/** Validação, teste e armazenamento da configuração JDBC do perfil Windows atual. */
public final class ConfiguracaoConexao {
    private static final int FORMATO_ANTERIOR = 0x43415301;
    private static final int FORMATO = 0x43415302;
    private static final int MAX_ARQUIVO = 96 * 1024;
    private static final java.util.logging.Logger LOG_JDBC = java.util.logging.Logger.getLogger("org.postgresql");

    private ConfiguracaoConexao() {}

    public static final class Falha extends IllegalStateException {
        public Falha(String mensagem) { super(mensagem); }
    }

    public record Dados(String servidor, int porta, String banco, String usuario, String certificado) {
        public Dados {
            servidor = servidor.strip();
            banco = banco.strip();
            certificado = certificado.strip();
            if (!servidorValido(servidor)) {
                throw new Falha("Informe um hostname, endereço IPv4 ou endereço IPv6 válido, sem parâmetros.");
            }
            if (porta < 1 || porta > 65535) throw new Falha("Informe uma porta entre 1 e 65535.");
            if (!banco.matches("[a-zA-Z0-9_.-]{1,63}")) {
                throw new Falha("Informe o nome do banco usando até 63 letras sem acento, dígitos, pontos, hífens ou sublinhados.");
            }
            if (usuario.isBlank() || usuario.length() > 256 || usuario.indexOf('\0') >= 0) {
                throw new Falha("Informe o usuário PostgreSQL.");
            }
            if (certificado.length() > 4096) throw new Falha("O caminho do certificado é muito longo.");

            if (servidorLocal(servidor)) certificado = "";
        }

        private String url() {
            String host = servidor.contains(":") ? "[" + servidor + "]" : servidor;
            if (host.equalsIgnoreCase("localhost")) host = "127.0.0.1";
            return "jdbc:postgresql://" + host + ":" + porta + "/" + banco;
        }
    }

    public static boolean servidorLocal(String servidor) {
        String host = servidor.strip();
        return host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("::1");
    }

    private static boolean servidorValido(String host) {
        if (host.length() > 253) return false;
        if (host.contains(":") && host.matches("[0-9a-fA-F:.]+")) {
            try {
                java.net.InetAddress.getByName(host);
                return true;
            } catch (java.net.UnknownHostException e) {
                return false;
            }
        }
        return host.matches("[a-zA-Z0-9](?:[a-zA-Z0-9.\\-]*[a-zA-Z0-9])?");
    }

    private static Path arquivo() {
        String perfil = System.getenv("LOCALAPPDATA");
        if (perfil == null || perfil.isBlank()) throw new Falha("A pasta local da conta Windows está indisponível.");
        try {
            Path pasta = Path.of(perfil);
            if (pasta.isAbsolute() && Files.isDirectory(pasta)) {
                return pasta.resolve("InstitutoCASA").resolve("conexao.dat");
            }
        } catch (RuntimeException e) {
            throw new Falha("O caminho da pasta local da conta Windows está inválido.");
        }
        throw new Falha("A pasta local da conta Windows está indisponível.");
    }

    private static boolean pastaRegular(Path pasta) throws IOException {
        return Files.isDirectory(pasta, LinkOption.NOFOLLOW_LINKS)
                && pasta.toRealPath().equals(pasta.getParent().toRealPath().resolve(pasta.getFileName()));
    }

    static byte[] carregar() {
        Path arquivo = arquivo();
        try {
            if (Files.exists(arquivo, LinkOption.NOFOLLOW_LINKS)
                    && (!Files.isRegularFile(arquivo, LinkOption.NOFOLLOW_LINKS) || !pastaRegular(arquivo.getParent()))) {
                throw new IOException();
            }
            byte[] bytes;
            try (var entrada = Files.newInputStream(arquivo, LinkOption.NOFOLLOW_LINKS)) {
                bytes = entrada.readNBytes(MAX_ARQUIVO + 1);
            }
            if (bytes.length <= Integer.BYTES || bytes.length > MAX_ARQUIVO) throw new IOException();
            int formato = ByteBuffer.wrap(bytes).getInt();
            if (formato != FORMATO && formato != FORMATO_ANTERIOR) throw new IOException();
            byte[] cifra = Arrays.copyOfRange(bytes, Integer.BYTES, bytes.length);
            try (var credenciais = abrir(cifra)) {
                return cifra;
            }
        } catch (NoSuchFileException e) {
            throw new Falha("Configure a conexão com o PostgreSQL para começar.");
        } catch (IOException e) {
            throw new Falha("A configuração local está inválida ou não pode ser lida. Configure a conexão novamente.");
        }
    }

    public static void testar(Dados dados, char[] senha) {
        testar(dados, senha, lerCertificado(dados));
    }

    private static void testar(Dados dados, char[] senha, byte[] certificado) {
        validarSenha(senha);
        try (Connection conexao = conectar(dados, senha, certificado, true)) {
            ContratoEsquemaJdbc.verificar(conexao);
        } catch (SQLException e) {
            throw diagnostico(e);
        }
    }

    private static byte[] lerCertificado(Dados dados) {
        if (servidorLocal(dados.servidor())) return new byte[0];
        if (dados.certificado().isEmpty()) {
            throw new Falha("Selecione o certificado da autoridade certificadora para a conexão remota.");
        }
        try {
            Path arquivo = Path.of(dados.certificado());
            ProtecaoWindows.verificarCertificadoLocal(arquivo);
            if (!Files.isRegularFile(arquivo, LinkOption.NOFOLLOW_LINKS)) throw new IOException();
            try (var entrada = Files.newInputStream(arquivo, LinkOption.NOFOLLOW_LINKS)) {
                byte[] certificado = entrada.readNBytes(CertificadoJdbc.MAXIMO + 1);
                CertificadoJdbc.armazenamento(certificado);
                return certificado;
            }
        } catch (IOException | java.security.GeneralSecurityException | IllegalArgumentException | SecurityException e) {
            throw new Falha("Selecione um certificado X.509 válido de até 64 KB em uma unidade local, sem atalhos ou redirecionamentos.");
        }
    }

    public static void testarESalvar(Dados dados, char[] senha) {
        if (ConnectionFactory.usaConfiguracaoExterna()) {
            throw new Falha("A conexão veio da configuração externa. Feche o aplicativo e remova essas definições para salvar pela interface.");
        }
        ProtecaoWindows.verificar();
        byte[] certificado = lerCertificado(dados);
        testar(dados, senha, certificado);
        Path destino = arquivo();
        ByteBuffer texto = ByteBuffer.allocate(16000 + certificado.length);
        byte[] plano = null;
        Path temporario = null;
        try {
            texto.putInt(FORMATO).putInt(dados.porta());
            escrever(texto, dados.servidor());
            escrever(texto, dados.banco());
            escrever(texto, dados.usuario());
            texto.putInt(certificado.length).put(certificado);
            texto.putInt(senha.length);
            for (char caractere : senha) texto.putChar(caractere);
            plano = Arrays.copyOf(texto.array(), texto.position());
            byte[] protegido = ProtecaoWindows.proteger(plano);
            Path pasta = Files.createDirectories(destino.getParent());
            if (!pastaRegular(pasta)) {
                throw new IOException();
            }
            ProtecaoWindows.restringir(pasta);
            temporario = Files.createTempFile(pasta, "conexao-", ".tmp");
            ProtecaoWindows.restringir(temporario);
            ByteBuffer arquivo = ByteBuffer.allocate(Integer.BYTES + protegido.length);
            arquivo.putInt(FORMATO).put(protegido).flip();
            try (var canal = FileChannel.open(temporario, StandardOpenOption.WRITE)) {
                while (arquivo.hasRemaining()) canal.write(arquivo);
                canal.force(true);
            }
            Files.move(temporario, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | SecurityException | com.sun.jna.platform.win32.Win32Exception e) {
            throw new Falha("Não foi possível salvar a configuração local. O arquivo anterior foi preservado, se existia.");
        } finally {
            Arrays.fill(texto.array(), (byte) 0);
            if (plano != null) Arrays.fill(plano, (byte) 0);
            if (temporario != null) {
                try { Files.deleteIfExists(temporario); } catch (IOException ignored) {
                    // Somente dados já protegidos por DPAPI foram gravados.
                }
            }
        }
    }

    private static void validarSenha(char[] senha) {
        if (senha.length == 0 || senha.length > 2048) throw new Falha("Informe uma senha PostgreSQL com até 2048 caracteres.");
        for (char caractere : senha) {
            if (caractere == '\0') throw new Falha("A senha PostgreSQL contém um caractere inválido.");
        }
    }

    static Credenciais abrir(byte[] cifra) {
        byte[] plano = ProtecaoWindows.recuperar(cifra);
        char[] senha = null;
        try {
            ByteBuffer dados = ByteBuffer.wrap(plano);
            int formato = dados.getInt();
            if (formato != FORMATO && formato != FORMATO_ANTERIOR) throw new IllegalArgumentException();
            int porta = dados.getInt();
            Dados conexao = new Dados(ler(dados, 253), porta, ler(dados, 63), ler(dados, 256), "");
            byte[] certificado;
            if (formato == FORMATO_ANTERIOR) {
                if (!servidorLocal(conexao.servidor())) {
                    throw new Falha("Configure a conexão novamente para incorporar o certificado do servidor.");
                }
                ler(dados, 4096);
                certificado = new byte[0];
            } else {
                int tamanhoCertificado = dados.getInt();
                if (tamanhoCertificado < 0 || tamanhoCertificado > CertificadoJdbc.MAXIMO
                        || tamanhoCertificado > dados.remaining()
                        || (tamanhoCertificado == 0) != servidorLocal(conexao.servidor())) {
                    throw new IllegalArgumentException();
                }
                certificado = new byte[tamanhoCertificado];
                dados.get(certificado);
            }
            int tamanho = dados.getInt();
            if (tamanho < 1 || tamanho > 2048 || dados.remaining() != tamanho * Character.BYTES) {
                throw new IllegalArgumentException();
            }
            senha = new char[tamanho];
            for (int i = 0; i < tamanho; i++) senha[i] = dados.getChar();
            validarSenha(senha);
            return new Credenciais(conexao, senha, certificado);
        } catch (Falha e) {
            if (senha != null) Arrays.fill(senha, '\0');
            throw e;
        } catch (RuntimeException e) {
            if (senha != null) Arrays.fill(senha, '\0');
            throw new Falha("O conteúdo da configuração local está inválido. Configure a conexão novamente.");
        } finally {
            Arrays.fill(plano, (byte) 0);
        }
    }

    private static void escrever(ByteBuffer dados, String valor) {
        dados.putInt(valor.length());
        for (int i = 0; i < valor.length(); i++) dados.putChar(valor.charAt(i));
    }

    private static String ler(ByteBuffer dados, int maximo) {
        int tamanho = dados.getInt();
        if (tamanho < 0 || tamanho > maximo || dados.remaining() < tamanho * Character.BYTES) {
            throw new IllegalArgumentException();
        }
        var texto = new StringBuilder(tamanho);
        for (int i = 0; i < tamanho; i++) texto.append(dados.getChar());
        return texto.toString();
    }

    static Connection conectar(Dados dados, char[] senha, byte[] certificado, boolean teste) throws SQLException {
        // Diagnósticos do driver podem incluir parâmetros da conexão. A interface usa erros sanitizados.
        LOG_JDBC.setLevel(java.util.logging.Level.OFF);
        Properties opcoes = new Properties();
        opcoes.setProperty("user", dados.usuario());
        opcoes.setProperty("password", new String(senha));
        opcoes.setProperty("connectTimeout", "4");
        opcoes.setProperty("loginTimeout", "6");
        if (teste) opcoes.setProperty("socketTimeout", "6");
        if (servidorLocal(dados.servidor())) {
            opcoes.setProperty("sslmode", "disable");
        } else {
            opcoes.setProperty("gssEncMode", "disable");
            opcoes.setProperty("sslmode", "verify-full");
            opcoes.setProperty("sslfactory", CertificadoJdbc.class.getName());
            opcoes.setProperty(CertificadoJdbc.PROPRIEDADE, java.util.Base64.getEncoder().encodeToString(certificado));
        }
        try {
            return DriverManager.getConnection(dados.url(), opcoes);
        } catch (SQLException e) {
            if (!servidorLocal(dados.servidor()) && "08006".equals(e.getSQLState())
                    && GT.tr("The hostname {0} could not be verified by hostnameverifier {1}.",
                    dados.servidor(), "PgjdbcHostnameVerifier").equals(e.getMessage())) {
                throw falhaTls();
            }
            throw e;
        } finally {
            opcoes.remove("password");
        }
    }

    static Falha diagnostico(SQLException e) {
        String estado = e.getSQLState();
        if (estado != null && estado.startsWith("28")) return new Falha("O PostgreSQL recusou a autenticação. Confira o usuário e a senha do banco.");
        if ("3D000".equals(estado)) return new Falha("O banco de dados informado não existe no servidor.");
        if ("42P01".equals(estado) || "42703".equals(estado) || "3F000".equals(estado)) {
            return new Falha("O banco não contém o esquema esperado. Peça ao responsável técnico para conferir as migrações.");
        }
        if ("42501".equals(estado)) return new Falha("A conta PostgreSQL não tem as permissões necessárias no esquema.");
        for (Throwable causa = e; causa != null; causa = causa.getCause()) {
            if (causa instanceof SSLException || causa instanceof java.security.cert.CertificateException) {
                return falhaTls();
            }
        }
        return new Falha("Não foi possível conectar ao PostgreSQL. Confira o endereço, a porta e se o serviço está disponível.");
    }

    private static Falha falhaTls() {
        return new Falha("Não foi possível validar a conexão TLS. Confira o certificado e o nome do servidor.");
    }

    record Credenciais(Dados dados, char[] senha, byte[] certificado) implements AutoCloseable {
        @Override public void close() { Arrays.fill(senha, '\0'); }
    }
}
