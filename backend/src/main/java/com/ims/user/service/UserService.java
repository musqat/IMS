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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private static final String REFRESH_KEY_PREFIX = "refresh:";
    private static final Duration REFRESH_TTL = Duration.ofDays(14);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final StringRedisTemplate redisTemplate;
    private final LoginAttemptService loginAttemptService;

    /**
     * 회원가입 (auto-login)
     * - 이메일 중복 검증
     * - companyCode 랜덤 생성 (충돌 시 재생성)
     * - 가입 완료 후 Access/Refresh 토큰 즉시 발급
     */
    @Transactional
    public LoginResponse signUp(RegisterRequest request) {
        return issueTokens(register(request).getId());
    }

    /** 토큰 없이 계정만 생성. 이메일 중복 검증 · 회사 코드 생성 */
    @Transactional
    public User register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new ImsException(ErrorCode.DUPLICATE_EMAIL);
        }
        String companyCode = generateUniqueCompanyCode();
        return userRepository.save(User.register(request.email(), request.password(), request.companyName(),
                companyCode, passwordEncoder));
    }

    /**
     * 로그인
     * - 이메일로 User 조회
     * - 비밀번호 검증
     * - Access/Refresh 토큰 발급 후 Redis에 Refresh 토큰 저장
     * - 로그인마다 새 세션. 같은 회사 계정의 다른 기기 세션 유지
     */
    @Transactional
    public LoginResponse login(LoginRequest request) {
        loginAttemptService.checkNotLocked(request.email());

        User user = userRepository.findByEmail(request.email()).orElse(null);
        if (user == null || !user.matchesPassword(request.password(), passwordEncoder)) {
            // 계정이 없을 때도 센다. 세지 않으면 존재하는 계정만 잠겨 열거에 쓰인다
            loginAttemptService.recordFailure(request.email());
            throw new ImsException(ErrorCode.LOGIN_FAILED);
        }
        loginAttemptService.reset(request.email());

        return issueTokens(user.getId());
    }

    /**
     * Access/Refresh 토큰 재발급 (Refresh Token Rotation)
     * - Refresh 토큰 서명 유효성 검증
     * - Redis에 저장된 토큰과 일치 여부 확인
     * - 새 Access + Refresh 토큰 모두 발급, Redis 갱신 (기존 토큰 즉시 무효화)
     * - 그 세션의 토큰만 교체. 다른 기기 세션과 무관
     */
    @Transactional
    public LoginResponse refresh(String refreshToken) {
        if (!jwtProvider.isValid(refreshToken) || !jwtProvider.isRefreshToken(refreshToken)) {
            throw new ImsException(ErrorCode.INVALID_TOKEN);
        }
        Long userId = jwtProvider.getUserId(refreshToken);
        String sessionId = jwtProvider.getSessionId(refreshToken);
        if (sessionId == null) {
            throw new ImsException(ErrorCode.INVALID_TOKEN);
        }

        // 저장된 토큰과 대조하지 못하면 재발급을 막는다. 회전 검사를 건너뛸 수 없다
        String stored;
        try {
            stored = redisTemplate.opsForValue().get(refreshKey(userId, sessionId));
        } catch (DataAccessException e) {
            throw new ImsException(ErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        if (stored == null || !stored.equals(refreshToken)) {
            throw new ImsException(ErrorCode.INVALID_TOKEN);
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ImsException(ErrorCode.USER_NOT_FOUND));

        String newAccessToken = jwtProvider.generateAccessToken(user.getId());
        String newRefreshToken = jwtProvider.generateRefreshToken(user.getId(), sessionId);
        try {
            redisTemplate.opsForValue().set(refreshKey(userId, sessionId), newRefreshToken, REFRESH_TTL);
        } catch (DataAccessException e) {
            throw new ImsException(ErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        return new LoginResponse(newAccessToken, newRefreshToken);
    }

    /**
     * 로그아웃
     * - 만료된 토큰도 허용 (클라이언트가 만료 후 로그아웃 요청하는 경우 정상 처리)
     * - userId 추출 가능 시 Redis에서 삭제, 파싱 불가 토큰은 무시(이미 무효)
     * - 그 세션의 토큰만 삭제. 다른 기기 세션 유지
     */
    @Transactional
    public void logout(String refreshToken) {
        Long userId = jwtProvider.extractUserIdLeniently(refreshToken);
        String sessionId = jwtProvider.extractSessionIdLeniently(refreshToken);
        if (userId == null || sessionId == null) return; // 완전히 유효하지 않은 토큰 — Redis 삭제 불필요
        try {
            redisTemplate.delete(refreshKey(userId, sessionId));
        } catch (DataAccessException e) {
            // 지우지 못해도 로그아웃은 끝낸다. 남은 토큰은 TTL이 지나면 사라진다
            log.warn("Refresh 토큰 삭제 실패 userId={}", userId, e);
        }
    }

    /**
     * 내 프로필 조회
     */
    public UserResponse getMe(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ImsException(ErrorCode.USER_NOT_FOUND));
        return UserResponse.from(user);
    }

    /**
     * 회사명 수정
     */
    @Transactional
    public UserResponse updateCompanyName(Long userId, String companyName) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ImsException(ErrorCode.USER_NOT_FOUND));
        user.updateCompanyName(companyName);
        return UserResponse.from(user);
    }

    /**
     * 비밀번호 변경
     * - 현재 비밀번호 BCrypt 검증
     * - 새 비밀번호 BCrypt 인코딩 후 저장
     * - 모든 기기 세션을 끊고 바꾼 기기에는 새 세션 토큰 발급
     */
    @Transactional
    public LoginResponse updatePassword(Long userId, String currentPassword, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ImsException(ErrorCode.USER_NOT_FOUND));
        if (!user.matchesPassword(currentPassword, passwordEncoder)) {
            throw new ImsException(ErrorCode.INVALID_PASSWORD);
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new ImsException(ErrorCode.SAME_AS_CURRENT_PASSWORD);
        }
        user.updatePassword(passwordEncoder.encode(newPassword));
        revokeAllSessions(userId);
        return issueTokens(userId);
    }

    /** 그 사용자의 모든 기기 리프레시 토큰 삭제. 지우지 못하면 비밀번호 변경도 되돌림 */
    private void revokeAllSessions(Long userId) {
        try {
            Set<String> keys = redisTemplate.keys(refreshKey(userId, "*"));
            if (!keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        } catch (DataAccessException e) {
            throw new ImsException(ErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }

    /** 새 세션의 Access/Refresh 토큰 발급 */
    private LoginResponse issueTokens(Long userId) {
        String sessionId = UUID.randomUUID().toString();
        String accessToken = jwtProvider.generateAccessToken(userId);
        String refreshToken = jwtProvider.generateRefreshToken(userId, sessionId);
        storeRefreshTokenBestEffort(userId, sessionId, refreshToken);
        return new LoginResponse(accessToken, refreshToken);
    }

    /** 세션별 Refresh 토큰 키 */
    private static String refreshKey(Long userId, String sessionId) {
        return REFRESH_KEY_PREFIX + userId + ":" + sessionId;
    }

    /**
     * Refresh 토큰 저장. 실패해도 로그인은 성공시킨다
     * Access 토큰은 이미 발급돼 15분간 쓸 수 있다. 저장만 못 했으니
     * 만료 뒤 재발급이 막히고 다시 로그인하면 된다.
     */
    private void storeRefreshTokenBestEffort(Long userId, String sessionId, String refreshToken) {
        try {
            redisTemplate.opsForValue().set(refreshKey(userId, sessionId), refreshToken, REFRESH_TTL);
        } catch (DataAccessException e) {
            log.warn("Refresh 토큰 저장 실패 userId={}", userId, e);
        }
    }

    /** 랜덤 숫자(10자리) 생성, 충돌 시 재생성 (최대 10회 재시도) */
    private String generateUniqueCompanyCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            String code = String.format("%010d", ThreadLocalRandom.current().nextLong(0, 10_000_000_000L));
            if (!userRepository.existsByCompanyCode(code)) {
                return code;
            }
        }
        throw new ImsException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
}
