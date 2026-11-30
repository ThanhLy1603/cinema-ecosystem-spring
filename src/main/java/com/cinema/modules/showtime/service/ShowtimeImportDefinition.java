package com.cinema.modules.showtime.service;

import com.cinema.common.excel.ExcelSheets;
import com.cinema.common.excel.SheetChanges;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportColumn;
import com.cinema.common.excel.SheetImportDefinition;
import com.cinema.common.excel.SheetImportLayout;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.common.excel.SheetReferenceList;
import com.cinema.common.excel.SheetValues;
import com.cinema.common.exception.AppException;
import com.cinema.common.util.BusinessZone;
import com.cinema.modules.auth.service.interfaces.IBranchAccessService;
import com.cinema.modules.cinema.dto.response.CinemaOptionResponse;
import com.cinema.modules.cinema.dto.response.HallInfoResponse;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.movie.dto.response.MovieInfoResponse;
import com.cinema.modules.showtime.dto.request.ShowtimeBulkCreateRequest;
import com.cinema.modules.showtime.dto.request.ShowtimeRequest;
import com.cinema.modules.showtime.dto.response.BulkShowtimeItemResponse;
import com.cinema.modules.showtime.dto.response.ShowtimeConflictResponse;
import com.cinema.modules.showtime.dto.response.ShowtimeResponse;
import com.cinema.modules.showtime.service.interfaces.IShowtimeAdminService;
import com.cinema.modules.showtime.service.interfaces.IShowtimeBulkService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class ShowtimeImportDefinition implements SheetImportDefinition {

    private static final int MAX_ROWS = 200;
    private static final String SHEET_NAME = "Suất chiếu";
    private static final String CINEMA_LIST = "Cụm rạp";
    private static final String MOVIE_LIST = "Phim";
    private static final String HALL_LIST = "Phòng theo rạp";
    private static final DateTimeFormatter DETAIL_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ICinemaQueryService cinemaQueryService;
    private final IBranchAccessService branchAccessService;
    private final IShowtimeAdminService showtimeAdminService;
    private final IShowtimeBulkService showtimeBulkService;
    private final Validator validator;

    private record Catalog(
            List<CinemaOptionResponse> cinemaOptionResponses,
            Map<Long, HallInfoResponse> hallInfoResponses,
            List<MovieInfoResponse> movieInfoResponses) {
    }

    @Override
    public SheetImportLayout layout(Long actorUserId) {
        Catalog catalog = loadCatalog(actorUserId);
        List<String> hallLabels = catalog.cinemaOptionResponses().stream()
                .flatMap(cinemaOptionResponse -> catalog.hallInfoResponses().values().stream()
                        .filter(hallInfoResponse -> hallInfoResponse.cinemaId().equals(cinemaOptionResponse.id()))
                        .map(hallInfoResponse -> cinemaOptionResponse.name() + " · " + hallInfoResponse.name())
                        .sorted())
                .toList();
        return new SheetImportLayout(
                SHEET_NAME,
                List.of(
                        new SheetImportColumn("Cụm rạp", true, 34, CINEMA_LIST),
                        new SheetImportColumn("Phòng chiếu", true, 18),
                        new SheetImportColumn("Phim", true, 40, MOVIE_LIST),
                        new SheetImportColumn("Ngày chiếu", true, 18),
                        new SheetImportColumn("Giờ bắt đầu", true, 16),
                        new SheetImportColumn("Giá vé gốc", true, 16)),
                List.of(
                        List.of(ExcelSheets.SAMPLE_PREFIX + " Tên cụm rạp", "Phòng 1", "Tên phim", "25/12/2026",
                                "09:00", "75000"),
                        List.of(ExcelSheets.SAMPLE_PREFIX + " Tên cụm rạp", "Phòng 1", "Tên phim", "25/12/2026",
                                "13:30", "90000")),
                List.of(
                        new SheetReferenceList(CINEMA_LIST,
                                catalog.cinemaOptionResponses().stream().map(CinemaOptionResponse::name).toList()),
                        new SheetReferenceList(MOVIE_LIST,
                                catalog.movieInfoResponses().stream().map(MovieInfoResponse::title).toList()),
                        new SheetReferenceList(HALL_LIST, hallLabels)),
                List.of(
                        "Mỗi dòng ở sheet Suất chiếu là một suất, tối đa 200 dòng mỗi lần.",
                        "Cụm rạp và Phim chọn trong danh sách xổ xuống.",
                        "Phòng chiếu ghi đúng tên phòng của rạp, xem sheet Phòng theo rạp.",
                        "Ngày chiếu dạng ngày/tháng/năm, giờ bắt đầu dạng giờ:phút theo 24 giờ.",
                        "Hai suất cùng phòng phải cách nhau ít nhất 15 phút dọn phòng.",
                        "Suất đã có chỉ được cập nhật giá vé gốc khi bạn đánh dấu ô cập nhật lúc nhập.",
                        "Suất đã có vé hoặc ghế đang giữ thì không đổi giá được.",
                        "Suất trùng giờ hoặc đã qua giờ được báo lỗi.",
                        "Dòng bắt đầu bằng [Mẫu] chỉ để tham khảo."),
                "mau-nhap-suat-chieu.xlsx");
    }

    @Override
    public List<SheetImportCheck> check(Long actorUserId, List<SheetImportRow> sheetImportRows) {
        Catalog catalog = loadCatalog(actorUserId);
        SheetImportCheck[] sheetImportChecks = new SheetImportCheck[sheetImportRows.size()];
        List<ShowtimeRequest> showtimeRequests = new ArrayList<>();
        List<Integer> requestRowIndexes = new ArrayList<>();
        for (int i = 0; i < sheetImportRows.size(); i++) {
            SheetImportRow sheetImportRow = sheetImportRows.get(i);
            List<String> errors = new ArrayList<>();
            ShowtimeRequest showtimeRequest = toShowtimeRequest(catalog, sheetImportRow, errors);
            if (errors.isEmpty()) {
                errors.addAll(SheetValues.violationMessages(validator, showtimeRequest));
            }
            if (errors.isEmpty()) {
                showtimeRequests.add(showtimeRequest);
                requestRowIndexes.add(i);
            } else {
                sheetImportChecks[i] = SheetImportCheck.error(
                        sheetImportRow.value(2), describe(sheetImportRow), errors);
            }
        }
        Map<Long, Integer> rowNumbersByShowtimeId = new HashMap<>();
        if (!showtimeRequests.isEmpty()) {
            List<BulkShowtimeItemResponse> bulkShowtimeItemResponses = showtimeBulkService
                    .createShowtimes(actorUserId, new ShowtimeBulkCreateRequest(showtimeRequests, true))
                    .items();
            for (int i = 0; i < bulkShowtimeItemResponses.size(); i++) {
                int rowIndex = requestRowIndexes.get(i);
                sheetImportChecks[rowIndex] = toCheck(
                        actorUserId,
                        sheetImportRows.get(rowIndex),
                        showtimeRequests.get(i),
                        bulkShowtimeItemResponses.get(i),
                        rowNumbersByShowtimeId);
            }
        }
        return Arrays.asList(sheetImportChecks);
    }

    @Override
    public void create(Long actorUserId, SheetImportRow sheetImportRow) {
        showtimeAdminService.createShowtime(
                actorUserId, toShowtimeRequest(loadCatalog(actorUserId), sheetImportRow, new ArrayList<>()));
    }

    @Override
    public void update(Long actorUserId, SheetImportRow sheetImportRow) {
        ShowtimeRequest showtimeRequest =
                toShowtimeRequest(loadCatalog(actorUserId), sheetImportRow, new ArrayList<>());
        Long showtimeId = showtimeBulkService
                .createShowtimes(actorUserId, new ShowtimeBulkCreateRequest(List.of(showtimeRequest), true))
                .items()
                .stream()
                .map(ShowtimeImportDefinition::findSameShowtimeId)
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow(() -> new AppException(
                        "Không tìm thấy suất chiếu", HttpStatus.NOT_FOUND, "SHOWTIME_NOT_FOUND"));
        showtimeAdminService.updateShowtime(actorUserId, showtimeId, showtimeRequest);
    }

    @Override
    public int maxRows() {
        return MAX_ROWS;
    }

    private SheetImportCheck toCheck(
            Long actorUserId,
            SheetImportRow sheetImportRow,
            ShowtimeRequest showtimeRequest,
            BulkShowtimeItemResponse bulkShowtimeItemResponse,
            Map<Long, Integer> rowNumbersByShowtimeId) {
        String name = sheetImportRow.value(2);
        String detail = describe(sheetImportRow);
        Optional<Long> sameShowtimeId = findSameShowtimeId(bulkShowtimeItemResponse);
        if (sameShowtimeId.isPresent()) {
            Integer firstRowNumber =
                    rowNumbersByShowtimeId.putIfAbsent(sameShowtimeId.get(), sheetImportRow.rowNumber());
            if (firstRowNumber != null) {
                return SheetImportCheck.duplicate(name, detail, "Trùng với dòng " + firstRowNumber);
            }
            return checkExistingShowtime(actorUserId, sameShowtimeId.get(), showtimeRequest, name, detail);
        }
        return bulkShowtimeItemResponse.reason() == null
                ? SheetImportCheck.valid(name, detail)
                : SheetImportCheck.error(name, detail, List.of(bulkShowtimeItemResponse.reason()));
    }

    private SheetImportCheck checkExistingShowtime(
            Long actorUserId, Long showtimeId, ShowtimeRequest showtimeRequest, String name, String detail) {
        ShowtimeResponse showtimeResponse = showtimeAdminService.getShowtime(actorUserId, showtimeId);
        SheetChanges sheetChanges = new SheetChanges()
                .addAmount("Giá vé gốc", showtimeResponse.basePrice(), showtimeRequest.basePrice());
        if (sheetChanges.isEmpty()) {
            return SheetImportCheck.duplicate(name, detail, "Suất chiếu này đã có");
        }
        return showtimeResponse.editable()
                ? SheetImportCheck.updatable(name, detail, sheetChanges.summary())
                : SheetImportCheck.duplicate(
                        name, detail, "Suất đã có vé, đang giữ ghế hoặc đã bắt đầu nên không đổi giá được");
    }

    private static Optional<Long> findSameShowtimeId(BulkShowtimeItemResponse bulkShowtimeItemResponse) {
        return bulkShowtimeItemResponse.conflicts().stream()
                .filter(showtimeConflictResponse ->
                        showtimeConflictResponse.movieId().equals(bulkShowtimeItemResponse.movieId())
                                && showtimeConflictResponse.startTime().equals(bulkShowtimeItemResponse.startTime()))
                .map(ShowtimeConflictResponse::showtimeId)
                .findFirst();
    }

    private ShowtimeRequest toShowtimeRequest(Catalog catalog, SheetImportRow sheetImportRow, List<String> errors) {
        Long cinemaId = findOnly(catalog.cinemaOptionResponses().stream()
                .filter(cinemaOptionResponse -> sameName(cinemaOptionResponse.name(), sheetImportRow.value(0)))
                .map(CinemaOptionResponse::id)
                .toList(), "cụm rạp", sheetImportRow.value(0), errors);
        Long hallId = cinemaId == null ? null : findOnly(catalog.hallInfoResponses().values().stream()
                .filter(hallInfoResponse -> hallInfoResponse.cinemaId().equals(cinemaId)
                        && sameName(hallInfoResponse.name(), sheetImportRow.value(1)))
                .map(HallInfoResponse::id)
                .toList(), "phòng chiếu", sheetImportRow.value(1), errors);
        Long movieId = findOnly(catalog.movieInfoResponses().stream()
                .filter(movieInfoResponse -> sameName(movieInfoResponse.title(), sheetImportRow.value(2)))
                .map(MovieInfoResponse::id)
                .toList(), "phim", sheetImportRow.value(2), errors);
        LocalDate showDate = SheetValues.parseDate(sheetImportRow.value(3), "Ngày chiếu", errors);
        LocalTime startTime = SheetValues.parseTime(sheetImportRow.value(4), "Giờ bắt đầu", errors);
        BigDecimal basePrice = SheetValues.parseAmount(sheetImportRow.value(5), "Giá vé gốc", errors);
        return new ShowtimeRequest(
                movieId,
                hallId,
                showDate == null || startTime == null ? null : BusinessZone.toInstant(showDate, startTime),
                basePrice);
    }

    private Catalog loadCatalog(Long actorUserId) {
        List<CinemaOptionResponse> cinemaOptionResponses = cinemaQueryService.findActiveCinemaOptions();
        if (!branchAccessService.hasAccessToAllCinemas(actorUserId)) {
            Set<Long> accessibleCinemaIds = branchAccessService.getAccessibleCinemaIds(actorUserId);
            cinemaOptionResponses = cinemaOptionResponses.stream()
                    .filter(cinemaOptionResponse -> accessibleCinemaIds.contains(cinemaOptionResponse.id()))
                    .toList();
        }
        Set<Long> hallIds = cinemaQueryService.findHallIdsByCinemaIds(
                cinemaOptionResponses.stream().map(CinemaOptionResponse::id).toList());
        Map<Long, HallInfoResponse> hallInfoResponses = new LinkedHashMap<>();
        cinemaQueryService.findHallInfos(hallIds).values().stream()
                .filter(hallInfoResponse -> !hallInfoResponse.deleted())
                .forEach(hallInfoResponse -> hallInfoResponses.put(hallInfoResponse.id(), hallInfoResponse));
        return new Catalog(
                cinemaOptionResponses, hallInfoResponses, showtimeAdminService.listSchedulableMovies());
    }

    private static boolean sameName(String name, String value) {
        return ExcelSheets.normalizeName(name).equals(ExcelSheets.normalizeName(value));
    }

    private static Long findOnly(List<Long> ids, String label, String value, List<String> errors) {
        if (ids.size() == 1) {
            return ids.getFirst();
        }
        if (value.isEmpty()) {
            errors.add("Thiếu " + label);
        } else {
            errors.add(ids.isEmpty()
                    ? "Không tìm thấy " + label + " \"" + value + "\""
                    : "Có nhiều " + label + " cùng tên \"" + value + "\"");
        }
        return null;
    }

    private static String describe(SheetImportRow sheetImportRow) {
        List<String> errors = new ArrayList<>();
        LocalDate showDate = SheetValues.parseDate(sheetImportRow.value(3), "ngày", errors);
        LocalTime startTime = SheetValues.parseTime(sheetImportRow.value(4), "giờ", errors);
        String moment = showDate == null || startTime == null
                ? sheetImportRow.value(3) + " " + sheetImportRow.value(4)
                : DETAIL_FORMAT.format(showDate.atTime(startTime));
        return sheetImportRow.value(0) + " · " + sheetImportRow.value(1) + " · " + moment;
    }
}
