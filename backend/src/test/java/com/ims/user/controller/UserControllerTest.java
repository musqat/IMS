package com.ims.user.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.global.config.SecurityConfig;
import com.ims.global.security.JwtProvider;
import com.ims.user.dto.request.CompanyNameUpdateRequest;
import com.ims.user.dto.request.LoginRequest;
import com.ims.user.dto.request.PasswordUpdateRequest;
import com.ims.user.dto.request.RegisterRequest;
import com.ims.user.dto.response.LoginResponse;
import com.ims.user.dto.response.UserResponse;
import com.ims.user.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.mockito.BDDMockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UserController.class)
@Import(SecurityConfig.class)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtProvider jwtProvider;

    @Test
    @DisplayName("회원가입 성공 — 201 + 토큰 즉시 반환")
    void register_success() throws Exception {
        // given
        RegisterRequest request = new RegisterRequest("test@test.com", "password1", "테스트회사");
        given(userService.signUp(any())).willReturn(new LoginResponse("accessToken", "refreshToken"));

        // when & then
        mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessToken").value("accessToken"))
                .andExpect(jsonPath("$.data.refreshToken").value("refreshToken"));
    }

    @Test
    @DisplayName("회원가입 실패 - 입력값 오류")
    void register_invalidInput() throws Exception {
        // given
        RegisterRequest request = new RegisterRequest("", "password1", "테스트회사");

        // when & then
        mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("회원가입 실패 - 이메일 중복")
    void register_duplicateEmail() throws Exception {
        // given
        RegisterRequest request = new RegisterRequest("test@test.com", "password1", "테스트회사");
        given(userService.signUp(any())).willThrow(new ImsException(ErrorCode.DUPLICATE_EMAIL));

        // when & then
        mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("로그인 성공")
    void login_success() throws Exception {
        // given
        LoginRequest request = new LoginRequest("test@test.com", "password");
        given(userService.login(any())).willReturn(new LoginResponse("accessToken", "refreshToken"));

        // when & then
        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("accessToken"));
    }

    @Test
    @DisplayName("토큰 재발급 성공 - Access/Refresh 모두 반환")
    void refresh_success() throws Exception {
        // given
        given(userService.refresh(any())).willReturn(new LoginResponse("newAccessToken", "newRefreshToken"));

        // when & then
        mockMvc.perform(post("/api/v1/users/refresh")
                        .header("Authorization", "Bearer token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("newAccessToken"))
                .andExpect(jsonPath("$.data.refreshToken").value("newRefreshToken"));
    }

    @Test
    @DisplayName("내 프로필 조회 성공 - 200 OK")
    void getMe_success() throws Exception {
        // given
        UserResponse response = new UserResponse(1L, "test@test.com", "테스트회사", "1000000001");
        given(userService.getMe(1L)).willReturn(response);

        // when & then
        mockMvc.perform(get("/api/v1/users/me")
                        .with(authentication(auth(1L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("test@test.com"));
    }

    @Test
    @DisplayName("회사명 수정 성공 - 200 OK")
    void updateCompanyName_success() throws Exception {
        // given
        UserResponse response = new UserResponse(1L, "test@test.com", "신회사명", "1000000001");
        given(userService.updateCompanyName(eq(1L), eq("신회사명"))).willReturn(response);

        // when & then
        mockMvc.perform(patch("/api/v1/users/me/company-name")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CompanyNameUpdateRequest("신회사명"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyName").value("신회사명"));
    }

    @Test
    @DisplayName("비밀번호 변경 성공 - 200 OK, 바꾼 기기의 새 토큰")
    void updatePassword_success() throws Exception {
        // given
        given(userService.updatePassword(eq(1L), any(), any())).willReturn(new LoginResponse("new-access", "new-refresh"));

        // when & then
        mockMvc.perform(patch("/api/v1/users/me/password")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PasswordUpdateRequest("oldPw1234", "newPw5678"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("new-access"))
                .andExpect(jsonPath("$.data.refreshToken").value("new-refresh"));
    }

    @Test
    @DisplayName("비밀번호 변경 실패 - 미인증 401")
    void updatePassword_unauthorized() throws Exception {
        // when & then
        mockMvc.perform(patch("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PasswordUpdateRequest("oldPw1234", "newPw5678"))))
                .andExpect(status().isUnauthorized());
    }

    // ===================== 로그아웃 =====================
    // logout은 permitAll 경로이며 Authorization 헤더를 직접 파싱한다.

    @Test
    @DisplayName("로그아웃 성공 - Bearer 토큰만 서비스로 전달된다")
    void logout_success() throws Exception {
        // when
        mockMvc.perform(post("/api/v1/users/logout")
                        .header("Authorization", "Bearer refreshToken"))
                .andExpect(status().isOk());

        // then
        // "Bearer " 접두사를 제거한 값이 넘어간다
        then(userService).should().logout("refreshToken");
    }

    @Test
    @DisplayName("로그아웃 실패 - Bearer 접두사가 없으면 401")
    void logout_missingBearerPrefix() throws Exception {
        // when
        mockMvc.perform(post("/api/v1/users/logout")
                        .header("Authorization", "refreshToken"))
                .andExpect(status().isUnauthorized());

        // then
        then(userService).should(never()).logout(any());
    }

    @Test
    @DisplayName("로그아웃 실패 - Authorization 헤더가 없으면 401")
    void logout_missingHeader() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/users/logout"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("토큰 재발급 실패 - Bearer 접두사가 없으면 401")
    void refresh_missingBearerPrefix() throws Exception {
        // when
        mockMvc.perform(post("/api/v1/users/refresh")
                        .header("Authorization", "refreshToken"))
                .andExpect(status().isUnauthorized());

        // then
        then(userService).should(never()).refresh(any());
    }

    private UsernamePasswordAuthenticationToken auth(Long id) {
        return new UsernamePasswordAuthenticationToken(
                id, null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    @Test
    @DisplayName("회원가입 실패 - 비밀번호에 숫자가 없다")
    void register_passwordWithoutDigit() throws Exception {
        // given - 8자를 넘겨도 영문뿐이면 통과시키지 않는다
        RegisterRequest request = new RegisterRequest("test@test.com", "passwordonly", "테스트회사");

        // when & then
        mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("회원가입 실패 - 비밀번호가 8자 미만")
    void register_passwordTooShort() throws Exception {
        // given - 영문·숫자를 섞어도 길이가 모자라면 막는다
        RegisterRequest request = new RegisterRequest("test@test.com", "pass1", "테스트회사");

        // when & then
        mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
