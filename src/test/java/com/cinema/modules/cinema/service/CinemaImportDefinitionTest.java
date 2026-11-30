package com.cinema.modules.cinema.service;

import com.cinema.common.excel.ImportRowStatus;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.modules.cinema.dto.request.CinemaRequest;
import com.cinema.modules.cinema.entity.Cinema;
import com.cinema.modules.cinema.entity.CinemaFacility;
import com.cinema.modules.cinema.enums.CinemaStatus;
import com.cinema.modules.cinema.repository.CinemaFacilityRepository;
import com.cinema.modules.cinema.repository.CinemaRepository;
import com.cinema.modules.cinema.service.interfaces.ICinemaAdminService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CinemaImportDefinitionTest {

    @Mock
    private CinemaRepository cinemaRepository;

    @Mock
    private CinemaFacilityRepository cinemaFacilityRepository;

    @Mock
    private ICinemaAdminService cinemaAdminService;

    private CinemaImportDefinition cinemaImportDefinition;

    @BeforeEach
    void setUp() {
        cinemaImportDefinition = new CinemaImportDefinition(
                cinemaRepository, cinemaFacilityRepository, cinemaAdminService,
                Validation.buildDefaultValidatorFactory().getValidator());
        CinemaFacility cinemaFacility = new CinemaFacility();
        cinemaFacility.setId(6L);
        cinemaFacility.setName("Bãi xe");
        Cinema cinema = new Cinema();
        cinema.setId(2L);
        cinema.setName("Rạp A");
        cinema.setCity("Hồ Chí Minh");
        cinema.setAddress("1 Lê Lợi");
        cinema.setPhone("19001234");
        cinema.setLatitude(new BigDecimal("10.7769000"));
        cinema.setLongitude(new BigDecimal("106.7009000"));
        cinema.setStatus(CinemaStatus.INACTIVE);
        cinema.setFacilities(Set.of(cinemaFacility));
        when(cinemaRepository.findAllByDeletedFalseOrderByNameAsc()).thenReturn(List.of(cinema));
        when(cinemaRepository.findWithFacilitiesByIdIn(List.of(2L))).thenReturn(List.of(cinema));
        when(cinemaFacilityRepository.findAllByDeletedOrderByNameAsc(false)).thenReturn(List.of(cinemaFacility));
    }

    private SheetImportRow row(String address) {
        return new SheetImportRow(2, List.of("rạp a", "Hồ Chí Minh", address, "", "", "", "", ""));
    }

    @Test
    void anExistingCinemaKeepsItsNameAndEveryBlankColumn() {
        SheetImportCheck unchangedSheetImportCheck =
                cinemaImportDefinition.check(1L, List.of(row("1 Lê Lợi"))).getFirst();
        SheetImportCheck changedSheetImportCheck =
                cinemaImportDefinition.check(1L, List.of(row("2 Hai Bà Trưng"))).getFirst();
        cinemaImportDefinition.update(1L, row("2 Hai Bà Trưng"));

        assertEquals(ImportRowStatus.DUPLICATE, unchangedSheetImportCheck.rowStatus());
        assertEquals(ImportRowStatus.UPDATABLE, changedSheetImportCheck.rowStatus());
        assertEquals(List.of("Thay đổi: Địa chỉ"), changedSheetImportCheck.errors());
        verify(cinemaAdminService).updateCinema(1L, 2L, new CinemaRequest(
                "Rạp A", "Hồ Chí Minh", "2 Hai Bà Trưng", "19001234", new BigDecimal("10.7769000"),
                new BigDecimal("106.7009000"), CinemaStatus.INACTIVE, List.of(6L)));
    }
}
