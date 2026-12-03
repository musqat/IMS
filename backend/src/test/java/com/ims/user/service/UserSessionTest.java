package com.ims.user.service;

import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.global.security.JwtProperties;
import com.ims.global.security.JwtProvider;
import com.ims.user.dto.request.LoginRequest;
import com.ims.user.dto.response.LoginResponse;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;

/**
 * 한 회사 계정의 여러 기기 로그인 — 실제 토큰과 맵으로 흉내 낸 Redis 사용
 * 확인 방법 : 리프레시 토큰 키에서 세션 ID를 빼면 첫 테스트 실패
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserSessionTest {

    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock StringRedisTemplate redisTemplate;
    @Mock LoginAttemptService loginAttemptService;
    @Mock ValueOperations<String, String> valueOps;

    private final Map<String, String> redis = new HashMap<>();
    private final Map<String, Duration> ttl = new HashMap<>();
    private final LoginRequest request = new LoginRequest("company@test.com", "Password1!");

    private UserService userService;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties();
        props.setSecret("test-secret-key-must-be-at-least-32-bytes!!");
        props.setAccessTokenExpiry(900_000L);
        props.setRefreshTokenExpiry(1_209_600_000L);
        userService = new UserService(userRepository, passwordEncoder, new JwtProvider(props),
                redisTemplate, loginAttemptService);

        User user = User.builder().id(1L).email(request.email()).password("encoded").companyName("회사").build();
        given(userRepository.findByEmail(request.email())).willReturn(Optional.of(user));
        given(userRepository.findById(1L)).willReturn(Optional.of(user));
        given(passwordEncoder.matches(request.password(), "encoded")).willReturn(true);

        given(redisTemplate.opsForValue()).willReturn(valueOps);
        willAnswer(i -> {
            ttl.put(i.getArgument(0), i.getArgument(2));
            return redis.put(i.getArgument(0), i.getArgument(1));
        }).given(valueOps).set(anyString(), anyString(), any(Duration.class));
        given(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .willAnswer(i -> rotate(i.getArgument(1), i.getArgument(2), i.getArgument(3),
                        i.getArgument(4), i.getArgument(5)));
        given(valueOps.get(any())).willAnswer(i -> redis.get(i.<String>getArgument(0)));
        given(redisTemplate.delete(anyString())).willAnswer(i -> redis.remove(i.<String>getArgument(0)) != null);
        given(redisTemplate.scan(any(ScanOptions.class))).willAnswer(i -> {
            String prefix = i.<ScanOptions>getArgument(0).getPattern().replace("*", "");
            return FakeCursor.of(redis.keySet().stream().filter(k -> k.startsWith(prefix)).collect(Collectors.toSet()));
        });
        given(redisTemplate.delete(anyCollection())).willAnswer(i -> {
            Collection<String> keys = i.getArgument(0);
            return keys.stream().filter(k -> redis.remove(k) != null).count();
        });
    }

    @Test
    @DisplayName("두 기기 로그인 - 먼저 로그인한 기기도 재발급 성공")
    void twoDevices_bothCanRefresh() {
        // given
        LoginResponse office = userService.login(request);
        LoginResponse field = userService.login(request);

        // when
        LoginResponse officeRefreshed = userService.refresh(office.refreshToken());
        LoginResponse fieldRefreshed = userService.refresh(field.refreshToken());

        // then
        assertThat(office.refreshToken()).isNotEqualTo(field.refreshToken());
        assertThat(officeRefreshed.accessToken()).isNotBlank();
        assertThat(fieldRefreshed.accessToken()).isNotBlank();
    }

    @Test
    @DisplayName("한 기기 로그아웃 - 그 기기만 재발급 거부, 다른 기기는 유지")
    void logoutOneDevice_keepsOther() {
        // given
        LoginResponse office = userService.login(request);
        LoginResponse field = userService.login(request);

        // when
        userService.logout(office.refreshToken());

        // then
        assertThatThrownBy(() -> userService.refresh(office.refreshToken()))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TOKEN);
        assertThat(userService.refresh(field.refreshToken()).accessToken()).isNotBlank();
    }

    @Test
    @DisplayName("비밀번호 변경 - 다른 기기 세션은 끊고 바꾼 기기는 새 토큰으로 유지")
    void changePassword_revokesOtherDevices() {
        // given
        LoginResponse office = userService.login(request);
        LoginResponse field = userService.login(request);
        given(passwordEncoder.matches("NewPassword1!", "encoded")).willReturn(false);
        given(passwordEncoder.encode("NewPassword1!")).willReturn("encoded-new");

        // when
        LoginResponse changed = userService.updatePassword(1L, request.password(), "NewPassword1!");

        // then
        assertThatThrownBy(() -> userService.refresh(office.refreshToken()))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TOKEN);
        assertThatThrownBy(() -> userService.refresh(field.refreshToken()))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TOKEN);
        assertThat(userService.refresh(changed.refreshToken()).accessToken()).isNotBlank();
    }

    @Test
    @DisplayName("재발급 - 같은 초에 재발급해도 새 리프레시 토큰은 이전 토큰과 다름")
    void refresh_rotatesToDifferentToken() {
        // given
        LoginResponse login = userService.login(request);

        // when
        LoginResponse refreshed = userService.refresh(login.refreshToken());

        // then
        assertThat(refreshed.refreshToken()).isNotEqualTo(login.refreshToken());
    }

    @Test
    @DisplayName("옛 토큰 재사용 - 유예가 지난 뒤 이미 재발급에 쓴 토큰이 다시 오면 그 세션을 끊음")
    void reuseAfterGrace_revokesSession() {
        // given
        LoginResponse login = userService.login(request);
        LoginResponse rotated = userService.refresh(login.refreshToken());
        expireShortLivedKeys();

        // when & then
        assertThatThrownBy(() -> userService.refresh(login.refreshToken()))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TOKEN);
        assertThatThrownBy(() -> userService.refresh(rotated.refreshToken()))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TOKEN);
    }

    @Test
    @DisplayName("옛 토큰 재사용 - 재발급 직후 같은 토큰이 다시 오면 현재 토큰을 돌려주고 세션 유지 (두 탭 동시 재발급)")
    void reuseWithinGrace_returnsCurrentToken() {
        // given
        LoginResponse login = userService.login(request);
        LoginResponse first = userService.refresh(login.refreshToken());

        // when
        LoginResponse second = userService.refresh(login.refreshToken());

        // then
        assertThat(second.refreshToken()).isEqualTo(first.refreshToken());
        assertThat(second.accessToken()).isNotBlank();
        assertThat(userService.refresh(first.refreshToken()).accessToken()).isNotBlank();
    }

    @Test
    @DisplayName("옛 토큰 재사용 - 끊기는 건 그 기기 세션뿐, 다른 기기는 유지")
    void reuseAfterGrace_keepsOtherDevices() {
        // given
        LoginResponse office = userService.login(request);
        LoginResponse field = userService.login(request);
        userService.refresh(office.refreshToken());
        expireShortLivedKeys();

        // when
        assertThatThrownBy(() -> userService.refresh(office.refreshToken()))
                .isInstanceOf(ImsException.class);

        // then
        assertThat(userService.refresh(field.refreshToken()).accessToken()).isNotBlank();
    }

    /** 교체 스크립트 흉내 */
    private String rotate(List<String> keys, String presented, String next, String ttlMillis, String graceMillis) {
        String current = redis.get(keys.get(0));
        if (!presented.equals(current)) {
            return current;
        }
        redis.put(keys.get(1), presented);
        ttl.put(keys.get(1), Duration.ofMillis(Long.parseLong(graceMillis)));
        redis.put(keys.get(0), next);
        ttl.put(keys.get(0), Duration.ofMillis(Long.parseLong(ttlMillis)));
        return next;
    }

    /** 유예처럼 짧게 둔 키의 만료 흉내. 리프레시 토큰 TTL(2주)보다 짧은 키를 지움 */
    private void expireShortLivedKeys() {
        ttl.entrySet().removeIf(e -> {
            boolean shortLived = e.getValue().compareTo(Duration.ofDays(1)) < 0;
            if (shortLived) {
                redis.remove(e.getKey());
            }
            return shortLived;
        });
    }
}
