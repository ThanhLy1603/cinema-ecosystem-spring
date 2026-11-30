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
import com.cinema.modules.cinema.dto.request.CinemaRequest;
import com.cinema.modules.cinema.entity.Cinema;
import com.cinema.modules.cinema.entity.CinemaFacility;
import com.cinema.modules.cinema.enums.CinemaStatus;
import com.cinema.modules.cinema.repository.CinemaFacilityRepository;
import com.cinema.modules.cinema.repository.CinemaRepository;
import com.cinema.modules.cinema.service.interfaces.ICinemaAdminService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CinemaImportDefinition implements SheetImportDefinition {

    private static final String SHEET_NAME = "Cụm rạp";
    private static final String STATUS_LIST = "Trạng thái";
    private static final String FACILITY_LIST = "Tiện ích";

    private final CinemaRepository cinemaRepository;
    private final CinemaFacilityRepository cinemaFacilityRepository;
    private final ICinemaAdminService cinemaAdminService;
    private final Validator validator;

    @Override
    public SheetImportLayout layout(Long actorUserId) {
        return new SheetImportLayout(
                SHEET_NAME,
                List.of(
                        new SheetImportColumn("Tên cụm rạp", true, 34),
                        new SheetImportColumn("Tỉnh thành", true, 22),
                        new SheetImportColumn("Địa chỉ", true, 50),
                        new SheetImportColumn("Hotline", false, 18),
                        new SheetImportColumn("Trạng thái", false, 18, STATUS_LIST),
                        new SheetImportColumn("Vĩ độ", false, 14),
                        new SheetImportColumn("Kinh độ", false, 14),
                        new SheetImportColumn("Tiện ích", false, 40)),
                List.of(
                        List.of(ExcelSheets.SAMPLE_PREFIX + " CinemaSphere Quận 1", "Hồ Chí Minh",
                                "1 Lê Lợi, Quận 1", "19001234", "Đang hoạt động", "10.7769", "106.7009", "")),
                List.of(
                        new SheetReferenceList(STATUS_LIST, List.copyOf(statuses().keySet())),
                        new SheetReferenceList(FACILITY_LIST, new ArrayList<>(facilityIdsByName().keySet())),
                        new SheetReferenceList("Cụm rạp đang có", existingNames())),
                List.of(
                        "Mỗi dòng ở sheet Cụm rạp là một cụm rạp, tối đa 500 dòng mỗi lần.",
                        "Trạng thái chọn trong danh sách xổ xuống. Để trống là Đang hoạt động.",
                        "Hotline từ 8 đến 15 chữ số. Vĩ độ và kinh độ nhập cả hai hoặc bỏ trống cả hai.",
                        "Tiện ích ghi đúng tên ở sheet Tiện ích, nhiều mục cách nhau bằng dấu chấm phẩy.",
                        "Phòng chiếu nhập ở tệp riêng. Sơ đồ ghế tạo trên giao diện.",
                        "Tên đã có chỉ được cập nhật khi bạn đánh dấu ô cập nhật lúc nhập.",
                        "Khi cập nhật, ô để trống giữ nguyên giá trị cũ.",
                        "Tên chỉ dùng để nhận diện, muốn đổi tên hãy sửa trên trang.",
                        "Dòng bắt đầu bằng [Mẫu] chỉ để tham khảo."),
                "mau-nhap-cum-rap.xlsx");
    }

    @Override
    public List<SheetImportCheck> check(Long actorUserId, List<SheetImportRow> sheetImportRows) {
        SheetNameChecks sheetNameChecks = new SheetNameChecks(existingNames(), "Đã có cụm rạp tên này");
        Map<String, Long> facilityIdsByName = facilityIdsByName();
        Map<String, Cinema> existingCinemas = existingCinemas();
        return sheetImportRows.stream()
                .map(sheetImportRow -> {
                    List<String> errors = new ArrayList<>();
                    CinemaRequest cinemaRequest = toCinemaRequest(sheetImportRow, facilityIdsByName, errors);
                    String name = sheetImportRow.value(0);
                    Cinema cinema = existingCinemas.get(ExcelSheets.normalizeName(name));
                    CinemaRequest checkedCinemaRequest = cinema == null
                            ? cinemaRequest
                            : mergeWithExisting(cinema, sheetImportRow, cinemaRequest);
                    if (errors.isEmpty()) {
                        errors.addAll(SheetValues.violationMessages(validator, checkedCinemaRequest));
                    }
                    if (errors.isEmpty()
                            && (checkedCinemaRequest.latitude() == null) != (checkedCinemaRequest.longitude() == null)) {
                        errors.add("Vĩ độ và kinh độ phải được nhập cùng nhau");
                    }
                    String detail = sheetImportRow.value(2);
                    return cinema == null
                            ? sheetNameChecks.check(sheetImportRow, name, name, detail, errors)
                            : sheetNameChecks.checkExisting(sheetImportRow, name, name, detail, errors,
                                    changesOf(cinema, checkedCinemaRequest));
                })
                .toList();
    }

    @Override
    public void update(Long actorUserId, SheetImportRow sheetImportRow) {
        Cinema cinema = existingCinemas().get(ExcelSheets.normalizeName(sheetImportRow.value(0)));
        if (cinema == null) {
            throw new AppException("Không tìm thấy cụm rạp", HttpStatus.NOT_FOUND, "CINEMA_NOT_FOUND");
        }
        CinemaRequest cinemaRequest = toCinemaRequest(sheetImportRow, facilityIdsByName(), new ArrayList<>());
        cinemaAdminService.updateCinema(
                actorUserId, cinema.getId(), mergeWithExisting(cinema, sheetImportRow, cinemaRequest));
    }

    @Override
    public void create(Long actorUserId, SheetImportRow sheetImportRow) {
        cinemaAdminService.createCinema(toCinemaRequest(sheetImportRow, facilityIdsByName(), new ArrayList<>()));
    }

    private Map<String, Cinema> existingCinemas() {
        List<Long> cinemaIds = cinemaRepository.findAllByDeletedFalseOrderByNameAsc().stream()
                .map(Cinema::getId)
                .toList();
        return SheetNameChecks.uniqueByName(cinemaRepository.findWithFacilitiesByIdIn(cinemaIds), Cinema::getName);
    }

    private static CinemaRequest mergeWithExisting(
            Cinema cinema, SheetImportRow sheetImportRow, CinemaRequest cinemaRequest) {
        return new CinemaRequest(
                cinema.getName(),
                cinemaRequest.city(),
                cinemaRequest.address(),
                sheetImportRow.value(3).isEmpty() ? cinema.getPhone() : cinemaRequest.phone(),
                sheetImportRow.value(5).isEmpty() ? cinema.getLatitude() : cinemaRequest.latitude(),
                sheetImportRow.value(6).isEmpty() ? cinema.getLongitude() : cinemaRequest.longitude(),
                sheetImportRow.value(4).isEmpty() ? cinema.getStatus() : cinemaRequest.status(),
                sheetImportRow.value(7).isEmpty() ? activeFacilityIds(cinema) : cinemaRequest.facilityIds());
    }

    private static List<Long> activeFacilityIds(Cinema cinema) {
        return cinema.getFacilities().stream()
                .filter(cinemaFacility -> !cinemaFacility.isDeleted())
                .map(CinemaFacility::getId)
                .sorted()
                .toList();
    }

    private static SheetChanges changesOf(Cinema cinema, CinemaRequest cinemaRequest) {
        return new SheetChanges()
                .addText("Tỉnh thành", cinema.getCity(), cinemaRequest.city())
                .addText("Địa chỉ", cinema.getAddress(), cinemaRequest.address())
                .addText("Hotline", cinema.getPhone(), cinemaRequest.phone())
                .addValue("Trạng thái", cinema.getStatus(), cinemaRequest.status())
                .addAmount("Vĩ độ", cinema.getLatitude(), cinemaRequest.latitude())
                .addAmount("Kinh độ", cinema.getLongitude(), cinemaRequest.longitude())
                .addValue("Tiện ích",
                        new HashSet<>(activeFacilityIds(cinema)),
                        new HashSet<>(cinemaRequest.facilityIds()));
    }

    private CinemaRequest toCinemaRequest(
            SheetImportRow sheetImportRow, Map<String, Long> facilityIdsByName, List<String> errors) {
        List<Long> facilityIds = new ArrayList<>();
        for (String facilityName : SheetValues.splitList(sheetImportRow.value(7))) {
            Long facilityId = SheetValues.parseChoice(facilityName, facilityIdsByName, "Tiện ích", errors);
            if (facilityId != null && !facilityIds.contains(facilityId)) {
                facilityIds.add(facilityId);
            }
        }
        return new CinemaRequest(
                sheetImportRow.value(0),
                sheetImportRow.value(1),
                sheetImportRow.value(2),
                sheetImportRow.value(3).isEmpty() ? null : sheetImportRow.value(3).replaceAll("[\\s.]", ""),
                SheetValues.parseDecimal(sheetImportRow.value(5), "Vĩ độ", errors),
                SheetValues.parseDecimal(sheetImportRow.value(6), "Kinh độ", errors),
                sheetImportRow.value(4).isEmpty()
                        ? CinemaStatus.ACTIVE
                        : SheetValues.parseChoice(sheetImportRow.value(4), statuses(), "Trạng thái", errors),
                facilityIds);
    }

    private Map<String, Long> facilityIdsByName() {
        Map<String, Long> facilityIdsByName = new LinkedHashMap<>();
        for (CinemaFacility cinemaFacility : cinemaFacilityRepository.findAllByDeletedOrderByNameAsc(false)) {
            facilityIdsByName.put(cinemaFacility.getName(), cinemaFacility.getId());
        }
        return facilityIdsByName;
    }

    private List<String> existingNames() {
        return cinemaRepository.findAllByDeletedFalseOrderByNameAsc().stream().map(Cinema::getName).toList();
    }

    private static Map<String, CinemaStatus> statuses() {
        Map<String, CinemaStatus> choices = new LinkedHashMap<>();
        choices.put("Đang hoạt động", CinemaStatus.ACTIVE);
        choices.put("Tạm ngưng", CinemaStatus.INACTIVE);
        return choices;
    }
}
