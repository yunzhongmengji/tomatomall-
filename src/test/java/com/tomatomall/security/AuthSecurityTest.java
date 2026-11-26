package com.tomatomall.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class AuthSecurityTest {

    @Test
    void testJwtAccessAndRefreshTokenLifecycle() {
        JwtProperties props = new JwtProperties();
        props.setSecret("TomatomallJwtSecretKeyForHS256SigningMustBeAtLeast32BytesLong2026!");
        props.setAccessTokenExpireSeconds(1800L);
        props.setRefreshTokenExpireSeconds(604800L);

        JwtTokenProvider provider = new JwtTokenProvider(props);
        provider.init();

        String accessToken = provider.generateAccessToken(
                1001L, "13700002703", JwtTokenProvider.USER_TYPE_MALL, Collections.singletonList(JwtTokenProvider.ROLE_USER));
        Claims accessClaims = provider.parseClaims(accessToken);

        assertEquals(1001L, provider.getUserId(accessClaims));
        assertEquals("13700002703", accessClaims.getSubject());
        assertEquals(JwtTokenProvider.USER_TYPE_MALL, provider.getUserType(accessClaims));
        assertEquals(JwtTokenProvider.TOKEN_TYPE_ACCESS, provider.getTokenType(accessClaims));
        assertEquals(Collections.singletonList(JwtTokenProvider.ROLE_USER), provider.getRoles(accessClaims));
        assertNotNull(accessClaims.getId());

        String refreshToken = provider.generateRefreshToken(
                1L, "admin", JwtTokenProvider.USER_TYPE_ADMIN, Collections.singletonList(JwtTokenProvider.ROLE_ADMIN));
        Claims refreshClaims = provider.parseClaims(refreshToken);

        assertEquals(1L, provider.getUserId(refreshClaims));
        assertEquals(JwtTokenProvider.USER_TYPE_ADMIN, provider.getUserType(refreshClaims));
        assertEquals(JwtTokenProvider.TOKEN_TYPE_REFRESH, provider.getTokenType(refreshClaims));
        assertEquals(Collections.singletonList(JwtTokenProvider.ROLE_ADMIN), provider.getRoles(refreshClaims));
    }

    @Test
    void testPasswordCompatHelperBcryptAndLegacyMd5() {
        PasswordCompatHelper helper = new PasswordCompatHelper(new BCryptPasswordEncoder());

        String encoded = helper.encode("123456");
        assertTrue(helper.isBcryptHash(encoded));
        assertTrue(helper.matches("123456", encoded));
        assertFalse(helper.matches("wrong", encoded));

        String legacyMd5 = DigestUtils.md5DigestAsHex("123456".getBytes(StandardCharsets.UTF_8));
        assertFalse(helper.isBcryptHash(legacyMd5));
        assertTrue(helper.matches("123456", legacyMd5));
        assertTrue(helper.matches(legacyMd5, legacyMd5));
        assertFalse(helper.matches("wrong", legacyMd5));
    }
}
