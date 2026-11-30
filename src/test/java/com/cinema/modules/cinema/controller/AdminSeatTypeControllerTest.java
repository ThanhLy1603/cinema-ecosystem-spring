package com.cinema.modules.cinema.controller;

import com.cinema.common.exception.GlobalExceptionHandler;
import com.cinema.modules.cinema.dto.request.SeatTypeSurchargeRequest;
import com.cinema.modules.cinema.service.interfaces.ISeatTypeAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdminSeatTypeControllerTest {

    @Mock
    private ISeatTypeAdminService seatTypeAdminService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminSeatTypeController(seatTypeAdminService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void controllerIsOpenToAdminOnly() {
        assertEquals(
                "hasAuthority('ROLE_ADMIN')",
                AdminSeatTypeController.class.getAnnotation(PreAuthorize.class).value());
    }

    @Test
    void updateSurchargeRejectsMissingAndNegativeAmounts() throws Exception {
        mockMvc.perform(put("/api/v1/admin/seat-types/2/surcharge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/admin/seat-types/2/surcharge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"defaultSurcharge\":-1}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(seatTypeAdminService);
    }

    @Test
    void updateSurchargePassesSeatTypeAndAmountToService() throws Exception {
        mockMvc.perform(put("/api/v1/admin/seat-types/2/surcharge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"defaultSurcharge\":20000}"))
                .andExpect(status().isOk());

        verify(seatTypeAdminService).updateSurcharge(2L, new SeatTypeSurchargeRequest(new BigDecimal("20000")));
    }
}
