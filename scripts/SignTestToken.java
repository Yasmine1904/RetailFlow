import java.nio.file.*;
import java.security.*;
import java.util.Base64;

/** Local smoke fixture: signs stdin using the encrypted demo keystore without exporting its private key. */
class SignTestToken {
    public static void main(String[] args) throws Exception {
        char[] password = System.getenv("RETAILFLOW_KEYSTORE_PASSWORD").toCharArray();
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (var input=Files.newInputStream(Path.of(args[0]))) { store.load(input,password); }
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign((PrivateKey)store.getKey("retailflow",password));
        signer.update(System.in.readAllBytes());
        System.out.print(Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign()));
        java.util.Arrays.fill(password,'\0');
    }
}
