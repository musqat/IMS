package com.ims.user.service;

import com.ims.global.security.JwtProperties;
import com.ims.global.security.JwtProvider;
import com.ims.user.dto.request.LoginRequest;
import com.ims.user.dto.response.LoginResponse;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * 비밀번호 변경 때 세션 일괄 삭제 — 실제 Redis에서 여러 번에 나눠 훑어도 빠짐없이 지우는지 확인
 * 확인 방법 : 커서의 첫 묶음만 읽으면 실패
 * ./gradlew concurrencyTestPg 로 실행 (테스트 Redis 6390)
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "\\d+")
class SessionRevokeRedisTest {

    private static final int SESSIONS = 250;

    private final long userId = ThreadLocalRandom.current().nextLong(1_000_000, 9_000_000);
    private final long otherUserId = userId + 1;
    private final LoginRequest request = new LoginRequest("revoke@test.com", "Password1!");
    private final LoginRequest otherRequest = new LoginRequest("other@test.com", "Password1!");

    private LettuceConnectionFactory connectionFactory;
    private StringRedisTemplate redisTemplate;
    private UserService userService;

    @BeforeEach
    void setUp() {
        connectionFactory = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("localhost", Integer.parseInt(System.getenv("TEST_REDIS_PORT"))));
        connectionFactory.afterPropertiesSet();
        connectionFactory.start();
        redisTemplate = new StringRedisTemplate(connectionFactory);

        JwtProperties props = new JwtProperties();
        props.setSecret("test-secret-key-must-be-at-least-32-bytes!!");
        props.setAccessTokenExpiry(900_000L);
        props.setRefreshTokenExpiry(1_209_600_000L);

        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        User user = User.builder().id(userId).email(request.email()).password("encoded").companyName("회사").build();
        User other = User.builder().id(otherUserId).email(otherRequest.email()).password("encoded")
                .companyName("다른 회사").build();
        given(userRepository.findByEmail(request.email())).willReturn(Optional.of(user));
        given(userRepository.findByEmail(otherRequest.email())).willReturn(Optional.of(other));
        given(userRepository.findById(userId)).willReturn(Optional.of(user));
        given(userRepository.findById(otherUserId)).willReturn(Optional.of(other));
        given(passwordEncoder.matches("Password1!", "encoded")).willReturn(true);
        given(passwordEncoder.matches("NewPassword1!", "encoded")).willReturn(false);
        given(passwordEncoder.encode("NewPassword1!")).willReturn("encoded-new");

        userService = new UserService(userRepository, passwordEncoder, new JwtProvider(props),
                redisTemplate, mock(LoginAttemptService.class));
    }

    @AfterEach
    void tearDown() {
        for (long id : new long[]{userId, otherUserId}) {
            Set<String> keys = redisTemplate.keys("refresh:" + id + ":*");
            if (!keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        }
        connectionFactory.destroy();
    }

    @Test
    @DisplayName("세션이 많아도 비밀번호 변경이 그 사용자 세션을 전부 지우고 다른 사용자 세션은 남김")
    void changePassword_revokesEverySession() {
        // given
        for (int i = 0; i < SESSIONS; i++) {
            userService.login(request);
        }
        LoginResponse other = userService.login(otherRequest);

        // when
        LoginResponse changed = userService.updatePassword(userId, "Password1!", "NewPassword1!");

        // then
        assertThat(redisTemplate.keys("refresh:" + userId + ":*")).hasSize(1);
        assertThat(userService.refresh(changed.refreshToken()).accessToken()).isNotBlank();
        assertThat(userService.refresh(other.refreshToken()).accessToken()).isNotBlank();
    }
}
