package com.cinema.modules.movie.service;

import com.cinema.common.excel.SheetImportReportResponse;
import com.cinema.common.excel.SheetImporter;
import com.cinema.modules.movie.enums.CatalogImportType;
import com.cinema.modules.movie.service.interfaces.ICatalogImportDefinition;
import com.cinema.modules.movie.service.interfaces.ICatalogImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CatalogImportService implements ICatalogImportService {

    private final SheetImporter sheetImporter;
    private final List<ICatalogImportDefinition> catalogImportDefinitions;

    @Override
    public byte[] buildTemplate(CatalogImportType catalogImportType) {
        return sheetImporter.buildTemplate(definitionOf(catalogImportType), null);
    }

    @Override
    public String templateFilename(CatalogImportType catalogImportType) {
        return sheetImporter.templateFilename(definitionOf(catalogImportType), null);
    }

    @Override
    public SheetImportReportResponse previewImport(CatalogImportType catalogImportType, byte[] content) {
        return sheetImporter.preview(definitionOf(catalogImportType), null, content);
    }

    @Override
    public SheetImportReportResponse importRows(
            CatalogImportType catalogImportType, byte[] content, boolean updateExisting) {
        return sheetImporter.importRows(definitionOf(catalogImportType), null, content, updateExisting);
    }

    @Override
    public byte[] exportRows(CatalogImportType catalogImportType, byte[] content, Collection<Integer> rowNumbers) {
        return sheetImporter.exportRows(definitionOf(catalogImportType), null, content, rowNumbers);
    }

    private ICatalogImportDefinition definitionOf(CatalogImportType catalogImportType) {
        return catalogImportDefinitions.stream()
                .filter(catalogImportDefinition -> catalogImportDefinition.type() == catalogImportType)
                .findFirst()
                .orElseThrow();
    }
}
