package com.cinema.modules.movie.service.interfaces;

import com.cinema.common.excel.SheetImportDefinition;
import com.cinema.modules.movie.enums.CatalogImportType;

public interface ICatalogImportDefinition extends SheetImportDefinition {

    CatalogImportType type();
}
