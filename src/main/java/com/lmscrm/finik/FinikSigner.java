package com.lmscrm.finik;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;

/**
 * Finik's request signature (the same scheme as their @mancho.devs/authorizer package): RSA-SHA256, Base64, over
 *
 * <pre>
 * lowercase method \n path \n host:HOST&amp;x-api-a:..&amp;x-api-b:.. [\n sorted query] \n JSON body with sorted top-level keys
 * </pre>
 *
 * The body string must be exactly what is sent (for our requests) or re-serialised the same way (for webhooks).
 */
public final class FinikSigner {

    private FinikSigner() {}

    /** The text that is signed. {@code apiHeaders} are the x-api-* headers (names in lower case). */
    public static String canonical(String method, String path, String host, Map<String, String> apiHeaders, String body) {
        StringBuilder headers = new StringBuilder("host:").append(host);
        for (Map.Entry<String, String> h : new TreeMap<>(apiHeaders).entrySet())
            headers.append('&').append(h.getKey().toLowerCase()).append(':').append(h.getValue());
        return method.toLowerCase() + "\n" + path + "\n" + headers + "\n" + (body == null ? "" : body);
    }

    public static String sign(String data, PrivateKey key) throws GeneralSecurityException {
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(key);
        s.update(data.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(s.sign());
    }

    public static boolean verify(String data, String signature, PublicKey key) {
        try {
            Signature s = Signature.getInstance("SHA256withRSA");
            s.initVerify(key);
            s.update(data.getBytes(StandardCharsets.UTF_8));
            return s.verify(Base64.getDecoder().decode(signature.trim()));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    /** Reads a PEM private key, either "BEGIN PRIVATE KEY" (PKCS#8) or "BEGIN RSA PRIVATE KEY" (PKCS#1, from openssl genrsa). */
    public static PrivateKey privateKey(String pem) throws GeneralSecurityException {
        boolean pkcs1 = pem.contains("BEGIN RSA PRIVATE KEY");
        byte[] der = der(pem);
        if (pkcs1) der = wrapPkcs1(der);
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    public static PublicKey publicKey(String pem) throws GeneralSecurityException {
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der(pem)));
    }

    /** PEM text to bytes. Also accepts keys pasted with literal "\n" sequences, as environment variables often hold them. */
    private static byte[] der(String pem) {
        String b64 = pem.replace("\\n", "\n").replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(b64);
    }

    /** Wraps a PKCS#1 RSAPrivateKey in a PKCS#8 PrivateKeyInfo so Java can read it. */
    private static byte[] wrapPkcs1(byte[] pkcs1) {
        byte[] algorithm = {0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00};
        byte[] version = {0x02, 0x01, 0x00};
        byte[] octet = concat(new byte[]{0x04}, length(pkcs1.length), pkcs1);
        byte[] inner = concat(version, algorithm, octet);
        return concat(new byte[]{0x30}, length(inner.length), inner);
    }

    private static byte[] length(int n) {
        if (n < 0x80) return new byte[]{(byte) n};
        if (n < 0x100) return new byte[]{(byte) 0x81, (byte) n};
        if (n < 0x10000) return new byte[]{(byte) 0x82, (byte) (n >> 8), (byte) n};
        return new byte[]{(byte) 0x83, (byte) (n >> 16), (byte) (n >> 8), (byte) n};
    }

    private static byte[] concat(byte[]... parts) {
        int len = 0;
        for (byte[] p : parts) len += p.length;
        byte[] out = new byte[len];
        int i = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, out, i, p.length); i += p.length; }
        return out;
    }
}
