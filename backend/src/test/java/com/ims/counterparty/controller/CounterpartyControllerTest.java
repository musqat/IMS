package com.ims.counterparty.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ims.counterparty.dto.request.CounterpartyRequest;
import com.ims.counterparty.dto.response.CounterpartyResponse;
import com.ims.counterparty.service.CounterpartyService;
import com.ims.global.config.SecurityConfig;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.global.security.JwtProvider;
import com.ims.partnership.dto.request.InviteRequest;
import com.ims.partnership.dto.response.InviteResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CounterpartyController.class)
@Import(SecurityConfig.class)
class CounterpartyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CounterpartyService counterpartyService;

    @MockitoBean
    private JwtProvider jwtProvider;

    private UsernamePasswordAuthenticationToken auth(Long id) {
        return new UsernamePasswordAuthenticationToken(id, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @Test
    @DisplayName("목록 조회 - 연결됨 줄은 회사명과 파트너십 ID 포함")
    void getList_success() throws Exception {
        // given
        given(counterpartyService.getList(1L)).willReturn(List.of(
                new CounterpartyResponse(10L, "비전전자", true, "B사", "2000000001", 100L),
                new CounterpartyResponse(11L, "소매 채널", false, null, null, null)));

        // when & then
        mockMvc.perform(get("/api/v1/counterparties").with(authentication(auth(1L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].linked").value(true))
                .andExpect(jsonPath("$.data[0].linkedCompanyName").value("B사"))
                .andExpect(jsonPath("$.data[0].partnershipId").value(100))
                .andExpect(jsonPath("$.data[1].linked").value(false));
    }

    @Test
    @DisplayName("목록 조회 실패 - 토큰 없음")
    void getList_unauthorized() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/counterparties"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("등록 성공 - 201")
    void create_success() throws Exception {
        // given
        given(counterpartyService.create(1L, "소매 채널"))
                .willReturn(new CounterpartyResponse(11L, "소매 채널", false, null, null, null));

        // when & then
        mockMvc.perform(post("/api/v1/counterparties")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CounterpartyRequest("소매 채널"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(11))
                .andExpect(jsonPath("$.data.name").value("소매 채널"));
    }

    @Test
    @DisplayName("등록 실패 - 빈 이름은 400, 서비스 호출 없음")
    void create_blankName() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/counterparties")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CounterpartyRequest("  "))))
                .andExpect(status().isBadRequest());
        then(counterpartyService).should(never()).create(anyLong(), any());
    }

    @Test
    @DisplayName("등록 실패 - 100자를 넘는 이름은 400")
    void create_tooLongName() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/counterparties")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CounterpartyRequest("가".repeat(101)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("등록 실패 - 같은 이름은 409와 에러 코드")
    void create_duplicateName() throws Exception {
        // given
        given(counterpartyService.create(1L, "소매 채널"))
                .willThrow(new ImsException(ErrorCode.DUPLICATE_COUNTERPARTY_NAME));

        // when & then
        mockMvc.perform(post("/api/v1/counterparties")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CounterpartyRequest("소매 채널"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_COUNTERPARTY_NAME"));
    }

    @Test
    @DisplayName("이름 수정 성공")
    void rename_success() throws Exception {
        // given
        given(counterpartyService.rename(1L, 11L, "온라인몰"))
                .willReturn(new CounterpartyResponse(11L, "온라인몰", false, null, null, null));

        // when & then
        mockMvc.perform(patch("/api/v1/counterparties/11")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CounterpartyRequest("온라인몰"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("온라인몰"));
    }

    @Test
    @DisplayName("이름 수정 실패 - 남의 줄은 404")
    void rename_notFound() throws Exception {
        // given
        given(counterpartyService.rename(eq(1L), eq(99L), any()))
                .willThrow(new ImsException(ErrorCode.COUNTERPARTY_NOT_FOUND));

        // when & then
        mockMvc.perform(patch("/api/v1/counterparties/99")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CounterpartyRequest("이름"))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("삭제 성공")
    void delete_success() throws Exception {
        // when & then
        mockMvc.perform(delete("/api/v1/counterparties/11").with(authentication(auth(1L))))
                .andExpect(status().isOk());
        then(counterpartyService).should().delete(1L, 11L);
    }

    @Test
    @DisplayName("삭제 실패 - 연결됨 상태는 409와 에러 코드")
    void delete_linked() throws Exception {
        // given
        willThrow(new ImsException(ErrorCode.COUNTERPARTY_LINKED)).given(counterpartyService).delete(1L, 10L);

        // when & then
        mockMvc.perform(delete("/api/v1/counterparties/10").with(authentication(auth(1L))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COUNTERPARTY_LINKED"));
    }

    @Test
    @DisplayName("연결 초대 성공 - 201과 초대 토큰")
    void inviteLink_success() throws Exception {
        // given
        given(counterpartyService.inviteLink(1L, 11L, "2000000001"))
                .willReturn(new InviteResponse(100L, "invite-token"));

        // when & then
        mockMvc.perform(post("/api/v1/counterparties/11/invite")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new InviteRequest("2000000001"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.partnershipId").value(100))
                .andExpect(jsonPath("$.data.inviteToken").value("invite-token"));
    }

    @Test
    @DisplayName("연결 초대 실패 - 빈 회사 코드는 400")
    void inviteLink_blankCode() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/counterparties/11/invite")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new InviteRequest(""))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("연결 초대 실패 - 다른 줄에 적힌 회사는 409와 에러 코드")
    void inviteLink_companyTaken() throws Exception {
        // given
        given(counterpartyService.inviteLink(1L, 11L, "2000000001"))
                .willThrow(new ImsException(ErrorCode.COUNTERPARTY_COMPANY_TAKEN));

        // when & then
        mockMvc.perform(post("/api/v1/counterparties/11/invite")
                        .with(authentication(auth(1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new InviteRequest("2000000001"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COUNTERPARTY_COMPANY_TAKEN"));
    }
}
