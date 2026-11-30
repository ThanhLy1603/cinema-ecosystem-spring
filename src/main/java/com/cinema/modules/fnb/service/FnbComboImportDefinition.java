package com.cinema.modules.fnb.service;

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
import com.cinema.modules.fnb.dto.request.FnbComboItemRequest;
import com.cinema.modules.fnb.dto.request.FnbComboRequest;
import com.cinema.modules.fnb.entity.FnbCombo;
import com.cinema.modules.fnb.entity.FnbComboItem;
import com.cinema.modules.fnb.entity.FnbItem;
import com.cinema.modules.fnb.enums.FnbStatus;
import com.cinema.modules.fnb.repository.FnbComboRepository;
import com.cinema.modules.fnb.repository.FnbItemRepository;
import com.cinema.modules.fnb.service.interfaces.IFnbComboAdminService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class FnbComboImportDefinition implements SheetImportDefinition {

    private static final String SHEET_NAME = "Combo";
    private static final String STATUS_LIST = "Trạng thái";
    private static final Pattern LINE_WITH_QUANTITY = Pattern.compile("^(.+?)\\s+[xX×]\\s*(\\d{1,4})$");

    private final FnbComboRepository fnbComboRepository;
    private final FnbItemRepository fnbItemRepository;
    private final IFnbComboAdminService fnbComboAdminService;
    private final Validator validator;

    @Override
    public SheetImportLayout layout(Long actorUserId) {
        return new SheetImportLayout(
                SHEET_NAME,
                List.of(
                        new SheetImportColumn("Tên combo", true, 32),
                        new SheetImportColumn("Giá bán", true, 16),
                        new SheetImportColumn("Thành phần", true, 56),
                        new SheetImportColumn("Trạng thái", false, 16, STATUS_LIST),
                        new SheetImportColumn("Mô tả", false, 50),
                        new SheetImportColumn("Đường dẫn ảnh", false, 50)),
                List.of(
                        List.of(ExcelSheets.SAMPLE_PREFIX + " Combo đôi", "119000",
                                "Bắp rang bơ lớn x1; Nước ngọt vừa x2", "Còn hàng", "", "")),
                List.of(
                        new SheetReferenceList(STATUS_LIST, List.copyOf(statuses().keySet())),
                        new SheetReferenceList("Món đang có", new ArrayList<>(itemIdsByName().keySet())),
                        new SheetReferenceList("Combo đang có", existingNames())),
                List.of(
                        "Mỗi dòng ở sheet Combo là một combo, tối đa 500 dòng mỗi lần.",
                        "Thành phần ghi tên món đúng như sheet Món đang có, kèm số lượng dạng x2.",
                        "Nhiều món cách nhau bằng dấu chấm phẩy. Không ghi số lượng nghĩa là 1.",
                        "Món chưa có thì nhập ở trang Món lẻ trước rồi mới nhập combo.",
                        "Tên đã có chỉ được cập nhật khi bạn đánh dấu ô cập nhật lúc nhập.",
                        "Khi cập nhật, ô để trống giữ nguyên giá trị cũ.",
                        "Tên chỉ dùng để nhận diện, muốn đổi tên hãy sửa trên trang.",
                        "Dòng bắt đầu bằng [Mẫu] chỉ để tham khảo."),
                "mau-nhap-combo.xlsx");
    }

    @Override
    public List<SheetImportCheck> check(Long actorUserId, List<SheetImportRow> sheetImportRows) {
        SheetNameChecks sheetNameChecks = new SheetNameChecks(existingNames(), "Đã có combo tên này");
        Map<String, Long> itemIdsByName = itemIdsByName();
        Map<String, FnbCombo> existingCombos = existingCombos();
        return sheetImportRows.stream()
                .map(sheetImportRow -> {
                    List<String> errors = new ArrayList<>();
                    FnbComboRequest fnbComboRequest = toFnbComboRequest(sheetImportRow, itemIdsByName, errors);
                    String name = sheetImportRow.value(0);
                    FnbCombo fnbCombo = existingCombos.get(ExcelSheets.normalizeName(name));
                    FnbComboRequest checkedFnbComboRequest = fnbCombo == null
                            ? fnbComboRequest
                            : mergeWithExisting(fnbCombo, sheetImportRow, fnbComboRequest);
                    if (errors.isEmpty()) {
                        errors.addAll(SheetValues.violationMessages(validator, checkedFnbComboRequest));
                    }
                    String detail = sheetImportRow.value(2);
                    return fnbCombo == null
                            ? sheetNameChecks.check(sheetImportRow, name, name, detail, errors)
                            : sheetNameChecks.checkExisting(sheetImportRow, name, name, detail, errors,
                                    changesOf(fnbCombo, checkedFnbComboRequest));
                })
                .toList();
    }

    @Override
    public void update(Long actorUserId, SheetImportRow sheetImportRow) {
        FnbCombo fnbCombo = existingCombos().get(ExcelSheets.normalizeName(sheetImportRow.value(0)));
        if (fnbCombo == null) {
            throw new AppException("Không tìm thấy combo", HttpStatus.NOT_FOUND, "FNB_COMBO_NOT_FOUND");
        }
        FnbComboRequest fnbComboRequest = toFnbComboRequest(sheetImportRow, itemIdsByName(), new ArrayList<>());
        fnbComboAdminService.updateCombo(
                fnbCombo.getId(), mergeWithExisting(fnbCombo, sheetImportRow, fnbComboRequest));
    }

    private Map<String, FnbCombo> existingCombos() {
        List<Long> comboIds = fnbComboRepository.findAllByDeletedFalseOrderByNameAscIdAsc().stream()
                .map(FnbCombo::getId)
                .toList();
        return SheetNameChecks.uniqueByName(fnbComboRepository.findWithItemsByIdIn(comboIds), FnbCombo::getName);
    }

    private static FnbComboRequest mergeWithExisting(
            FnbCombo fnbCombo, SheetImportRow sheetImportRow, FnbComboRequest fnbComboRequest) {
        return new FnbComboRequest(
                fnbCombo.getName(),
                sheetImportRow.value(4).isEmpty() ? fnbCombo.getDescription() : fnbComboRequest.description(),
                fnbComboRequest.price(),
                sheetImportRow.value(5).isEmpty() ? fnbCombo.getImageUrl() : fnbComboRequest.imageUrl(),
                sheetImportRow.value(3).isEmpty() ? fnbCombo.getStatus() : fnbComboRequest.status(),
                fnbComboRequest.items());
    }

    private static SheetChanges changesOf(FnbCombo fnbCombo, FnbComboRequest fnbComboRequest) {
        Map<Long, Integer> existingQuantities = fnbCombo.getFnbComboItems().stream()
                .collect(Collectors.toMap(
                        fnbComboItem -> fnbComboItem.getFnbItem().getId(), FnbComboItem::getQuantity));
        Map<Long, Integer> requestedQuantities = fnbComboRequest.items().stream()
                .collect(Collectors.toMap(FnbComboItemRequest::itemId, FnbComboItemRequest::quantity));
        return new SheetChanges()
                .addAmount("Giá bán", fnbCombo.getPrice(), fnbComboRequest.price())
                .addValue("Thành phần", existingQuantities, requestedQuantities)
                .addValue("Trạng thái", fnbCombo.getStatus(), fnbComboRequest.status())
                .addText("Mô tả", fnbCombo.getDescription(), fnbComboRequest.description())
                .addText("Ảnh", fnbCombo.getImageUrl(), fnbComboRequest.imageUrl());
    }

    @Override
    public void create(Long actorUserId, SheetImportRow sheetImportRow) {
        fnbComboAdminService.createCombo(toFnbComboRequest(sheetImportRow, itemIdsByName(), new ArrayList<>()));
    }

    private FnbComboRequest toFnbComboRequest(
            SheetImportRow sheetImportRow, Map<String, Long> itemIdsByName, List<String> errors) {
        return new FnbComboRequest(
                sheetImportRow.value(0),
                sheetImportRow.value(4),
                SheetValues.parseAmount(sheetImportRow.value(1), "Giá bán", errors),
                sheetImportRow.value(5),
                sheetImportRow.value(3).isEmpty()
                        ? FnbStatus.AVAILABLE
                        : SheetValues.parseChoice(sheetImportRow.value(3), statuses(), "Trạng thái", errors),
                parseLines(sheetImportRow.value(2), itemIdsByName, errors));
    }

    private static List<FnbComboItemRequest> parseLines(
            String value, Map<String, Long> itemIdsByName, List<String> errors) {
        List<FnbComboItemRequest> fnbComboItemRequests = new ArrayList<>();
        Set<Long> seenItemIds = new LinkedHashSet<>();
        for (String line : SheetValues.splitList(value)) {
            Matcher matcher = LINE_WITH_QUANTITY.matcher(line);
            boolean hasQuantity = matcher.matches();
            String itemName = hasQuantity ? matcher.group(1) : line;
            int quantity = hasQuantity ? Integer.parseInt(matcher.group(2)) : 1;
            Long itemId = SheetValues.parseChoice(itemName, itemIdsByName, "Món", errors);
            if (itemId == null) {
                continue;
            }
            if (!seenItemIds.add(itemId)) {
                errors.add("Món \"" + itemName + "\" bị ghi hai lần");
                continue;
            }
            fnbComboItemRequests.add(new FnbComboItemRequest(itemId, quantity));
        }
        return fnbComboItemRequests;
    }

    private Map<String, Long> itemIdsByName() {
        Map<String, Long> itemIdsByName = new LinkedHashMap<>();
        for (FnbItem fnbItem : fnbItemRepository.findAllByDeletedFalseOrderByCategoryAscNameAscIdAsc()) {
            itemIdsByName.put(fnbItem.getName(), fnbItem.getId());
        }
        return itemIdsByName;
    }

    private List<String> existingNames() {
        return fnbComboRepository.findAllByDeletedFalseOrderByNameAscIdAsc().stream().map(FnbCombo::getName).toList();
    }

    private static Map<String, FnbStatus> statuses() {
        Map<String, FnbStatus> choices = new LinkedHashMap<>();
        choices.put("Còn hàng", FnbStatus.AVAILABLE);
        choices.put("Hết hàng", FnbStatus.UNAVAILABLE);
        return choices;
    }
}
