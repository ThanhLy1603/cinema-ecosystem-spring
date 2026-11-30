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
import com.cinema.modules.fnb.dto.request.FnbItemRequest;
import com.cinema.modules.fnb.entity.FnbItem;
import com.cinema.modules.fnb.enums.FnbCategory;
import com.cinema.modules.fnb.enums.FnbStatus;
import com.cinema.modules.fnb.repository.FnbItemRepository;
import com.cinema.modules.fnb.service.interfaces.IFnbItemAdminService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class FnbItemImportDefinition implements SheetImportDefinition {

    private static final String SHEET_NAME = "Món";
    private static final String CATEGORY_LIST = "Nhóm món";
    private static final String STATUS_LIST = "Trạng thái";

    private final FnbItemRepository fnbItemRepository;
    private final IFnbItemAdminService fnbItemAdminService;
    private final Validator validator;

    @Override
    public SheetImportLayout layout(Long actorUserId) {
        return new SheetImportLayout(
                SHEET_NAME,
                List.of(
                        new SheetImportColumn("Tên món", true, 36),
                        new SheetImportColumn("Nhóm món", true, 18, CATEGORY_LIST),
                        new SheetImportColumn("Giá bán", true, 16),
                        new SheetImportColumn("Trạng thái", false, 16, STATUS_LIST),
                        new SheetImportColumn("Đường dẫn ảnh", false, 50)),
                List.of(
                        List.of(ExcelSheets.SAMPLE_PREFIX + " Bắp rang bơ lớn", "Bắp rang bơ", "65000", "Còn hàng", ""),
                        List.of(ExcelSheets.SAMPLE_PREFIX + " Nước ngọt vừa", "Đồ uống", "30000", "Còn hàng", "")),
                List.of(
                        new SheetReferenceList(CATEGORY_LIST, List.copyOf(categories().keySet())),
                        new SheetReferenceList(STATUS_LIST, List.copyOf(statuses().keySet())),
                        new SheetReferenceList("Món đang có", existingNames())),
                List.of(
                        "Mỗi dòng ở sheet Món là một món, tối đa 500 dòng mỗi lần.",
                        "Nhóm món và Trạng thái chọn trong danh sách xổ xuống. Trạng thái trống là Còn hàng.",
                        "Giá bán nhập số đồng. Đường dẫn ảnh phải bắt đầu bằng https://.",
                        "Tên đã có chỉ được cập nhật khi bạn đánh dấu ô cập nhật lúc nhập.",
                        "Khi cập nhật, ô để trống giữ nguyên giá trị cũ.",
                        "Tên chỉ dùng để nhận diện, muốn đổi tên hãy sửa trên trang.",
                        "Dòng bắt đầu bằng [Mẫu] chỉ để tham khảo."),
                "mau-nhap-mon.xlsx");
    }

    @Override
    public List<SheetImportCheck> check(Long actorUserId, List<SheetImportRow> sheetImportRows) {
        SheetNameChecks sheetNameChecks = new SheetNameChecks(existingNames(), "Đã có món tên này");
        Map<String, FnbItem> existingItems = existingItems();
        return sheetImportRows.stream()
                .map(sheetImportRow -> {
                    List<String> errors = new ArrayList<>();
                    FnbItemRequest fnbItemRequest = toFnbItemRequest(sheetImportRow, errors);
                    String name = sheetImportRow.value(0);
                    FnbItem fnbItem = existingItems.get(ExcelSheets.normalizeName(name));
                    FnbItemRequest checkedFnbItemRequest = fnbItem == null
                            ? fnbItemRequest
                            : mergeWithExisting(fnbItem, sheetImportRow, fnbItemRequest);
                    if (errors.isEmpty()) {
                        errors.addAll(SheetValues.violationMessages(validator, checkedFnbItemRequest));
                    }
                    String detail = sheetImportRow.value(1);
                    return fnbItem == null
                            ? sheetNameChecks.check(sheetImportRow, name, name, detail, errors)
                            : sheetNameChecks.checkExisting(sheetImportRow, name, name, detail, errors,
                                    changesOf(fnbItem, checkedFnbItemRequest));
                })
                .toList();
    }

    @Override
    public void update(Long actorUserId, SheetImportRow sheetImportRow) {
        FnbItem fnbItem = existingItems().get(ExcelSheets.normalizeName(sheetImportRow.value(0)));
        if (fnbItem == null) {
            throw new AppException("Không tìm thấy món", HttpStatus.NOT_FOUND, "FNB_ITEM_NOT_FOUND");
        }
        FnbItemRequest fnbItemRequest = toFnbItemRequest(sheetImportRow, new ArrayList<>());
        fnbItemAdminService.updateItem(
                fnbItem.getId(), mergeWithExisting(fnbItem, sheetImportRow, fnbItemRequest));
    }

    @Override
    public void create(Long actorUserId, SheetImportRow sheetImportRow) {
        fnbItemAdminService.createItem(toFnbItemRequest(sheetImportRow, new ArrayList<>()));
    }

    private FnbItemRequest toFnbItemRequest(SheetImportRow sheetImportRow, List<String> errors) {
        return new FnbItemRequest(
                sheetImportRow.value(0),
                SheetValues.parseChoice(sheetImportRow.value(1), categories(), "Nhóm món", errors),
                SheetValues.parseAmount(sheetImportRow.value(2), "Giá bán", errors),
                sheetImportRow.value(4),
                sheetImportRow.value(3).isEmpty()
                        ? FnbStatus.AVAILABLE
                        : SheetValues.parseChoice(sheetImportRow.value(3), statuses(), "Trạng thái", errors));
    }

    private Map<String, FnbItem> existingItems() {
        return SheetNameChecks.uniqueByName(
                fnbItemRepository.findAllByDeletedFalseOrderByCategoryAscNameAscIdAsc(), FnbItem::getName);
    }

    private static FnbItemRequest mergeWithExisting(
            FnbItem fnbItem, SheetImportRow sheetImportRow, FnbItemRequest fnbItemRequest) {
        return new FnbItemRequest(
                fnbItem.getName(),
                fnbItemRequest.category(),
                fnbItemRequest.price(),
                sheetImportRow.value(4).isEmpty() ? fnbItem.getImageUrl() : fnbItemRequest.imageUrl(),
                sheetImportRow.value(3).isEmpty() ? fnbItem.getStatus() : fnbItemRequest.status());
    }

    private static SheetChanges changesOf(FnbItem fnbItem, FnbItemRequest fnbItemRequest) {
        return new SheetChanges()
                .addValue("Nhóm món", fnbItem.getCategory(), fnbItemRequest.category())
                .addAmount("Giá bán", fnbItem.getPrice(), fnbItemRequest.price())
                .addValue("Trạng thái", fnbItem.getStatus(), fnbItemRequest.status())
                .addText("Ảnh", fnbItem.getImageUrl(), fnbItemRequest.imageUrl());
    }

    private List<String> existingNames() {
        return fnbItemRepository.findAllByDeletedFalseOrderByCategoryAscNameAscIdAsc().stream()
                .map(FnbItem::getName)
                .toList();
    }

    private static Map<String, FnbCategory> categories() {
        Map<String, FnbCategory> choices = new LinkedHashMap<>();
        choices.put("Bắp rang bơ", FnbCategory.POPCORN);
        choices.put("Đồ uống", FnbCategory.DRINK);
        choices.put("Đồ ăn nhẹ", FnbCategory.SNACK);
        return choices;
    }

    private static Map<String, FnbStatus> statuses() {
        Map<String, FnbStatus> choices = new LinkedHashMap<>();
        choices.put("Còn hàng", FnbStatus.AVAILABLE);
        choices.put("Hết hàng", FnbStatus.UNAVAILABLE);
        return choices;
    }
}
