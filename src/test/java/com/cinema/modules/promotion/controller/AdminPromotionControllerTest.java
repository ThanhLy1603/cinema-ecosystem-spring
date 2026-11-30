package com.cinema.modules.promotion.controller;

import com.cinema.common.exception.GlobalExceptionHandler;
import com.cinema.modules.promotion.dto.request.PromotionRequest;
import com.cinema.modules.promotion.service.interfaces.IPromotionAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdminPromotionControllerTest {

    @Mock
    private IPromotionAdminService promotionAdminService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminPromotionController(promotionAdminService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void managersCanReadButOnlyAdminsCanWrite() {
        assertEquals(
                "hasAnyAuthority('ROLE_ADMIN', 'ROLE_MANAGER')",
                AdminPromotionController.class.getAnnotation(PreAuthorize.class).value());
        for (String methodName : new String[] {
                "createPromotion", "updatePromotion", "updateThumbnail", "activatePromotion", "deactivatePromotion"}) {
            Method method = Arrays.stream(AdminPromotionController.class.getDeclaredMethods())
                    .filter(declaredMethod -> declaredMethod.getName().equals(methodName))
                    .findFirst()
                    .orElseThrow();
            assertEquals("hasAuthority('ROLE_ADMIN')", method.getAnnotation(PreAuthorize.class).value());
        }
    }

    @Test
    void createValidatesRequiredFieldsAndCodeCharacters() throws Exception {
        mockMvc.perform(post("/api/v1/admin/promotions").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/admin/promotions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"có dấu\",\"title\":\"T\",\"discountType\":\"PERCENT\",\"discountValue\":10,"
                                + "\"applyScope\":\"ORDER\",\"startDate\":\"2026-01-01T00:00:00Z\",\"endDate\":\"2026-02-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(promotionAdminService);
    }
}
