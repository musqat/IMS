package com.ims.user.service;

import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.global.security.JwtProvider;
import com.ims.user.dto.request.LoginRequest;
import com.ims.user.dto.request.RegisterRequest;
import com.ims.user.dto.response.LoginResponse;
import com.ims.user.dto.response.UserResponse;
import com.ims.user.entity.User;
import com.ims.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.BDDMockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @InjectMocks
    private UserService userService;

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtProvider jwtProvider;
    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private ValueOperations<String, String> valueOps;

    @Test
    @DisplayName("회원가입 성공 — 토큰 즉시 발급 (auto-login)")
    void signUp_success() {
        // given
        RegisterRequest request = new RegisterRequest("test@test.com", "password123", "테스트회사");
        User saved = User.builder().id(1L).email("test@test.com").password("encodedPassword")
                .companyName("테스트회사").companyCode("1000000001").build();
        given(userRepository.existsByEmail(request.email())).willReturn(false);
        given(userRepository.existsByCompanyCode(any())).willReturn(false);
        given(passwordEncoder.encode(request.password())).willReturn("encodedPassword");
        given(userRepository.save(any())).willReturn(saved);
        given(jwtProvider.generateAccessToken(1L)).willReturn("accessToken");
        given(jwtProvider.generateRefreshToken(eq(1L), anyString())).willReturn("refreshToken");
        given(redisTemplate.opsForValue()).willReturn(valueOps);

        // when
        LoginResponse response = userService.signUp(request);

        // then
        assertThat(response.accessToken()).isEqualTo("accessToken");
        assertThat(response.refreshToken()).isEqualTo("refreshToken");
        then(userRepository).should(times(1)).save(any(User.class));
        then(valueOps).should().set(startsWith("refresh:1:"), eq("refreshToken"), any());
    }

    @Test
    @DisplayName("회원가입 실패 - 이메일 중복")
    void signUp_duplicateEmail() {
        // given
        RegisterRequest request = new RegisterRequest("test@test.com", "password123", "테스트회사");
        given(userRepository.existsByEmail(request.email())).willReturn(true);

        // when & then
        assertThatThrownBy(() -> userService.signUp(request))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.DUPLICATE_EMAIL);
    }

    @Test
    @DisplayName("로그인 성공")
    void login_success() {
        // given
        User user = User.builder().id(1L).email("test@test.com").password("encodedPassword")
                .companyName("테스트회사").build();
        LoginRequest request = new LoginRequest("test@test.com", "encodedPassword");
        given(userRepository.findByEmail(request.email())).willReturn(Optional.of(user));
        given(passwordEncoder.matches(request.password(), user.getPassword())).willReturn(true);
        given(jwtProvider.generateAccessToken(any())).willReturn("accessToken");
        given(jwtProvider.generateRefreshToken(any(), anyString())).willReturn("refreshToken");
        given(redisTemplate.opsForValue()).willReturn(valueOps);

        // when
        LoginResponse response = userService.login(request);

        // then
        assertThat(response.accessToken()).isEqualTo("accessToken");
        assertThat(response.refreshToken()).isEqualTo("refreshToken");
        then(valueOps).should().set(startsWith("refresh:1:"), eq("refreshToken"), any());
    }

    @Test
    @DisplayName("로그인 실패 - 비밀번호 불일치")
    void login_invalidPassword() {
        // given
        User user = User.builder().email("test@test.com").password("encodedPassword")
                .companyName("테스트회사").build();
        LoginRequest request = new LoginRequest("test@test.com", "wrongPassword");
        given(userRepository.findByEmail(request.email())).willReturn(Optional.of(user));
        given(passwordEncoder.matches(request.password(), user.getPassword())).willReturn(false);

        // when & then
        assertThatThrownBy(() -> userService.login(request))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.LOGIN_FAILED);
    }

    @Test
    @DisplayName("토큰 재발급 성공 - Access/Refresh 모두 재발급 및 Redis 갱신")
    void refresh_success() {
        // given
        User user = User.builder().id(1L).email("test@test.com").password("encodedPassword")
                .companyName("테스트회사").build();
        givenValidRefreshToken("refreshToken");
        given(jwtProvider.generateRefreshToken(1L, "s1")).willReturn("newRefreshToken");
        givenRotationReturns("newRefreshToken");
        given(userRepository.findById(1L)).willReturn(Optional.of(user));
        given(jwtProvider.generateAccessToken(1L)).willReturn("newAccessToken");

        // when
        LoginResponse result = userService.refresh("refreshToken");

        // then
        assertThat(result.accessToken()).isEqualTo("newAccessToken");
        assertThat(result.refreshToken()).isEqualTo("newRefreshToken");
        then(redisTemplate).should().execute(any(RedisScript.class),
                eq(List.of("refresh:1:s1", "refresh:1:s1:previous")), any(Object[].class));
    }

    @Test
    @DisplayName("토큰 재발급 실패 - 세션 ID 없는 옛 형식 토큰")
    void refresh_noSessionId() {
        // given
        given(jwtProvider.isValid("oldToken")).willReturn(true);
        given(jwtProvider.isRefreshToken("oldToken")).willReturn(true);
        given(jwtProvider.getUserId("oldToken")).willReturn(1L);
        given(jwtProvider.getSessionId("oldToken")).willReturn(null);

        // when & then
        assertThatThrownBy(() -> userService.refresh("oldToken"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TOKEN);
        then(redisTemplate).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("로그아웃 무시 - 세션 ID 없는 옛 형식 토큰 (Redis 삭제 없음)")
    void logout_noSessionId() {
        // given
        given(jwtProvider.extractUserIdLeniently("oldToken")).willReturn(1L);
        given(jwtProvider.extractSessionIdLeniently("oldToken")).willReturn(null);

        // when
        userService.logout("oldToken");

        // then
        then(redisTemplate).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("토큰 재발급 실패 - 유효하지 않은 토큰")
    void refresh_invalidToken() {
        // given
        given(jwtProvider.isValid("refreshToken")).willReturn(false);

        // when & then
        assertThatThrownBy(() -> userService.refresh("refreshToken"))
                .isInstanceOf(ImsException.class);
    }

    @Test
    @DisplayName("토큰 재발급 실패 - 현재 토큰도 직전 토큰도 아니면 세션 삭제")
    void refresh_redisTokenMismatch() {
        // given
        givenValidRefreshToken("refreshToken");
        givenRotationReturns("differentToken");
        given(redisTemplate.opsForValue()).willReturn(valueOps);
        given(valueOps.get("refresh:1:s1:previous")).willReturn(null);

        // when & then
        assertThatThrownBy(() -> userService.refresh("refreshToken"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TOKEN);
        then(redisTemplate).should().delete(List.of("refresh:1:s1", "refresh:1:s1:previous"));
    }

    @Test
    @DisplayName("토큰 재발급 - 유예 안의 직전 토큰이면 현재 리프레시 토큰과 새 Access 토큰 반환")
    void refresh_previousTokenWithinGrace() {
        // given
        User user = User.builder().id(1L).email("test@test.com").password("encodedPassword")
                .companyName("테스트회사").build();
        givenValidRefreshToken("previousToken");
        givenRotationReturns("currentToken");
        given(redisTemplate.opsForValue()).willReturn(valueOps);
        given(valueOps.get("refresh:1:s1:previous")).willReturn("previousToken");
        given(userRepository.findById(1L)).willReturn(Optional.of(user));
        given(jwtProvider.generateAccessToken(1L)).willReturn("newAccessToken");

        // when
        LoginResponse result = userService.refresh("previousToken");

        // then
        assertThat(result.refreshToken()).isEqualTo("currentToken");
        assertThat(result.accessToken()).isEqualTo("newAccessToken");
        then(redisTemplate).should(never()).delete(anyCollection());
    }

    /** 서명 · 종류 · 사용자 1 · 세션 s1이 유효한 리프레시 토큰 */
    private void givenValidRefreshToken(String token) {
        given(jwtProvider.isValid(token)).willReturn(true);
        given(jwtProvider.isRefreshToken(token)).willReturn(true);
        given(jwtProvider.getUserId(token)).willReturn(1L);
        given(jwtProvider.getSessionId(token)).willReturn("s1");
    }

    /** 교체 스크립트 결과. 새 토큰이면 교체 성공, 다른 값이면 저장된 현재 토큰, null이면 세션 없음 */
    private void givenRotationReturns(String current) {
        given(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class))).willReturn(current);
    }

    @Test
    @DisplayName("로그아웃 성공 - 정상 토큰")
    void logout_success() {
        // given
        given(jwtProvider.extractUserIdLeniently("refreshToken")).willReturn(1L);
        given(jwtProvider.extractSessionIdLeniently("refreshToken")).willReturn("s1");

        // when
        userService.logout("refreshToken");

        // then
        then(redisTemplate).should().delete("refresh:1:s1");
    }

    @Test
    @DisplayName("로그아웃 성공 - 만료된 토큰도 허용 (Redis만 정리)")
    void logout_expiredToken() {
        // given
        given(jwtProvider.extractUserIdLeniently("expiredToken")).willReturn(1L);
        given(jwtProvider.extractSessionIdLeniently("expiredToken")).willReturn("s1");

        // when
        userService.logout("expiredToken"); // 예외 없이 정상 처리

        // then
        then(redisTemplate).should().delete("refresh:1:s1");
    }

    @Test
    @DisplayName("로그아웃 무시 - 파싱 불가 토큰 (Redis 삭제 없음)")
    void logout_unparsableToken() {
        // given
        given(jwtProvider.extractUserIdLeniently("garbage")).willReturn(null);

        // when
        userService.logout("garbage"); // 예외 없이 무시

        // then
        then(redisTemplate).should(never()).delete(any(String.class));
    }

    @Test
    @DisplayName("내 프로필 조회 성공")
    void getMe_success() {
        // given
        User user = User.builder().id(1L).email("test@test.com").password("encoded")
                .companyName("테스트회사").companyCode("1000000001").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(user));

        // when
        UserResponse response = userService.getMe(1L);

        // then
        assertThat(response.email()).isEqualTo("test@test.com");
        assertThat(response.companyName()).isEqualTo("테스트회사");
        assertThat(response.companyCode()).isEqualTo("1000000001");
    }

    @Test
    @DisplayName("회사명 수정 성공")
    void updateCompanyName_success() {
        // given
        User user = User.builder().id(1L).email("test@test.com").password("encoded")
                .companyName("구회사명").companyCode("1000000001").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(user));

        // when
        UserResponse response = userService.updateCompanyName(1L, "신회사명");

        // then
        assertThat(response.companyName()).isEqualTo("신회사명");
    }

    @Test
    @DisplayName("비밀번호 변경 성공")
    void updatePassword_success() {
        // given
        User user = User.builder().id(1L).email("test@test.com").password("encodedOld")
                .companyName("테스트회사").companyCode("1000000001").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(user));
        given(passwordEncoder.matches("oldPw", "encodedOld")).willReturn(true);
        given(passwordEncoder.matches("newPw", "encodedOld")).willReturn(false);
        given(passwordEncoder.encode("newPw")).willReturn("encodedNew");
        given(redisTemplate.opsForValue()).willReturn(valueOps);
        given(redisTemplate.scan(any(ScanOptions.class)))
                .willAnswer(i -> FakeCursor.of(List.of("refresh:1:s1", "refresh:1:s2")));

        // when & then
        assertThatNoException().isThrownBy(() -> userService.updatePassword(1L, "oldPw", "newPw"));
        then(redisTemplate).should().delete(Set.of("refresh:1:s1", "refresh:1:s2"));
        then(redisTemplate).should(never()).keys(anyString());
    }

    @Test
    @DisplayName("비밀번호 변경 실패 - 세션을 지우지 못하면 DEPENDENCY_UNAVAILABLE, 변경도 되돌림")
    void updatePassword_redisDown_fails() {
        // given
        User user = User.builder().id(1L).email("test@test.com").password("encodedOld")
                .companyName("테스트회사").companyCode("1000000001").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(user));
        given(passwordEncoder.matches("oldPw", "encodedOld")).willReturn(true);
        given(passwordEncoder.matches("newPw", "encodedOld")).willReturn(false);
        given(passwordEncoder.encode("newPw")).willReturn("encodedNew");
        given(redisTemplate.scan(any(ScanOptions.class))).willThrow(new RedisConnectionFailureException("down"));

        // when & then
        assertThatThrownBy(() -> userService.updatePassword(1L, "oldPw", "newPw"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    @DisplayName("비밀번호 변경 실패 - 현재 비밀번호 불일치")
    void updatePassword_wrongCurrentPassword() {
        // given
        User user = User.builder().id(1L).email("test@test.com").password("encodedOld")
                .companyName("테스트회사").companyCode("1000000001").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(user));
        given(passwordEncoder.matches("wrongPw", "encodedOld")).willReturn(false);

        // when & then
        assertThatThrownBy(() -> userService.updatePassword(1L, "wrongPw", "newPw"))
                .isInstanceOf(ImsException.class);
    }

    @Test
    @DisplayName("비밀번호 변경 실패 - 현재 비밀번호와 동일")
    void updatePassword_sameAsCurrentPassword() {
        // given
        User user = User.builder().id(1L).email("test@test.com").password("encodedSame")
                .companyName("테스트회사").companyCode("1000000001").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(user));
        // currentPassword 검증 통과, 새 비밀번호도 동일 → SAME_AS_CURRENT_PASSWORD
        given(passwordEncoder.matches("samePw", "encodedSame")).willReturn(true);

        // when & then
        assertThatThrownBy(() -> userService.updatePassword(1L, "samePw", "samePw"))
                .isInstanceOf(ImsException.class);
    }

    @Test
    @DisplayName("토큰 재발급 실패 - Redis에 저장된 토큰 없음 (만료 또는 로그아웃)")
    void refresh_redisNull() {
        // given
        givenValidRefreshToken("refreshToken");
        givenRotationReturns(null); // Redis에 없음

        // when & then
        assertThatThrownBy(() -> userService.refresh("refreshToken"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TOKEN);
    }

    @Test
    @DisplayName("토큰 재발급 실패 - 토큰 유효하지만 DB에 User 없음")
    void refresh_userNotFound() {
        // given
        givenValidRefreshToken("refreshToken");
        given(jwtProvider.generateRefreshToken(1L, "s1")).willReturn("newRefreshToken");
        givenRotationReturns("newRefreshToken"); // 교체 성공
        given(userRepository.findById(1L)).willReturn(Optional.empty()); // User 없음

        // when & then
        assertThatThrownBy(() -> userService.refresh("refreshToken"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_FOUND);
    }

    @Test
    @DisplayName("로그인 실패 - 이메일 없음")
    void login_emailNotFound() {
        // given
        LoginRequest request = new LoginRequest("notexist@test.com", "password");
        given(userRepository.findByEmail("notexist@test.com")).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> userService.login(request))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.LOGIN_FAILED);
    }

    @Test
    @DisplayName("Redis가 죽어도 로그인은 성공한다")
    void login_redisDown() {
        // given
        LoginRequest request = new LoginRequest("test@test.com", "password123");
        User user = User.builder().id(1L).email("test@test.com").password("encodedPassword").build();
        given(userRepository.findByEmail(request.email())).willReturn(Optional.of(user));
        given(passwordEncoder.matches(request.password(), "encodedPassword")).willReturn(true);
        given(jwtProvider.generateAccessToken(1L)).willReturn("accessToken");
        given(jwtProvider.generateRefreshToken(eq(1L), anyString())).willReturn("refreshToken");
        given(redisTemplate.opsForValue()).willReturn(valueOps);
        willThrow(new RedisConnectionFailureException("연결 실패"))
                .given(valueOps).set(startsWith("refresh:1:"), eq("refreshToken"), any());

        // when
        LoginResponse response = userService.login(request);

        // then
        assertThat(response.accessToken()).isEqualTo("accessToken");
    }

    @Test
    @DisplayName("Redis가 죽어도 회원가입은 성공한다")
    void signUp_redisDown() {
        // given
        RegisterRequest request = new RegisterRequest("test@test.com", "password123", "테스트회사");
        User saved = User.builder().id(1L).email("test@test.com").password("encodedPassword")
                .companyName("테스트회사").companyCode("1000000001").build();
        given(userRepository.existsByEmail(request.email())).willReturn(false);
        given(userRepository.existsByCompanyCode(any())).willReturn(false);
        given(passwordEncoder.encode(request.password())).willReturn("encodedPassword");
        given(userRepository.save(any())).willReturn(saved);
        given(jwtProvider.generateAccessToken(1L)).willReturn("accessToken");
        given(jwtProvider.generateRefreshToken(eq(1L), anyString())).willReturn("refreshToken");
        given(redisTemplate.opsForValue()).willReturn(valueOps);
        willThrow(new RedisConnectionFailureException("연결 실패"))
                .given(valueOps).set(startsWith("refresh:1:"), eq("refreshToken"), any());

        // when
        LoginResponse response = userService.signUp(request);

        // then
        assertThat(response.refreshToken()).isEqualTo("refreshToken");
    }

    @Test
    @DisplayName("Redis가 죽으면 토큰 재발급은 막는다")
    void refresh_redisDown() {
        // given
        givenValidRefreshToken("refreshToken");
        given(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .willThrow(new RedisConnectionFailureException("연결 실패"));

        // when & then
        assertThatThrownBy(() -> userService.refresh("refreshToken"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    @DisplayName("옛 토큰 재사용 - 세션을 지우지 못하면 DEPENDENCY_UNAVAILABLE")
    void refresh_reuseDetected_redisDown() {
        // given
        givenValidRefreshToken("oldToken");
        givenRotationReturns("currentToken");
        given(redisTemplate.opsForValue()).willReturn(valueOps);
        willThrow(new RedisConnectionFailureException("연결 실패"))
                .given(redisTemplate).delete(anyCollection());

        // when & then
        assertThatThrownBy(() -> userService.refresh("oldToken"))
                .isInstanceOf(ImsException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    @DisplayName("Redis가 죽어도 로그아웃은 끝낸다")
    void logout_redisDown() {
        // given
        given(jwtProvider.extractUserIdLeniently("refreshToken")).willReturn(1L);
        given(jwtProvider.extractSessionIdLeniently("refreshToken")).willReturn("s1");
        willThrow(new RedisConnectionFailureException("연결 실패"))
                .given(redisTemplate).delete("refresh:1:s1");

        // when & then
        assertThatCode(() -> userService.logout("refreshToken")).doesNotThrowAnyException();
    }
}
