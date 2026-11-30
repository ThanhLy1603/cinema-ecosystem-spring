package com.cinema.modules.movie.service.interfaces;

import com.cinema.common.excel.SheetImportReportResponse;
import com.cinema.modules.movie.enums.CatalogImportType;

import java.util.Collection;

public interface ICatalogImportService {

    byte[] buildTemplate(CatalogImportType catalogImportType);

    String templateFilename(CatalogImportType catalogImportType);

    SheetImportReportResponse previewImport(CatalogImportType catalogImportType, byte[] content);

    SheetImportReportResponse importRows(
            CatalogImportType catalogImportType, byte[] content, boolean updateExisting);

    byte[] exportRows(CatalogImportType catalogImportType, byte[] content, Collection<Integer> rowNumbers);
}
