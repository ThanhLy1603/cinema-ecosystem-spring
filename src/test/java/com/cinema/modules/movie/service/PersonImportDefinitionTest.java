package com.cinema.modules.movie.service;

import com.cinema.common.excel.ImportRowStatus;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.modules.movie.dto.request.PersonRequest;
import com.cinema.modules.movie.entity.Person;
import com.cinema.modules.movie.repository.PersonRepository;
import com.cinema.modules.movie.service.interfaces.IPersonAdminService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PersonImportDefinitionTest {

    @Mock
    private PersonRepository personRepository;

    @Mock
    private IPersonAdminService personAdminService;

    private PersonImportDefinition personImportDefinition;

    @BeforeEach
    void setUp() {
        personImportDefinition = new PersonImportDefinition(
                personRepository, personAdminService, Validation.buildDefaultValidatorFactory().getValidator());
        when(personRepository.findAll(any(Sort.class)))
                .thenReturn(List.of(person(1L, "Trấn Thành"), person(2L, "Hai Người"), person(3L, "Hai Người")));
    }

    private static Person person(Long id, String name) {
        Person person = new Person();
        person.setId(id);
        person.setName(name);
        person.setBio("Tiểu sử cũ");
        return person;
    }

    private static SheetImportRow row(int rowNumber, String name) {
        return new SheetImportRow(rowNumber, List.of(name, "https://cdn/avatar.jpg", ""));
    }

    @Test
    void addingAPhotoKeepsTheBiographyAndAmbiguousNamesAreNotUpdated() {
        List<SheetImportCheck> sheetImportChecks = personImportDefinition.check(
                null, List.of(row(2, "trấn thành"), row(3, "Hai Người"), row(4, "Trấn Thành")));
        personImportDefinition.update(null, row(2, "trấn thành"));

        assertEquals(ImportRowStatus.UPDATABLE, sheetImportChecks.get(0).rowStatus());
        assertEquals(List.of("Thay đổi: Ảnh đại diện"), sheetImportChecks.get(0).errors());
        assertEquals(ImportRowStatus.DUPLICATE, sheetImportChecks.get(1).rowStatus());
        assertEquals(List.of("Trùng với dòng 2"), sheetImportChecks.get(2).errors());
        verify(personAdminService)
                .updatePerson(1L, new PersonRequest("Trấn Thành", "https://cdn/avatar.jpg", "Tiểu sử cũ"));
    }
}
