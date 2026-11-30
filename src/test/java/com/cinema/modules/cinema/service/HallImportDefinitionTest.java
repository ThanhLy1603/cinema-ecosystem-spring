package com.cinema.modules.cinema.service;

import com.cinema.common.excel.ImportRowStatus;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.modules.auth.service.interfaces.IBranchAccessService;
import com.cinema.modules.cinema.dto.request.HallRequest;
import com.cinema.modules.cinema.entity.Cinema;
import com.cinema.modules.cinema.entity.Hall;
import com.cinema.modules.cinema.enums.HallStatus;
import com.cinema.modules.cinema.enums.ScreenType;
import com.cinema.modules.cinema.repository.CinemaRepository;
import com.cinema.modules.cinema.repository.HallRepository;
import com.cinema.modules.cinema.service.interfaces.IHallService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HallImportDefinitionTest {

    @Mock
    private CinemaRepository cinemaRepository;

    @Mock
    private HallRepository hallRepository;

    @Mock
    private IHallService hallService;

    @Mock
    private IBranchAccessService branchAccessService;

    private HallImportDefinition hallImportDefinition;

    @BeforeEach
    void setUp() {
        hallImportDefinition = new HallImportDefinition(
                cinemaRepository, hallRepository, hallService, branchAccessService,
                Validation.buildDefaultValidatorFactory().getValidator());
        Cinema cinema = new Cinema();
        cinema.setId(1L);
        cinema.setName("Rạp A");
        when(cinemaRepository.findAllByDeletedFalseOrderByNameAsc()).thenReturn(List.of(cinema));
        when(branchAccessService.hasAccessToAllCinemas(4L)).thenReturn(true);
    }

    private SheetImportRow row(int rowNumber, String name, String screenType) {
        return new SheetImportRow(rowNumber, List.of("rạp a", name, screenType, ""));
    }

    @Test
    void hallsAreUniquePerCinemaAndCreatedWithTheScreenCode() {
        Hall hall = new Hall();
        hall.setCinemaId(1L);
        hall.setName("Phòng 1");
        when(hallRepository.findByCinemaIdInAndDeletedFalseOrderByNameAsc(List.of(1L))).thenReturn(List.of(hall));

        List<SheetImportCheck> sheetImportChecks = hallImportDefinition.check(
                4L, List.of(row(2, "phòng 1", "2D"), row(3, "Phòng 2", "imax"), row(4, "Phòng 3", "5D")));
        hallImportDefinition.create(4L, row(3, "Phòng 2", "imax"));

        assertEquals(ImportRowStatus.DUPLICATE, sheetImportChecks.get(0).rowStatus());
        assertEquals(ImportRowStatus.VALID, sheetImportChecks.get(1).rowStatus());
        assertEquals(ImportRowStatus.ERROR, sheetImportChecks.get(2).rowStatus());
        verify(hallService).createHall(4L, 1L, new HallRequest("Phòng 2", ScreenType.IMAX, HallStatus.ACTIVE));
    }
}
