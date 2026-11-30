package com.cinema.common.excel;

import com.cinema.modules.cinema.controller.AdminCinemaImportController;
import com.cinema.modules.cinema.controller.AdminHallImportController;
import com.cinema.modules.fnb.controller.AdminFnbComboImportController;
import com.cinema.modules.fnb.controller.AdminFnbItemImportController;
import com.cinema.modules.promotion.controller.AdminPromotionImportController;
import com.cinema.modules.showtime.controller.AdminShowtimeImportController;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SheetImportControllerAuthorizationTest {

    private static final String ADMIN_ONLY = "hasAuthority('ROLE_ADMIN')";
    private static final String ADMIN_OR_MANAGER = "hasAnyAuthority('ROLE_ADMIN', 'ROLE_MANAGER')";

    @Test
    void eachImportFollowsThePermissionOfTheMatchingCreateAction() {
        Map<Class<?>, String> authorities = Map.of(
                AdminPromotionImportController.class, ADMIN_ONLY,
                AdminCinemaImportController.class, ADMIN_ONLY,
                AdminShowtimeImportController.class, ADMIN_OR_MANAGER,
                AdminHallImportController.class, ADMIN_OR_MANAGER,
                AdminFnbItemImportController.class, ADMIN_OR_MANAGER,
                AdminFnbComboImportController.class, ADMIN_OR_MANAGER);

        authorities.forEach((controller, authority) -> {
            assertEquals(authority, controller.getAnnotation(PreAuthorize.class).value(), controller.getSimpleName());
            assertEquals(true, controller.getAnnotation(RequestMapping.class).value()[0].endsWith("/import"));
        });
    }
}
