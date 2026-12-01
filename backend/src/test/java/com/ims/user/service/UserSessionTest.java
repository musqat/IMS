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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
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
        willAnswer(i -> redis.put(i.getArgument(0), i.getArgument(1)))
                .given(valueOps).set(anyString(), anyString(), any(Duration.class));
        given(valueOps.get(any())).willAnswer(i -> redis.get(i.<String>getArgument(0)));
        given(redisTemplate.delete(anyString())).willAnswer(i -> redis.remove(i.<String>getArgument(0)) != null);
        given(redisTemplate.keys(anyString())).willAnswer(i -> {
            String prefix = i.<String>getArgument(0).replace("*", "");
            return redis.keySet().stream().filter(k -> k.startsWith(prefix)).collect(Collectors.toSet());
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
}
