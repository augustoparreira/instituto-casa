package br.edu.unespar.trabalho.util;

import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.platform.win32.Advapi32;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.Crypt32Util;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Psapi;
import com.sun.jna.platform.win32.AccCtrl;
import com.sun.jna.platform.win32.WinCrypt;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Proteção DPAPI e DACL de arquivos no perfil Windows da conta atual. */
final class ProtecaoWindows {
    public interface DiretorioSistema extends StdCallLibrary {
        int GetSystemDirectory(char[] caminho, int tamanho);
    }

    private static final int LOAD_LIBRARY_SEARCH_SYSTEM32 = 0x00000800;
    private static boolean pronta;

    private ProtecaoWindows() {}

    static synchronized void verificar() {
        if (pronta) return;
        try {
            if (!System.getProperty("os.name", "").startsWith("Windows")) {
                throw new IllegalStateException();
            }

            String pastaNativa = System.getProperty("jna.boot.library.path");
            if (pastaNativa != null) {
                Path dll = Path.of(pastaNativa).resolve("jnidispatch.dll");
                if (!dll.isAbsolute() || Files.isSymbolicLink(dll) || !Files.isRegularFile(dll)
                        || !Boolean.getBoolean("jna.nosys") || !Boolean.getBoolean("jna.noclasspath")
                        || !Boolean.getBoolean("jna.nounpack")) {
                    throw new IllegalStateException();
                }
                verificarModulo("jnidispatch.dll", dll);
            }

            char[] buffer = new char[32768];
            var api = Native.load("kernel32", DiretorioSistema.class, W32APIOptions.UNICODE_OPTIONS);
            int tamanho = api.GetSystemDirectory(buffer, buffer.length);
            if (tamanho == 0 || tamanho >= buffer.length) throw new IllegalStateException();
            Path sistema = Path.of(Native.toString(buffer));
            Path crypt32 = sistema.resolve("Crypt32.dll");
            var modulo = Kernel32.INSTANCE.LoadLibraryEx(crypt32.toString(), null,
                    LOAD_LIBRARY_SEARCH_SYSTEM32);
            if (modulo == null) throw new IllegalStateException();
            verificarModulo("Crypt32.dll", crypt32);
            NativeLibrary.addSearchPath("Crypt32", sistema.toString());
            pronta = true;
        } catch (IOException | RuntimeException | LinkageError e) {
            throw new ConfiguracaoConexao.Falha("A proteção do Windows está indisponível. Confira a distribuição e procure o responsável técnico.");
        }
    }

    private static void verificarModulo(String nome, Path esperado) throws IOException {
        var kernel = Kernel32.INSTANCE;
        var modulo = kernel.GetModuleHandle(nome);
        char[] caminho = new char[32768];
        int tamanho = modulo == null ? 0
                : Psapi.INSTANCE.GetModuleFileNameExW(kernel.GetCurrentProcess(), modulo, caminho, caminho.length);
        if (tamanho == 0 || tamanho >= caminho.length
                || !Files.isSameFile(esperado, Path.of(Native.toString(caminho)))) {
            throw new IllegalStateException();
        }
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
                    || advapi.SetNamedSecurityInfo(caminho.toString(), AccCtrl.SE_OBJECT_TYPE.SE_FILE_OBJECT, WinNT.DACL_SECURITY_INFORMATION
                    | WinNT.PROTECTED_DACL_SECURITY_INFORMATION, null, null, acl.getPointer(), null) != 0) {
                throw new IOException();
            }
        } finally {
            Kernel32.INSTANCE.CloseHandle(token.getValue());
        }
    }
}
