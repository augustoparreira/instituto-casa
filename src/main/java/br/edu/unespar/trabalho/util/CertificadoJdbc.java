package br.edu.unespar.trabalho.util;

import org.postgresql.ssl.WrappedFactory;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.Base64;
import java.util.Properties;

/** Fornece ao pgJDBC somente os certificados aprovados na configuração da conexão. */
public final class CertificadoJdbc extends WrappedFactory {
    static final String PROPRIEDADE = "casa.tls.certificado";
    static final int MAXIMO = 64 * 1024;

    public CertificadoJdbc(Properties propriedades) throws GeneralSecurityException, IOException {
        String valor = propriedades.getProperty(PROPRIEDADE, "");
        if (valor.length() > ((MAXIMO + 2) / 3) * 4) throw new GeneralSecurityException();
        var certificados = Base64.getDecoder().decode(valor);
        var gestores = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        gestores.init(armazenamento(certificados));
        SSLContext contexto = SSLContext.getInstance("TLS");
        contexto.init(null, gestores.getTrustManagers(), null);
        factory = contexto.getSocketFactory();
    }

    static KeyStore armazenamento(byte[] conteudo) throws GeneralSecurityException, IOException {
        if (conteudo.length == 0 || conteudo.length > MAXIMO) throw new GeneralSecurityException();
        var certificados = CertificateFactory.getInstance("X.509")
                .generateCertificates(new ByteArrayInputStream(conteudo));
        if (certificados.isEmpty()) throw new GeneralSecurityException();
        var armazenamento = KeyStore.getInstance(KeyStore.getDefaultType());
        armazenamento.load(null, null);
        int indice = 0;
        for (var certificado : certificados) armazenamento.setCertificateEntry("casa-" + indice++, certificado);
        return armazenamento;
    }
}
