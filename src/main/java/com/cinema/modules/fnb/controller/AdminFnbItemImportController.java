package com.cinema.modules.fnb.controller;

import com.cinema.common.excel.ImportFiles;
import com.cinema.common.excel.SheetImportReportResponse;
import com.cinema.common.excel.SheetImporter;
import com.cinema.common.response.ApiResponse;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.fnb.service.FnbItemImportDefinition;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/fnb/items/import")
@PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_MANAGER')")
@RequiredArgsConstructor
public class AdminFnbItemImportController {

    private final SheetImporter sheetImporter;
    private final FnbItemImportDefinition fnbItemImportDefinition;

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate(@AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ImportFiles.toXlsxResponse(
                sheetImporter.buildTemplate(fnbItemImportDefinition, authenticatedUser.userId()),
                sheetImporter.templateFilename(fnbItemImportDefinition, authenticatedUser.userId()));
    }

    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<SheetImportReportResponse>> previewImport(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestPart("file") MultipartFile multipartFile) {
        return ResponseEntity.ok(ApiResponse.success(sheetImporter.preview(
                fnbItemImportDefinition, authenticatedUser.userId(), ImportFiles.readXlsx(multipartFile))));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<SheetImportReportResponse>> importRows(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestPart("file") MultipartFile multipartFile,
            @RequestParam(defaultValue = "false") boolean updateExisting) {
        SheetImportReportResponse sheetImportReportResponse = sheetImporter.importRows(
                fnbItemImportDefinition,
                authenticatedUser.userId(),
                ImportFiles.readXlsx(multipartFile),
                updateExisting);
        return ResponseEntity.ok(ApiResponse.success(
                "Đã tạo " + sheetImportReportResponse.createdRows() + " và cập nhật "
                        + sheetImportReportResponse.updatedRows() + " món",
                sheetImportReportResponse));
    }

    @PostMapping(path = "/rows", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<byte[]> exportRows(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestPart("file") MultipartFile multipartFile,
            @RequestParam List<Integer> rowNumbers) {
        return ImportFiles.toXlsxResponse(
                sheetImporter.exportRows(
                        fnbItemImportDefinition, authenticatedUser.userId(), ImportFiles.readXlsx(multipartFile), rowNumbers),
                "dong-can-sua.xlsx");
    }
}
