package br.edu.unespar.trabalho.util;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.platform.win32.AccCtrl;
import com.sun.jna.platform.win32.Advapi32;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.Crypt32;
import com.sun.jna.platform.win32.Crypt32Util;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinCrypt;
import com.sun.jna.platform.win32.WinDef.HMODULE;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.jar.JarFile;

/** Proteção DPAPI e DACL de arquivos no perfil Windows da conta atual. */
final class ProtecaoWindows {
    private static final int BUSCA_SYSTEM32 = 0x00000800;
    private static final int REPARSE_POINT = 0x00000400;
    private static final String DLL_JNA = "jnidispatch.dll";
    private static SistemaWindows api;

    public interface SistemaWindows extends StdCallLibrary {
        int GetSystemDirectory(char[] caminho, int tamanho);
        HMODULE GetModuleHandle(String nome);
        int GetModuleFileName(HMODULE modulo, char[] caminho, int tamanho);
        int GetDriveType(String raiz);
        int GetFileAttributes(String caminho);
    }

    private ProtecaoWindows() {}

    static synchronized void verificar() {
        if (api != null) return;
        try {
            if (!System.getProperty("os.name", "").startsWith("Windows")) throw new IOException();
            Path jar = origem(ProtecaoWindows.class);
            if (!Files.isRegularFile(jar)) throw new IOException();
            Path app = jar.getParent();
            Path pasta = app.resolve("native");
            Path dll = pasta.resolve(DLL_JNA);
            String externa = System.getProperty("jna.boot.library.path");
            if ((externa != null && !pasta.equals(Path.of(externa)))
                    || !"jnidispatch".equals(System.getProperty("jna.boot.library.name", "jnidispatch"))
                    || !pasta.toRealPath().equals(pasta)
                    || !Files.isRegularFile(dll, LinkOption.NOFOLLOW_LINKS)
                    || !dll.toRealPath().equals(dll)) throw new IOException();

            Path jna = app.resolve("jna-5.19.1.jar");
            if (!origem(Native.class).equals(jna)
                    || !origem(Crypt32Util.class).equals(app.resolve("jna-platform-5.19.1.jar"))) {
                throw new IOException();
            }
            // Verifica o conteúdo do stub antes da primeira chamada a código nativo da JNA.
            try (var pacote = new JarFile(jna.toFile())) {
                var original = pacote.getJarEntry("com/sun/jna/win32-x86-64/" + DLL_JNA);
                if (original == null) throw new IOException();
                try (var referencia = pacote.getInputStream(original);
                     var instalada = Files.newInputStream(dll, LinkOption.NOFOLLOW_LINKS)) {
                    byte[] esperada = referencia.readNBytes(1_000_001);
                    if (esperada.length > 1_000_000
                            || !java.util.Arrays.equals(esperada, instalada.readNBytes(esperada.length + 1))) {
                        throw new IOException();
                    }
                }
            }

            System.setProperty("jna.boot.library.path", pasta.toString());
            System.setProperty("jna.nosys", "true");
            System.setProperty("jna.noclasspath", "true");
            System.setProperty("jna.nounpack", "true");
            System.clearProperty("jna.library.path");
            System.clearProperty("jna.platform.library.path");

            carregarJna();
            var opcoes = new HashMap<>(W32APIOptions.UNICODE_OPTIONS);
            opcoes.put(Library.OPTION_OPEN_FLAGS, BUSCA_SYSTEM32);
            var sistema = Native.load("kernel32", SistemaWindows.class, opcoes);
            char[] buffer = new char[32768];
            int tamanho = sistema.GetSystemDirectory(buffer, buffer.length);
            if (tamanho == 0 || tamanho >= buffer.length) throw new IOException();
            Path system32 = Path.of(Native.toString(buffer));
            verificarModulo(sistema, "kernel32.dll", system32.resolve("kernel32.dll"));
            verificarModulo(sistema, DLL_JNA, dll);

            // Os utilitários da JNA usam estes nomes. Vincule cada um ao System32 antes de usá-los.
            for (String nome : new String[]{"kernel32", "Crypt32", "Advapi32"}) {
                NativeLibrary.addSearchPath(nome, system32.toString());
            }
            verificarVinculo(Kernel32.INSTANCE, system32.resolve("kernel32.dll"));
            verificarVinculo(Crypt32.INSTANCE, system32.resolve("Crypt32.dll"));
            verificarVinculo(Advapi32.INSTANCE, system32.resolve("Advapi32.dll"));
            verificarModulo(sistema, "Crypt32.dll", system32.resolve("Crypt32.dll"));
            verificarModulo(sistema, "Advapi32.dll", system32.resolve("Advapi32.dll"));
            api = sistema;
        } catch (IOException | URISyntaxException | RuntimeException | LinkageError e) {
            throw falhaNativa();
        }
    }

    private static void carregarJna() {
        try {
            Class.forName(Native.class.getName(), true, Native.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw falhaNativa();
        } catch (Error e) {
            // A JNA lança Error diretamente quando a versão nativa é incompatível.
            if (e.getClass() == Error.class || e instanceof LinkageError) throw falhaNativa();
            throw e;
        }
    }

    private static Path origem(Class<?> tipo) throws URISyntaxException, IOException {
        return Path.of(tipo.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
    }

    private static void verificarVinculo(Library biblioteca, Path esperado) throws IOException {
        var arquivo = Native.getNativeLibrary(biblioteca).getFile();
        if (arquivo == null || !Files.isSameFile(esperado, arquivo.toPath())) throw new IOException();
    }

    private static void verificarModulo(SistemaWindows sistema, String nome, Path esperado) throws IOException {
        var modulo = sistema.GetModuleHandle(nome);
        char[] caminho = new char[32768];
        int tamanho = modulo == null ? 0 : sistema.GetModuleFileName(modulo, caminho, caminho.length);
        if (tamanho == 0 || tamanho >= caminho.length
                || !Files.isSameFile(esperado, Path.of(Native.toString(caminho)))) throw new IOException();
    }

    static void verificarCertificadoLocal(Path arquivo) throws IOException {
        Path raiz = arquivo.getRoot();
        if (raiz == null || !raiz.toString().matches("[a-zA-Z]:\\\\")
                || !arquivo.normalize().equals(arquivo)) throw new IOException();
        verificar();
        int unidade = api.GetDriveType(raiz.toString());
        if (unidade != 2 && unidade != 3 && unidade != 5 && unidade != 6) throw new IOException();
        Path parte = raiz;
        for (Path componente : arquivo) {
            parte = parte.resolve(componente);
            int atributos = api.GetFileAttributes(parte.toString());
            if (atributos == -1 || (atributos & REPARSE_POINT) != 0) throw new IOException();
        }
    }

    private static ConfiguracaoConexao.Falha falhaNativa() {
        return new ConfiguracaoConexao.Falha("A proteção do Windows está indisponível. Confira a distribuição e procure o responsável técnico.");
    }

    static byte[] proteger(byte[] dados) {
        verificar();
        try {
            return Crypt32Util.cryptProtectData(dados, WinCrypt.CRYPTPROTECT_UI_FORBIDDEN);
        } catch (RuntimeException | LinkageError e) {
            throw new ConfiguracaoConexao.Falha("O Windows não conseguiu proteger a configuração desta conta.");
        }
    }

    static byte[] recuperar(byte[] dados) {
        verificar();
        try {
            return Crypt32Util.cryptUnprotectData(dados, WinCrypt.CRYPTPROTECT_UI_FORBIDDEN);
        } catch (RuntimeException | LinkageError e) {
            throw new ConfiguracaoConexao.Falha("O arquivo de conexão está inválido ou pertence a outra conta Windows. Configure a conexão novamente.");
        }
    }

    static void restringir(Path caminho) throws IOException {
        var advapi = Advapi32.INSTANCE;
        var token = new WinNT.HANDLEByReference();
        if (!advapi.OpenProcessToken(Kernel32.INSTANCE.GetCurrentProcess(), WinNT.TOKEN_QUERY, token)) {
            throw new IOException();
        }
        try {
            var sid = new WinNT.PSID(Advapi32Util.getTokenAccount(token.getValue()).sid);
            int tamanhoAcl = 32 + advapi.GetLengthSid(sid);
            var acl = new WinNT.ACL(tamanhoAcl);
            if (!advapi.InitializeAcl(acl, tamanhoAcl, WinNT.ACL_REVISION)
                    || !advapi.AddAccessAllowedAce(acl, WinNT.ACL_REVISION, WinNT.FILE_ALL_ACCESS, sid)
                    || advapi.SetNamedSecurityInfo(caminho.toString(), AccCtrl.SE_OBJECT_TYPE.SE_FILE_OBJECT,
                    WinNT.DACL_SECURITY_INFORMATION | WinNT.PROTECTED_DACL_SECURITY_INFORMATION,
                    null, null, acl.getPointer(), null) != 0) throw new IOException();
        } finally {
            Kernel32.INSTANCE.CloseHandle(token.getValue());
        }
    }
}
