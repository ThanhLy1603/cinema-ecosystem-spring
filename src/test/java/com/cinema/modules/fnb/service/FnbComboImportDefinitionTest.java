package com.cinema.modules.fnb.service;

import com.cinema.common.excel.ImportRowStatus;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.modules.fnb.dto.request.FnbComboItemRequest;
import com.cinema.modules.fnb.dto.request.FnbComboRequest;
import com.cinema.modules.fnb.entity.FnbCombo;
import com.cinema.modules.fnb.entity.FnbComboItem;
import com.cinema.modules.fnb.entity.FnbItem;
import com.cinema.modules.fnb.enums.FnbStatus;
import com.cinema.modules.fnb.repository.FnbComboRepository;
import com.cinema.modules.fnb.repository.FnbItemRepository;
import com.cinema.modules.fnb.service.interfaces.IFnbComboAdminService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FnbComboImportDefinitionTest {

    @Mock
    private FnbComboRepository fnbComboRepository;

    @Mock
    private FnbItemRepository fnbItemRepository;

    @Mock
    private IFnbComboAdminService fnbComboAdminService;

    private FnbComboImportDefinition fnbComboImportDefinition;

    @BeforeEach
    void setUp() {
        fnbComboImportDefinition = new FnbComboImportDefinition(
                fnbComboRepository, fnbItemRepository, fnbComboAdminService,
                Validation.buildDefaultValidatorFactory().getValidator());
        when(fnbItemRepository.findAllByDeletedFalseOrderByCategoryAscNameAscIdAsc())
                .thenReturn(List.of(item(1L, "Bắp lớn"), item(2L, "Coca x2 tầng")));
    }

    private FnbItem item(Long id, String name) {
        FnbItem fnbItem = new FnbItem();
        fnbItem.setId(id);
        fnbItem.setName(name);
        return fnbItem;
    }

    private SheetImportRow row(String lines) {
        return new SheetImportRow(2, List.of("Combo đôi", "119.000", lines, "", "", ""));
    }

    @Test
    void componentsReadQuantitiesAndDefaultToOne() {
        fnbComboImportDefinition.create(1L, row("bắp lớn; Coca x2 tầng X 3"));

        ArgumentCaptor<FnbComboRequest> fnbComboRequestCaptor = ArgumentCaptor.forClass(FnbComboRequest.class);
        verify(fnbComboAdminService).createCombo(fnbComboRequestCaptor.capture());
        assertEquals(
                List.of(new FnbComboItemRequest(1L, 1), new FnbComboItemRequest(2L, 3)),
                fnbComboRequestCaptor.getValue().items());
    }

    @Test
    void unknownAndRepeatedComponentsAreReported() {
        List<SheetImportCheck> sheetImportChecks =
                fnbComboImportDefinition.check(1L, List.of(row("Bắp lớn; Bắp lớn x2; Trà đào")));

        assertEquals(ImportRowStatus.ERROR, sheetImportChecks.getFirst().rowStatus());
        assertEquals(2, sheetImportChecks.getFirst().errors().size());
    }

    @Test
    void anExistingComboKeepsBlankColumnsAndReportsOnlyRealChanges() {
        FnbCombo fnbCombo = new FnbCombo();
        fnbCombo.setId(5L);
        fnbCombo.setName("Combo đôi");
        fnbCombo.setPrice(new BigDecimal("119000.00"));
        fnbCombo.setDescription("Mô tả cũ");
        fnbCombo.setImageUrl("https://cdn/combo.png");
        fnbCombo.setStatus(FnbStatus.UNAVAILABLE);
        fnbCombo.getFnbComboItems().add(new FnbComboItem(fnbCombo, item(1L, "Bắp lớn"), 1));
        when(fnbComboRepository.findAllByDeletedFalseOrderByNameAscIdAsc()).thenReturn(List.of(fnbCombo));
        when(fnbComboRepository.findWithItemsByIdIn(List.of(5L))).thenReturn(List.of(fnbCombo));

        SheetImportCheck unchangedSheetImportCheck =
                fnbComboImportDefinition.check(1L, List.of(row("Bắp lớn x1"))).getFirst();
        SheetImportCheck changedSheetImportCheck =
                fnbComboImportDefinition.check(1L, List.of(row("Bắp lớn x2"))).getFirst();
        fnbComboImportDefinition.update(1L, row("Bắp lớn x2"));

        assertEquals(ImportRowStatus.DUPLICATE, unchangedSheetImportCheck.rowStatus());
        assertEquals(ImportRowStatus.UPDATABLE, changedSheetImportCheck.rowStatus());
        assertEquals(List.of("Thay đổi: Thành phần"), changedSheetImportCheck.errors());
        verify(fnbComboAdminService).updateCombo(5L, new FnbComboRequest(
                "Combo đôi", "Mô tả cũ", new BigDecimal("119000"), "https://cdn/combo.png", FnbStatus.UNAVAILABLE,
                List.of(new FnbComboItemRequest(1L, 2))));
    }
}

