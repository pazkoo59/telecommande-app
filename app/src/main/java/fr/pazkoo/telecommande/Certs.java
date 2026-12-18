package fr.pazkoo.telecommande;

import android.content.SharedPreferences;
import android.util.Base64;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.io.ByteArrayInputStream;
import java.util.Date;

import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** Certificat client (créé une fois, gardé sur le téléphone) + contexte TLS qui accepte les certificats auto-signés des appareils locaux. */
final class Certs {
    private Certs() {}

    static final X509TrustManager TRUST_ALL = new X509TrustManager() {
        @Override public void checkClientTrusted(X509Certificate[] c, String a) {}
        @Override public void checkServerTrusted(X509Certificate[] c, String a) {}
        @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    };

    private static KeyStore keyStore;
    private static X509Certificate clientCert;

    static synchronized void load(SharedPreferences p) throws Exception {
        if (keyStore != null) return;
        String k = p.getString("atv_key", null);
        String c = p.getString("atv_cert", null);
        PrivateKey priv;
        X509Certificate cert;
        if (k == null || c == null) {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            KeyPair kp = g.generateKeyPair();
            X500Name name = new X500Name("CN=telecommande");
            Date from = new Date(System.currentTimeMillis() - 24L * 3600 * 1000);
            Date to = new Date(System.currentTimeMillis() + 20L * 365 * 24 * 3600 * 1000);
            JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(
                    name, BigInteger.valueOf(System.currentTimeMillis()), from, to, name, kp.getPublic());
            ContentSigner s = new JcaContentSignerBuilder("SHA256withRSA").build(kp.getPrivate());
            cert = new JcaX509CertificateConverter().getCertificate(b.build(s));
            priv = kp.getPrivate();
            p.edit()
                    .putString("atv_key", Base64.encodeToString(priv.getEncoded(), Base64.NO_WRAP))
                    .putString("atv_cert", Base64.encodeToString(cert.getEncoded(), Base64.NO_WRAP))
                    .apply();
        } else {
            priv = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.decode(k, Base64.NO_WRAP)));
            cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(Base64.decode(c, Base64.NO_WRAP)));
        }
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry("client", priv, new char[0], new Certificate[]{cert});
        keyStore = ks;
        clientCert = cert;
    }

    static X509Certificate clientCert() {
        return clientCert;
    }

    static SSLContext clientContext() throws Exception {
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(keyStore, new char[0]);
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(kmf.getKeyManagers(), new TrustManager[]{TRUST_ALL}, null);
        return ctx;
    }

    /** Contexte sans certificat client, pour la télé Samsung. */
    static SSLContext plainContext() throws Exception {
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(new KeyManager[0], new TrustManager[]{TRUST_ALL}, null);
        return ctx;
    }
}
