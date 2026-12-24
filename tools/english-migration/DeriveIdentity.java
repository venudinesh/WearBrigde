import java.io.FileInputStream;
import java.security.Key;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Mirrors deriveWatchLinkIdentity() in WearBrigde/app/build.gradle.kts:
 * derives the WatchLink cert SHA-256 and HMAC auth key from a signing keystore.
 * Usage: java DeriveIdentity.java <keystore> <storePassword> <keyAlias> <keyPassword> [extraSecret]
 */
public class DeriveIdentity {
    public static void main(String[] args) throws Exception {
        String storeFile = args[0], storePass = args[1], alias = args[2], keyPass = args[3];
        String extra = args.length > 4 ? args[4] : "";
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (FileInputStream in = new FileInputStream(storeFile)) {
            ks.load(in, storePass.toCharArray());
        }
        Certificate cert = ks.getCertificate(alias);
        Key priv = ks.getKey(alias, keyPass.toCharArray());
        byte[] privBytes = priv.getEncoded();
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest(cert.getEncoded())) sb.append(String.format("%02x", b));
        String certSha256 = sb.toString();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(privBytes, "HmacSHA256"));
        byte[] out = mac.doFinal(("wearbridge-watchlink-auth-v2|" + certSha256 + "|" + extra)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder sb2 = new StringBuilder();
        for (byte b : out) sb2.append(String.format("%02x", b));
        System.out.println("certSha256=" + certSha256);
        System.out.println("authKeyHex=" + sb2);
    }
}
