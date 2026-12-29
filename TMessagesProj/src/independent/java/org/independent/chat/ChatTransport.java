package org.independent.chat;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

/** One bounded JSON exchange per connection to a configured or loopback-only endpoint. */
final class ChatTransport {
    private static final int LIMIT = 2 * 1024 * 1024 + 1024;

    static JSONObject exchange(JSONObject input, String deployment) throws Exception {
        String host = input.getString("host");
        int port = input.getInt("port");
        if (port < 1 || port > 65535) throw new IllegalArgumentException();
        String pem = input.getString("certificate").trim().replace("\r\n", "\n");
        String address = "127.0.0.1";
        String serviceName = address;
        if (deployment == null) {
            if (!host.equals(address) && !host.equals("localhost")) throw new IllegalArgumentException();
        } else {
            JSONObject target = new JSONObject(deployment);
            address = target.getString("host");
            String pinned = target.getString("certificate").trim().replace("\r\n", "\n");
            if (!address.equals(host) || target.getInt("port") != port || !pinned.equals(pem)) {
                throw new CertificateException();
            }
            // The service certificate identifies localhost. The TCP route is separate
            // and is fixed at build time together with the exact service certificate.
            serviceName = "localhost";
        }
        if (pem.length() > 16384 || !pem.startsWith("-----BEGIN CERTIFICATE-----")
                || !pem.endsWith("-----END CERTIFICATE-----")
                || pem.indexOf("-----BEGIN CERTIFICATE-----", 1) != -1) {
            throw new CertificateException();
        }
        X509Certificate pin = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)));
        pin.checkValidity();
        byte[] expected = pin.getEncoded();
        KeyStore pinned = KeyStore.getInstance(KeyStore.getDefaultType());
        pinned.load(null, null);
        pinned.setCertificateEntry("server", pin);
        TrustManagerFactory verifier = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());
        verifier.init(pinned);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, verifier.getTrustManagers(), null);
        byte[] line = input.getJSONObject("request").toString().getBytes(StandardCharsets.UTF_8);
        if (line.length > LIMIT) throw new IOException();
        try (Socket route = new Socket()) {
            route.connect(new InetSocketAddress(address, port), 5000);
            try (SSLSocket socket = (SSLSocket) context.getSocketFactory()
                    .createSocket(route, serviceName, port, true)) {
                socket.setSoTimeout(25000);
                socket.setEnabledProtocols(new String[]{"TLSv1.3"});
                SSLParameters parameters = socket.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                socket.setSSLParameters(parameters);
                socket.startHandshake();
                byte[] actual = socket.getSession().getPeerCertificates()[0].getEncoded();
                if (!MessageDigest.isEqual(expected, actual)) throw new CertificateException();
                OutputStream out = socket.getOutputStream();
                out.write(line);
                out.write('\n');
                out.flush();
                return readReply(socket.getInputStream());
            }
        }
    }

    private static JSONObject readReply(InputStream in) throws Exception {
        byte[] block = new byte[8192];
        ByteArrayOutputStream message = new ByteArrayOutputStream();
        for (int n; (n = in.read(block)) != -1; ) {
            int end = 0;
            while (end < n && block[end] != '\n') ++end;
            if (message.size() + end > LIMIT) throw new IOException();
            message.write(block, 0, end);
            if (end < n) {
                return new JSONObject(StandardCharsets.UTF_8.newDecoder()
                        .decode(ByteBuffer.wrap(message.toByteArray())).toString());
            }
        }
        throw new IOException();
    }
}
