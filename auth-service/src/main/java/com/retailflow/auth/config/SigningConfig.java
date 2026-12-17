package com.retailflow.auth.config;

import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import java.security.KeyStore;
import java.security.interfaces.RSAPrivateKey;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.*;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
@Configuration
public class SigningConfig {
    @Bean JwtEncoder encoder(@Value("${JWT_PRIVATE_KEYSTORE:file:/run/keys/signing.p12}") Resource keystore,
    @Value("${JWT_KEYSTORE_PASSWORD}") String password, @Value("${security.public-key}") Resource publicKey) throws Exception {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (var input = keystore.getInputStream()) { store.load(input, password.toCharArray()); }
        RSAPrivateKey privateKey = (RSAPrivateKey) store.getKey("retailflow", password.toCharArray());
        try (var pub = publicKey.getInputStream()) {
            var publicRsaKey = RsaKeyConverters.x509().convert(pub);
            if (!publicRsaKey.equals(store.getCertificate("retailflow").getPublicKey())) {
                throw new IllegalStateException("Signing keystore does not match the public key");
            }
            RSAKey rsa = new RSAKey.Builder(publicRsaKey).privateKey(privateKey).keyID("retailflow-local").build();
            return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(rsa)));
        }
    }
    @Bean org.springframework.security.crypto.password.PasswordEncoder passwords() {
        return new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12);
    }
}
