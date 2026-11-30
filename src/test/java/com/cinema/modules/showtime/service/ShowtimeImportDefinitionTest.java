package com.cinema.modules.showtime.service;

import com.cinema.common.excel.ImportRowStatus;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.modules.auth.service.interfaces.IBranchAccessService;
import com.cinema.modules.cinema.dto.response.CinemaOptionResponse;
import com.cinema.modules.cinema.dto.response.HallInfoResponse;
import com.cinema.modules.cinema.enums.HallStatus;
import com.cinema.modules.cinema.enums.ScreenType;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.movie.dto.response.MovieInfoResponse;
import com.cinema.modules.movie.enums.AgeRating;
import com.cinema.modules.movie.enums.MovieStatus;
import com.cinema.modules.showtime.dto.request.ShowtimeBulkCreateRequest;
import com.cinema.modules.showtime.dto.request.ShowtimeRequest;
import com.cinema.modules.showtime.dto.response.BulkShowtimeItemResponse;
import com.cinema.modules.showtime.dto.response.BulkShowtimeResponse;
import com.cinema.modules.showtime.dto.response.ShowtimeConflictResponse;
import com.cinema.modules.showtime.dto.response.ShowtimeResponse;
import com.cinema.modules.showtime.enums.BulkItemStatus;
import com.cinema.modules.showtime.enums.ShowtimeConflictType;
import com.cinema.modules.showtime.enums.ShowtimeStatus;
import com.cinema.modules.showtime.service.interfaces.IShowtimeAdminService;
import com.cinema.modules.showtime.service.interfaces.IShowtimeBulkService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShowtimeImportDefinitionTest {

    private static final Long USER_ID = 4L;
    private static final Instant NINE = Instant.parse("2026-12-25T02:00:00Z");
    private static final Instant NOON = Instant.parse("2026-12-25T05:00:00Z");

    @Mock
    private ICinemaQueryService cinemaQueryService;

    @Mock
    private IBranchAccessService branchAccessService;

    @Mock
    private IShowtimeAdminService showtimeAdminService;

    @Mock
    private IShowtimeBulkService showtimeBulkService;

    private ShowtimeImportDefinition showtimeImportDefinition;

    @BeforeEach
    void setUp() {
        showtimeImportDefinition = new ShowtimeImportDefinition(
                cinemaQueryService, branchAccessService, showtimeAdminService, showtimeBulkService,
                Validation.buildDefaultValidatorFactory().getValidator());
        when(cinemaQueryService.findActiveCinemaOptions()).thenReturn(List.of(
                new CinemaOptionResponse(1L, "Rạp A", "HCM"), new CinemaOptionResponse(2L, "Rạp B", "HCM")));
        when(branchAccessService.getAccessibleCinemaIds(USER_ID)).thenReturn(Set.of(1L));
        when(cinemaQueryService.findHallIdsByCinemaIds(List.of(1L))).thenReturn(Set.of(10L));
        when(cinemaQueryService.findHallInfos(Set.of(10L))).thenReturn(Map.of(
                10L, new HallInfoResponse(10L, 1L, "Phòng 1", ScreenType.SCREEN_2D, HallStatus.ACTIVE, false)));
        when(showtimeAdminService.listSchedulableMovies()).thenReturn(List.of(new MovieInfoResponse(
                7L, "Mai", "mai", 120, AgeRating.P, null, MovieStatus.NOW_SHOWING, false)));
    }

    private SheetImportRow row(int rowNumber, String cinema, String time) {
        return new SheetImportRow(rowNumber, List.of(cinema, "phòng 1", "MAI", "25/12/2026", time, "75.000"));
    }

    private BulkShowtimeItemResponse item(Instant startTime, String reason, List<ShowtimeConflictResponse> conflicts) {
        return new BulkShowtimeItemResponse(
                10L, "Phòng 1", 7L, startTime, null,
                reason == null ? BulkItemStatus.READY : BulkItemStatus.CONFLICT, reason, conflicts, null);
    }

    @Test
    void namesBecomeIdsAndTheBulkPreviewDecidesEachRow() {
        ShowtimeConflictResponse sameShowtime = new ShowtimeConflictResponse(
                40L, 7L, "Mai", NOON, NOON.plusSeconds(7200), NOON.plusSeconds(8100), ShowtimeConflictType.OVERLAP);
        when(showtimeBulkService.createShowtimes(anyLong(), any())).thenReturn(new BulkShowtimeResponse(
                true, 2, 1, 1, 0,
                List.of(item(NINE, null, List.of()), item(NOON, "Trùng giờ", List.of(sameShowtime)))));
        when(showtimeAdminService.getShowtime(USER_ID, 40L)).thenReturn(showtimeResponse("75000", true));

        List<SheetImportCheck> sheetImportChecks = showtimeImportDefinition.check(USER_ID, List.of(
                row(2, "Rạp A", "9:00"), row(3, "Rạp B", "09:00"), row(4, "Rạp A", "12:00")));

        assertEquals(ImportRowStatus.VALID, sheetImportChecks.get(0).rowStatus());
        assertEquals(ImportRowStatus.ERROR, sheetImportChecks.get(1).rowStatus());
        assertEquals("Không tìm thấy cụm rạp \"Rạp B\"", sheetImportChecks.get(1).errors().getFirst());
        assertEquals(ImportRowStatus.DUPLICATE, sheetImportChecks.get(2).rowStatus());
        ArgumentCaptor<ShowtimeBulkCreateRequest> requestCaptor =
                ArgumentCaptor.forClass(ShowtimeBulkCreateRequest.class);
        verify(showtimeBulkService).createShowtimes(anyLong(), requestCaptor.capture());
        assertEquals(true, requestCaptor.getValue().dryRun());
        assertEquals(2, requestCaptor.getValue().items().size());
        assertEquals(10L, requestCaptor.getValue().items().getFirst().hallId());
        assertEquals(NINE, requestCaptor.getValue().items().getFirst().startTime());
    }

    @Test
    void anExistingShowtimeWithAnotherPriceIsUpdatableOnlyWhileItIsStillEditable() {
        ShowtimeConflictResponse sameShowtime = new ShowtimeConflictResponse(
                40L, 7L, "Mai", NOON, NOON.plusSeconds(7200), NOON.plusSeconds(8100), ShowtimeConflictType.OVERLAP);
        when(showtimeBulkService.createShowtimes(anyLong(), any())).thenReturn(new BulkShowtimeResponse(
                true, 1, 0, 1, 0, List.of(item(NOON, "Trùng giờ", List.of(sameShowtime)))));
        when(showtimeAdminService.getShowtime(USER_ID, 40L))
                .thenReturn(showtimeResponse("60000", true), showtimeResponse("60000", false),
                        showtimeResponse("75000.00", true));

        List<ImportRowStatus> importRowStatuses = IntStream.range(0, 3)
                .mapToObj(attempt -> showtimeImportDefinition
                        .check(USER_ID, List.of(row(2, "Rạp A", "12:00")))
                        .getFirst()
                        .rowStatus())
                .toList();
        showtimeImportDefinition.update(USER_ID, row(2, "Rạp A", "12:00"));

        assertEquals(
                List.of(ImportRowStatus.UPDATABLE, ImportRowStatus.DUPLICATE, ImportRowStatus.DUPLICATE),
                importRowStatuses);
        verify(showtimeAdminService)
                .updateShowtime(USER_ID, 40L, new ShowtimeRequest(7L, 10L, NOON, new BigDecimal("75000")));
    }

    private ShowtimeResponse showtimeResponse(String basePrice, boolean editable) {
        return new ShowtimeResponse(
                40L, 7L, "Mai", AgeRating.P, 120, 1L, 10L, "Phòng 1", ScreenType.SCREEN_2D, NOON,
                NOON.plusSeconds(7200), NOON.plusSeconds(8100), new BigDecimal(basePrice), ShowtimeStatus.ACTIVE,
                !editable, editable, editable);
    }
}

