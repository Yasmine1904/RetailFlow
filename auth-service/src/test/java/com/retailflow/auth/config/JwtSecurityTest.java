package com.retailflow.auth.config;

import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import static org.junit.jupiter.api.Assertions.*;
class JwtSecurityTest {
    @Test void realRsaSignatureIssuerAudienceExpiryAndRoleAreValidated() throws Exception {
        var generator=KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair=generator.generateKeyPair();
        String pem="-----BEGIN PUBLIC KEY-----\n"+Base64.getMimeEncoder(64,new byte[] {
            10
        }
        ).encodeToString(pair.getPublic().getEncoded())+"\n-----END PUBLIC KEY-----\n";
        var decoder=new SecurityConfig().jwtDecoder(new ByteArrayResource(pem.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        var key=new RSAKey.Builder((java.security.interfaces.RSAPublicKey)pair.getPublic()).privateKey(pair.getPrivate()).build();
        var encoder=new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        String valid=token(encoder,"retailflow-auth","retailflow","MANAGER",Instant.now().plusSeconds(60));
        assertEquals("alex",decoder.decode(valid).getClaimAsString("username"));
        assertThrows(JwtException.class,()->decoder.decode(token(encoder,"wrong","retailflow","MANAGER",Instant.now().plusSeconds(60))));
        assertThrows(JwtException.class,()->decoder.decode(token(encoder,"retailflow-auth","wrong","MANAGER",Instant.now().plusSeconds(60))));
        assertThrows(JwtException.class,()->decoder.decode(token(encoder,"retailflow-auth",null,"MANAGER",Instant.now().plusSeconds(60))));
        assertThrows(JwtException.class,()->decoder.decode(token(encoder,"retailflow-auth","retailflow","MANAGER",Instant.now().minusSeconds(10))));
        assertThrows(JwtException.class,()->decoder.decode(token(encoder,"retailflow-auth","retailflow","ADMIN",Instant.now().plusSeconds(60))));
        var other=generator.generateKeyPair();
        var wrongKey=new RSAKey.Builder((java.security.interfaces.RSAPublicKey)other.getPublic()).privateKey(other.getPrivate()).build();
        var wrongEncoder=new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(wrongKey)));
        assertThrows(JwtException.class,()->decoder.decode(token(wrongEncoder,"retailflow-auth","retailflow","MANAGER",Instant.now().plusSeconds(60))));
    }
    private String token(JwtEncoder encoder,String issuer,String audience,String role,Instant expiry) {
        var claims=JwtClaimsSet.builder().issuer(issuer).subject("00000000-0000-0000-0000-000000000001")
        .issuedAt(Instant.now().minusSeconds(30)).expiresAt(expiry).claim("username","alex").claim("role",role);
        if(audience!=null)claims.audience(List.of(audience));
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(),claims.build())).getTokenValue();
    }
}
