package com.ims.global.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class JwtProviderTest {

    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties();
        props.setSecret("test-secret-key-must-be-at-least-32-bytes!!");
        props.setAccessTokenExpiry(3600_000L);   // 1시간
        props.setRefreshTokenExpiry(1_209_600_000L); // 2주
        jwtProvider = new JwtProvider(props);
    }

    @Test
    @DisplayName("Access 토큰 생성 및 userId 추출 성공")
    void generateAccessToken_and_getUserId() {
        // when
        String token = jwtProvider.generateAccessToken(42L);

        // then
        assertThat(token).isNotBlank();
        assertThat(jwtProvider.getUserId(token)).isEqualTo(42L);
    }

    @Test
    @DisplayName("Refresh 토큰 생성 및 isRefreshToken 확인")
    void generateRefreshToken_isRefreshToken() {
        // when
        String token = jwtProvider.generateRefreshToken(42L, "s1");

        // then
        assertThat(jwtProvider.isRefreshToken(token)).isTrue();
    }

    @Test
    @DisplayName("Access 토큰은 isRefreshToken = false")
    void accessToken_isNotRefreshToken() {
        // when
        String token = jwtProvider.generateAccessToken(1L);

        // then
        assertThat(jwtProvider.isRefreshToken(token)).isFalse();
    }

    @Test
    @DisplayName("유효한 토큰 → isValid = true")
    void isValid_validToken() {
        // when
        String token = jwtProvider.generateAccessToken(1L);

        // then
        assertThat(jwtProvider.isValid(token)).isTrue();
    }

    @Test
    @DisplayName("변조된 토큰 → isValid = false")
    void isValid_tamperedToken() {
        // when & then
        assertThat(jwtProvider.isValid("not.a.valid.token")).isFalse();
    }

    @Test
    @DisplayName("만료된 토큰 → isValid = false")
    void isValid_expiredToken() {
        // given
        JwtProperties props = new JwtProperties();
        props.setSecret("test-secret-key-must-be-at-least-32-bytes!!");
        props.setAccessTokenExpiry(-1000L); // 이미 만료
        props.setRefreshTokenExpiry(-1000L);
        JwtProvider expiredProvider = new JwtProvider(props);

        // when
        String token = expiredProvider.generateAccessToken(1L);

        // then
        assertThat(jwtProvider.isValid(token)).isFalse();
    }

    @Test
    @DisplayName("Refresh 토큰의 세션 ID 추출")
    void getSessionId_fromRefreshToken() {
        // when
        String token = jwtProvider.generateRefreshToken(42L, "session-a");

        // then
        assertThat(jwtProvider.getSessionId(token)).isEqualTo("session-a");
        assertThat(jwtProvider.getUserId(token)).isEqualTo(42L);
    }

    @Test
    @DisplayName("만료된 Refresh 토큰 - userId와 세션 ID 추출 허용")
    void extractLeniently_expiredToken() {
        // given
        JwtProperties props = new JwtProperties();
        props.setSecret("test-secret-key-must-be-at-least-32-bytes!!");
        props.setAccessTokenExpiry(-1000L);
        props.setRefreshTokenExpiry(-1000L);
        String expired = new JwtProvider(props).generateRefreshToken(42L, "session-a");

        // when & then
        assertThat(jwtProvider.extractUserIdLeniently(expired)).isEqualTo(42L);
        assertThat(jwtProvider.extractSessionIdLeniently(expired)).isEqualTo("session-a");
    }

    @Test
    @DisplayName("유효한 Refresh 토큰 - userId와 세션 ID 추출")
    void extractLeniently_validToken() {
        // when
        String token = jwtProvider.generateRefreshToken(42L, "session-a");

        // then
        assertThat(jwtProvider.extractUserIdLeniently(token)).isEqualTo(42L);
        assertThat(jwtProvider.extractSessionIdLeniently(token)).isEqualTo("session-a");
    }

    @Test
    @DisplayName("서명이 틀린 토큰 - userId와 세션 ID 모두 null")
    void extractLeniently_tamperedToken() {
        // when & then
        assertThat(jwtProvider.extractUserIdLeniently("not.a.valid.token")).isNull();
        assertThat(jwtProvider.extractSessionIdLeniently("not.a.valid.token")).isNull();
    }

    @Test
    @DisplayName("세션 ID 없는 토큰 - 세션 ID null")
    void extractSessionId_accessToken() {
        // when
        String token = jwtProvider.generateAccessToken(42L);

        // then
        assertThat(jwtProvider.extractSessionIdLeniently(token)).isNull();
    }
}
