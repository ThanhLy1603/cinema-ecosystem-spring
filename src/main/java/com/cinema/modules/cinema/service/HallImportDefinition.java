package com.cinema.modules.cinema.service;

import com.cinema.common.excel.ExcelSheets;
import com.cinema.common.excel.SheetChanges;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportColumn;
import com.cinema.common.excel.SheetImportDefinition;
import com.cinema.common.excel.SheetImportLayout;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.common.excel.SheetNameChecks;
import com.cinema.common.excel.SheetReferenceList;
import com.cinema.common.excel.SheetValues;
import com.cinema.common.exception.AppException;
import com.cinema.modules.auth.service.interfaces.IBranchAccessService;
import com.cinema.modules.cinema.dto.request.HallRequest;
import com.cinema.modules.cinema.entity.Cinema;
import com.cinema.modules.cinema.entity.Hall;
import com.cinema.modules.cinema.enums.HallStatus;
import com.cinema.modules.cinema.enums.ScreenType;
import com.cinema.modules.cinema.repository.CinemaRepository;
import com.cinema.modules.cinema.repository.HallRepository;
import com.cinema.modules.cinema.service.interfaces.IHallService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class HallImportDefinition implements SheetImportDefinition {

    private static final String SHEET_NAME = "Phòng chiếu";
    private static final String CINEMA_LIST = "Cụm rạp";
    private static final String SCREEN_LIST = "Loại phòng";
    private static final String STATUS_LIST = "Trạng thái";

    private final CinemaRepository cinemaRepository;
    private final HallRepository hallRepository;
    private final IHallService hallService;
    private final IBranchAccessService branchAccessService;
    private final Validator validator;

    @Override
    public SheetImportLayout layout(Long actorUserId) {
        List<Cinema> cinemas = accessibleCinemas(actorUserId);
        return new SheetImportLayout(
                SHEET_NAME,
                List.of(
                        new SheetImportColumn("Cụm rạp", true, 34, CINEMA_LIST),
                        new SheetImportColumn("Tên phòng", true, 22),
                        new SheetImportColumn("Loại phòng", true, 18, SCREEN_LIST),
                        new SheetImportColumn("Trạng thái", false, 18, STATUS_LIST)),
                List.of(
                        List.of(ExcelSheets.SAMPLE_PREFIX + " Tên cụm rạp", "Phòng 1", "2D", "Đang hoạt động"),
                        List.of(ExcelSheets.SAMPLE_PREFIX + " Tên cụm rạp", "Phòng 2", "IMAX", "Đang hoạt động")),
                List.of(
                        new SheetReferenceList(CINEMA_LIST, cinemas.stream().map(Cinema::getName).toList()),
                        new SheetReferenceList(SCREEN_LIST, List.copyOf(screenTypes().keySet())),
                        new SheetReferenceList(STATUS_LIST, List.copyOf(statuses().keySet()))),
                List.of(
                        "Mỗi dòng ở sheet Phòng chiếu là một phòng, tối đa 500 dòng mỗi lần.",
                        "Cụm rạp, Loại phòng và Trạng thái chọn trong danh sách xổ xuống.",
                        "Phòng mới chưa có ghế. Hãy tạo sơ đồ ghế trên giao diện trước khi bán vé.",
                        "Phòng đã có chỉ được cập nhật khi bạn đánh dấu ô cập nhật lúc nhập.",
                        "Khi cập nhật, ô để trống giữ nguyên giá trị cũ.",
                        "Tên chỉ dùng để nhận diện, muốn đổi tên hãy sửa trên trang.",
                        "Dòng bắt đầu bằng [Mẫu] chỉ để tham khảo."),
                "mau-nhap-phong-chieu.xlsx");
    }

    @Override
    public List<SheetImportCheck> check(Long actorUserId, List<SheetImportRow> sheetImportRows) {
        List<Cinema> cinemas = accessibleCinemas(actorUserId);
        List<Hall> halls = findHalls(cinemas);
        SheetNameChecks sheetNameChecks = new SheetNameChecks(
                halls.stream().map(hall -> hallKey(hall.getCinemaId(), hall.getName())).toList(),
                "Cụm rạp đã có phòng tên này");
        Map<String, Hall> existingHalls = existingHalls(halls);
        return sheetImportRows.stream()
                .map(sheetImportRow -> {
                    List<String> errors = new ArrayList<>();
                    Long cinemaId = findCinemaId(cinemas, sheetImportRow.value(0), errors);
                    HallRequest hallRequest = toHallRequest(sheetImportRow, errors);
                    if (errors.isEmpty()) {
                        errors.addAll(SheetValues.violationMessages(validator, hallRequest));
                    }
                    String key = hallKey(cinemaId, sheetImportRow.value(1));
                    String name = sheetImportRow.value(1);
                    String detail = sheetImportRow.value(0);
                    Hall hall = existingHalls.get(ExcelSheets.normalizeName(key));
                    if (hall == null || !errors.isEmpty()) {
                        return sheetNameChecks.check(sheetImportRow, key, name, detail, errors);
                    }
                    return sheetNameChecks.checkExisting(sheetImportRow, key, name, detail, errors,
                            changesOf(hall, mergeWithExisting(hall, sheetImportRow, hallRequest)));
                })
                .toList();
    }

    @Override
    public void create(Long actorUserId, SheetImportRow sheetImportRow) {
        List<String> errors = new ArrayList<>();
        Long cinemaId = findCinemaId(accessibleCinemas(actorUserId), sheetImportRow.value(0), errors);
        hallService.createHall(actorUserId, cinemaId, toHallRequest(sheetImportRow, errors));
    }

    @Override
    public void update(Long actorUserId, SheetImportRow sheetImportRow) {
        List<Cinema> cinemas = accessibleCinemas(actorUserId);
        List<String> errors = new ArrayList<>();
        Long cinemaId = findCinemaId(cinemas, sheetImportRow.value(0), errors);
        Hall hall = existingHalls(findHalls(cinemas))
                .get(ExcelSheets.normalizeName(hallKey(cinemaId, sheetImportRow.value(1))));
        if (hall == null) {
            throw new AppException("Không tìm thấy phòng chiếu", HttpStatus.NOT_FOUND, "HALL_NOT_FOUND");
        }
        hallService.updateHall(
                actorUserId,
                hall.getId(),
                mergeWithExisting(hall, sheetImportRow, toHallRequest(sheetImportRow, errors)));
    }

    private List<Hall> findHalls(List<Cinema> cinemas) {
        return hallRepository.findByCinemaIdInAndDeletedFalseOrderByNameAsc(
                cinemas.stream().map(Cinema::getId).toList());
    }

    private static Map<String, Hall> existingHalls(List<Hall> halls) {
        return SheetNameChecks.uniqueByName(halls, hall -> hallKey(hall.getCinemaId(), hall.getName()));
    }

    private static HallRequest mergeWithExisting(Hall hall, SheetImportRow sheetImportRow, HallRequest hallRequest) {
        return new HallRequest(
                hall.getName(),
                hallRequest.screenType(),
                sheetImportRow.value(3).isEmpty() ? hall.getStatus() : hallRequest.status());
    }

    private static SheetChanges changesOf(Hall hall, HallRequest hallRequest) {
        return new SheetChanges()
                .addValue("Loại phòng", hall.getScreenType(), hallRequest.screenType())
                .addValue("Trạng thái", hall.getStatus(), hallRequest.status());
    }

    private List<Cinema> accessibleCinemas(Long actorUserId) {
        List<Cinema> cinemas = cinemaRepository.findAllByDeletedFalseOrderByNameAsc();
        if (branchAccessService.hasAccessToAllCinemas(actorUserId)) {
            return cinemas;
        }
        Set<Long> accessibleCinemaIds = branchAccessService.getAccessibleCinemaIds(actorUserId);
        return cinemas.stream().filter(cinema -> accessibleCinemaIds.contains(cinema.getId())).toList();
    }

    private static Long findCinemaId(List<Cinema> cinemas, String name, List<String> errors) {
        List<Long> cinemaIds = cinemas.stream()
                .filter(cinema -> ExcelSheets.normalizeName(cinema.getName()).equals(ExcelSheets.normalizeName(name)))
                .map(Cinema::getId)
                .toList();
        if (cinemaIds.size() == 1) {
            return cinemaIds.getFirst();
        }
        errors.add(cinemaIds.isEmpty()
                ? "Không tìm thấy cụm rạp \"" + name + "\""
                : "Có nhiều cụm rạp cùng tên \"" + name + "\"");
        return null;
    }

    private HallRequest toHallRequest(SheetImportRow sheetImportRow, List<String> errors) {
        return new HallRequest(
                sheetImportRow.value(1),
                SheetValues.parseChoice(sheetImportRow.value(2), screenTypes(), "Loại phòng", errors),
                sheetImportRow.value(3).isEmpty()
                        ? HallStatus.ACTIVE
                        : SheetValues.parseChoice(sheetImportRow.value(3), statuses(), "Trạng thái", errors));
    }

    private static String hallKey(Long cinemaId, String hallName) {
        return cinemaId + "|" + hallName.strip();
    }

    private static Map<String, ScreenType> screenTypes() {
        Map<String, ScreenType> choices = new LinkedHashMap<>();
        Arrays.stream(ScreenType.values()).forEach(screenType -> choices.put(screenType.getCode(), screenType));
        return choices;
    }

    private static Map<String, HallStatus> statuses() {
        Map<String, HallStatus> choices = new LinkedHashMap<>();
        choices.put("Đang hoạt động", HallStatus.ACTIVE);
        choices.put("Bảo trì", HallStatus.MAINTENANCE);
        return choices;
    }
}
