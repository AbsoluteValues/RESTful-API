package com.AbsoluteValue.RESTful.common.auth.util;

import com.AbsoluteValue.RESTful.common.auth.dto.JwtToken;
import com.AbsoluteValue.RESTful.common.auth.properties.JwtProperties;
import com.AbsoluteValue.RESTful.common.auth.token.IssuedTokens;
import com.AbsoluteValue.RESTful.common.auth.token.TokenType;
import com.AbsoluteValue.RESTful.common.config.JwtConfig;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

@Component
public class JwtUtil {

    private final JwtProperties properties;
    private final JwtEncoder encoder;
    private final JwtDecoder refreshTokenDecoder;
    private final Clock clock;

    public JwtUtil(JwtProperties properties, JwtEncoder encoder,
                   @Qualifier("refreshTokenDecoder") JwtDecoder refreshTokenDecoder, Clock clock) {
        this.properties = properties;
        this.encoder = encoder;
        this.refreshTokenDecoder = refreshTokenDecoder;
        this.clock = clock;
    }

    public IssuedTokens issueTokens(Authentication authentication, String refreshTokenFamilyId) {
        UserDetails principal = (UserDetails) authentication.getPrincipal();
        Instant now = clock.instant();
        Instant accessExpiresAt = now.plus(properties.accessTokenExpiration());
        Instant refreshExpiresAt = now.plus(properties.refreshTokenExpiration());
        String accessTokenId = UUID.randomUUID().toString();
        String refreshTokenId = UUID.randomUUID().toString();
        String familyId = refreshTokenFamilyId;
        if (familyId == null) {
            familyId = UUID.randomUUID().toString();
        }

        List<String> authorities = principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        JwtClaimsSet accessClaims = accessClaims(principal, authorities, accessTokenId, now, accessExpiresAt);
        JwtClaimsSet refreshClaims = refreshClaims(principal, refreshTokenId, familyId, now, refreshExpiresAt);

        JwsHeader headers = JwsHeader.with(SignatureAlgorithm.RS256)
                .keyId(properties.keyId())
                .type("JWT")
                .build();
        String accessToken = encode(headers, accessClaims);
        String refreshToken = encode(headers, refreshClaims);

        JwtToken response = new JwtToken(
                "Bearer",
                accessToken,
                refreshToken,
                properties.accessTokenExpiration().toSeconds()
        );
        return new IssuedTokens(response, refreshTokenId, familyId, refreshExpiresAt);
    }

    private JwtClaimsSet accessClaims(UserDetails principal, List<String> authorities, String tokenId,
                                      Instant issuedAt, Instant expiresAt) {
        return JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(principal.getUsername())
                .id(tokenId)
                .audience(List.of(properties.audience()))
                .claim(JwtConfig.TOKEN_TYPE_CLAIM, TokenType.ACCESS.name())
                .claim(JwtConfig.AUTHORITIES_CLAIM, authorities)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
    }

    private JwtClaimsSet refreshClaims(UserDetails principal, String tokenId, String familyId,
                                       Instant issuedAt, Instant expiresAt) {
        return JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(principal.getUsername())
                .id(tokenId)
                .audience(List.of(properties.audience()))
                .claim(JwtConfig.TOKEN_TYPE_CLAIM, TokenType.REFRESH.name())
                .claim(JwtConfig.FAMILY_ID_CLAIM, familyId)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
    }

    private String encode(JwsHeader headers, JwtClaimsSet claims) {
        return encoder.encode(JwtEncoderParameters.from(headers, claims)).getTokenValue();
    }

    public Jwt parseRefreshToken(String token) {
        Jwt jwt = refreshTokenDecoder.decode(token);
        if (jwt.getId() == null || jwt.getId().isBlank()
                || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new JwtException("Required refresh token claims are missing");
        }
        String familyId = jwt.getClaimAsString(JwtConfig.FAMILY_ID_CLAIM);
        if (familyId == null || familyId.isBlank()) {
            throw new JwtException("Required refresh token claims are missing");
        }
        return jwt;
    }
}
