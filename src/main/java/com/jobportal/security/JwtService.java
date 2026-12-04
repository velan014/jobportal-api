package com.jobportal.security;

import com.jobportal.user.Role;
import com.jobportal.user.User;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;

/**
 * Generates and validates HS256 JWT access tokens using Nimbus JOSE + JWT.
 */
@Service
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;

    private final byte[] secretBytes;
    private final long expirySeconds;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiry-seconds:86400}") long expirySeconds) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes");
        }
        if (expirySeconds <= 0) {
            throw new IllegalStateException("JWT_EXPIRY_SECONDS must be positive");
        }
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.expirySeconds = expirySeconds;
    }

    public long getExpirySeconds() {
        return expirySeconds;
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(user.getId()))
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(expirySeconds)))
                .build();

        try {
            SignedJWT signedJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            signedJwt.sign(new MACSigner(secretBytes));
            return signedJwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign JWT token", ex);
        }
    }

    public JwtClaims parseAndValidate(String token) {
        try {
            SignedJWT signedJwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(signedJwt.getHeader().getAlgorithm())) {
                throw new BadCredentialsException("Invalid or expired token");
            }
            if (!signedJwt.verify(new MACVerifier(secretBytes))) {
                throw new BadCredentialsException("Invalid or expired token");
            }

            JWTClaimsSet claims = signedJwt.getJWTClaimsSet();
            Date expiration = claims.getExpirationTime();
            if (expiration == null || !expiration.toInstant().isAfter(Instant.now())) {
                throw new BadCredentialsException("Invalid or expired token");
            }

            Long userId = Long.parseLong(claims.getSubject());
            String email = claims.getStringClaim("email");
            String roleClaim = claims.getStringClaim("role");
            if (email == null || roleClaim == null) {
                throw new BadCredentialsException("Invalid or expired token");
            }
            return new JwtClaims(userId, email, Role.valueOf(roleClaim));
        } catch (BadCredentialsException ex) {
            throw ex;
        } catch (ParseException | JOSEException | IllegalArgumentException ex) {
            throw new BadCredentialsException("Invalid or expired token");
        }
    }

    /**
     * Parsed identity claims extracted from a verified JWT.
     */
    public record JwtClaims(Long userId, String email, Role role) {
    }
}
