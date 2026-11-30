package com.cinema.modules.movie.service;

import com.cinema.common.excel.ExcelSheets;
import com.cinema.common.excel.SheetChanges;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportColumn;
import com.cinema.common.excel.SheetImportLayout;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.common.excel.SheetNameChecks;
import com.cinema.common.excel.SheetReferenceList;
import com.cinema.common.excel.SheetValues;
import com.cinema.common.exception.AppException;
import com.cinema.modules.movie.dto.request.PersonRequest;
import com.cinema.modules.movie.entity.Person;
import com.cinema.modules.movie.enums.CatalogImportType;
import com.cinema.modules.movie.repository.PersonRepository;
import com.cinema.modules.movie.service.interfaces.ICatalogImportDefinition;
import com.cinema.modules.movie.service.interfaces.IPersonAdminService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PersonImportDefinition implements ICatalogImportDefinition {

    private static final SheetImportLayout LAYOUT = new SheetImportLayout(
            "Nghệ sĩ",
            List.of(
                    new SheetImportColumn("Tên nghệ sĩ", true, 36),
                    new SheetImportColumn("Ảnh đại diện", false, 50),
                    new SheetImportColumn("Tiểu sử", false, 70)),
            List.of(
                    List.of(
                            ExcelSheets.SAMPLE_PREFIX + " Trấn Thành",
                            "https://example.com/tran-thanh.jpg",
                            "Đạo diễn, diễn viên người Việt Nam."),
                    List.of(ExcelSheets.SAMPLE_PREFIX + " Phương Anh Đào", "", "")),
            List.of(),
            List.of(
                    "Mỗi dòng ở sheet Nghệ sĩ là một người, tối đa 500 dòng mỗi lần.",
                    "Cột có dấu (*) màu đỏ là bắt buộc. Tên tối đa 150 ký tự, tiểu sử tối đa 2000 ký tự.",
                    "Dòng có tên bắt đầu bằng [Mẫu] chỉ để tham khảo, hệ thống không tạo.",
                    "Ảnh đại diện có thể để trống. Nếu điền, đường dẫn bắt đầu bằng https://.",
                    "Tên đã có chỉ được cập nhật khi bạn đánh dấu ô cập nhật lúc nhập.",
                        "Khi cập nhật, ô để trống giữ nguyên giá trị cũ.",
                    "Tên chỉ dùng để nhận diện, muốn đổi tên hãy sửa trên trang.",
                    "Tên đang có nhiều nghệ sĩ thì không cập nhật được, hãy sửa trên trang.",
                    "Người trùng tên thật thì thêm bằng nút Thêm nghệ sĩ."),
            "mau-nhap-nghe-si.xlsx");

    private final PersonRepository personRepository;
    private final IPersonAdminService personAdminService;
    private final Validator validator;

    @Override
    public CatalogImportType type() {
        return CatalogImportType.PERSONS;
    }

    @Override
    public SheetImportLayout layout(Long actorUserId) {
        return new SheetImportLayout(
                LAYOUT.sheetName(),
                LAYOUT.columns(),
                LAYOUT.sampleRows(),
                List.of(new SheetReferenceList("Nghệ sĩ đang có", existingNames())),
                LAYOUT.guideLines(),
                LAYOUT.templateFilename());
    }

    private List<String> existingNames() {
        return personRepository.findAll(Sort.by("name", "id")).stream().map(Person::getName).toList();
    }

    @Override
    public List<SheetImportCheck> check(Long actorUserId, List<SheetImportRow> sheetImportRows) {
        SheetNameChecks sheetNameChecks = new SheetNameChecks(existingNames(), "Đã có tên này trong hệ thống");
        Map<String, Person> existingPersons = existingPersons();
        return sheetImportRows.stream()
                .map(sheetImportRow -> {
                    String name = sheetImportRow.value(0);
                    String detail = sheetImportRow.value(2);
                    Person person = existingPersons.get(ExcelSheets.normalizeName(name));
                    PersonRequest personRequest = person == null
                            ? toPersonRequest(sheetImportRow)
                            : mergeWithExisting(person, sheetImportRow);
                    List<String> errors = SheetValues.violationMessages(validator, personRequest);
                    return person == null
                            ? sheetNameChecks.check(sheetImportRow, name, name, detail, errors)
                            : sheetNameChecks.checkExisting(sheetImportRow, name, name, detail, errors,
                                    changesOf(person, personRequest));
                })
                .toList();
    }

    @Override
    public void update(Long actorUserId, SheetImportRow sheetImportRow) {
        Person person = existingPersons().get(ExcelSheets.normalizeName(sheetImportRow.value(0)));
        if (person == null) {
            throw new AppException("Không tìm thấy nghệ sĩ", HttpStatus.NOT_FOUND, "PERSON_NOT_FOUND");
        }
        personAdminService.updatePerson(person.getId(), mergeWithExisting(person, sheetImportRow));
    }

    private Map<String, Person> existingPersons() {
        return SheetNameChecks.uniqueByName(personRepository.findAll(Sort.by("name", "id")), Person::getName);
    }

    private static PersonRequest mergeWithExisting(Person person, SheetImportRow sheetImportRow) {
        return new PersonRequest(
                person.getName(),
                sheetImportRow.value(1).isEmpty() ? person.getAvatarUrl() : sheetImportRow.value(1),
                sheetImportRow.value(2).isEmpty() ? person.getBio() : sheetImportRow.value(2));
    }

    private static SheetChanges changesOf(Person person, PersonRequest personRequest) {
        return new SheetChanges()
                .addText("Ảnh đại diện", person.getAvatarUrl(), personRequest.avatarUrl())
                .addText("Tiểu sử", person.getBio(), personRequest.bio());
    }

    @Override
    public void create(Long actorUserId, SheetImportRow sheetImportRow) {
        personAdminService.createPerson(toPersonRequest(sheetImportRow));
    }

    private static PersonRequest toPersonRequest(SheetImportRow sheetImportRow) {
        return new PersonRequest(
                sheetImportRow.value(0), sheetImportRow.value(1), sheetImportRow.value(2));
    }
}
