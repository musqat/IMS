package com.ims.counterparty.controller;

import com.ims.counterparty.dto.response.CounterpartyOptionResponse;
import com.ims.counterparty.service.CounterpartyService;
import com.ims.global.config.SecurityConfig;
import com.ims.global.exception.ErrorCode;
import com.ims.global.exception.ImsException;
import com.ims.global.security.JwtProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WarehouseCounterpartyController.class)
@Import(SecurityConfig.class)
class WarehouseCounterpartyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CounterpartyService counterpartyService;

    @MockitoBean
    private JwtProvider jwtProvider;

    private UsernamePasswordAuthenticationToken auth(Long id) {
        return new UsernamePasswordAuthenticationToken(id, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @Test
    @DisplayName("선택지 조회 성공 - ID와 이름만")
    void getOptions_success() throws Exception {
        // given
        given(counterpartyService.getOptions(2L, 5L)).willReturn(List.of(
                new CounterpartyOptionResponse(10L, "비전전자"), new CounterpartyOptionResponse(11L, "소매 채널")));

        // when & then
        mockMvc.perform(get("/api/v1/warehouses/5/counterparties").with(authentication(auth(2L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(10))
                .andExpect(jsonPath("$.data[0].name").value("비전전자"))
                .andExpect(jsonPath("$.data[0].linked").doesNotExist());
    }

    @Test
    @DisplayName("선택지 조회 실패 - 쓰기 권한 없음은 403")
    void getOptions_forbidden() throws Exception {
        // given
        given(counterpartyService.getOptions(3L, 5L)).willThrow(new ImsException(ErrorCode.WAREHOUSE_ACCESS_DENIED));

        // when & then
        mockMvc.perform(get("/api/v1/warehouses/5/counterparties").with(authentication(auth(3L))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("선택지 조회 실패 - 토큰 없음")
    void getOptions_unauthorized() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/warehouses/5/counterparties"))
                .andExpect(status().isUnauthorized());
    }
}
