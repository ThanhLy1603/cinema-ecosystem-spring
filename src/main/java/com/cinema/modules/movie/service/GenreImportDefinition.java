package com.cinema.modules.movie.service;

import com.cinema.common.excel.ExcelSheets;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportColumn;
import com.cinema.common.excel.SheetImportLayout;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.common.excel.SheetNameChecks;
import com.cinema.common.excel.SheetReferenceList;
import com.cinema.common.excel.SheetValues;
import com.cinema.modules.movie.dto.request.GenreRequest;
import com.cinema.modules.movie.entity.Genre;
import com.cinema.modules.movie.enums.CatalogImportType;
import com.cinema.modules.movie.repository.GenreRepository;
import com.cinema.modules.movie.service.interfaces.ICatalogImportDefinition;
import com.cinema.modules.movie.service.interfaces.IGenreAdminService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class GenreImportDefinition implements ICatalogImportDefinition {

    private static final SheetImportLayout LAYOUT = new SheetImportLayout(
            "Thể loại",
            List.of(new SheetImportColumn("Tên thể loại", true, 40)),
            List.of(
                    List.of(ExcelSheets.SAMPLE_PREFIX + " Cổ Trang"),
                    List.of(ExcelSheets.SAMPLE_PREFIX + " Tài Liệu")),
            List.of(),
            List.of(
                    "Mỗi dòng ở sheet Thể loại là một thể loại, tối đa 500 dòng mỗi lần.",
                    "Cột có dấu (*) màu đỏ là bắt buộc. Tên tối đa 100 ký tự.",
                    "Dòng có tên bắt đầu bằng [Mẫu] chỉ để tham khảo, hệ thống không tạo.",
                    "Tên trùng với thể loại đã có sẽ được bỏ qua, không phân biệt chữ hoa chữ thường.",
                    "Đường dẫn của thể loại được tự tạo từ tên."),
            "mau-nhap-the-loai.xlsx");

    private final GenreRepository genreRepository;
    private final IGenreAdminService genreAdminService;
    private final Validator validator;

    @Override
    public CatalogImportType type() {
        return CatalogImportType.GENRES;
    }

    @Override
    public SheetImportLayout layout(Long actorUserId) {
        return new SheetImportLayout(
                LAYOUT.sheetName(),
                LAYOUT.columns(),
                LAYOUT.sampleRows(),
                List.of(new SheetReferenceList("Thể loại đang có", existingNames())),
                LAYOUT.guideLines(),
                LAYOUT.templateFilename());
    }

    private List<String> existingNames() {
        return genreRepository.findAllByOrderByNameAsc().stream().map(Genre::getName).toList();
    }

    @Override
    public List<SheetImportCheck> check(Long actorUserId, List<SheetImportRow> sheetImportRows) {
        SheetNameChecks sheetNameChecks = new SheetNameChecks(existingNames(), "Đã có tên này trong hệ thống");
        return sheetImportRows.stream()
                .map(sheetImportRow -> sheetNameChecks.check(
                        sheetImportRow,
                        sheetImportRow.value(0),
                        sheetImportRow.value(0),
                        "",
                        SheetValues.violationMessages(validator, toGenreRequest(sheetImportRow))))
                .toList();
    }

    @Override
    public void create(Long actorUserId, SheetImportRow sheetImportRow) {
        genreAdminService.createGenre(toGenreRequest(sheetImportRow));
    }

    private static GenreRequest toGenreRequest(SheetImportRow sheetImportRow) {
        return new GenreRequest(sheetImportRow.value(0));
    }
}
