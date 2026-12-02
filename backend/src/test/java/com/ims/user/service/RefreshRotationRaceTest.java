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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * 같은 리프레시 토큰의 동시 재발급 — 실제 Redis에서 토큰 교체의 원자성 확인
 * 확인 방법 : 현재 토큰 대조와 새 토큰 저장을 따로 부르면 실패
 * ./gradlew concurrencyTestPg 로 실행 (테스트 Redis 6390)
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "\\d+")
class RefreshRotationRaceTest {

    private static final int THREADS = 10;

    private final long userId = ThreadLocalRandom.current().nextLong(1_000_000, 9_000_000);
    private final LoginRequest request = new LoginRequest("race@test.com", "Password1!");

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
        given(userRepository.findByEmail(request.email())).willReturn(Optional.of(user));
        given(userRepository.findById(userId)).willReturn(Optional.of(user));
        given(passwordEncoder.matches(any(), any())).willReturn(true);

        userService = new UserService(userRepository, passwordEncoder, new JwtProvider(props),
                redisTemplate, mock(LoginAttemptService.class));
    }

    @AfterEach
    void tearDown() {
        Set<String> keys = redisTemplate.keys("refresh:" + userId + ":*");
        if (!keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
        connectionFactory.destroy();
    }

    @Test
    @DisplayName("같은 토큰으로 동시에 재발급 - 전부 성공하고 같은 리프레시 토큰을 받으며 세션 유지")
    void concurrentRefresh_sameTokenForAll() throws Exception {
        // given
        LoginResponse login = userService.login(request);
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<LoginResponse>> futures = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return userService.refresh(login.refreshToken());
            }));
        }

        // when
        start.countDown();
        List<LoginResponse> results = new ArrayList<>();
        for (Future<LoginResponse> f : futures) {
            results.add(f.get(10, TimeUnit.SECONDS));
        }
        pool.shutdown();

        // then
        Set<String> refreshTokens = results.stream().map(LoginResponse::refreshToken).collect(Collectors.toSet());
        assertThat(refreshTokens).hasSize(1);
        assertThat(userService.refresh(refreshTokens.iterator().next()).accessToken()).isNotBlank();
    }
}
