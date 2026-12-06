package com.sodepa.erp.budgetaire.commun.export;

/** Formats d'export des données budgétaires (US-BUD-114, puis les états). */
public enum FormatExport {
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
    PDF("application/pdf", "pdf");

    private final String typeMime;
    private final String extension;

    FormatExport(String typeMime, String extension) {
        this.typeMime = typeMime;
        this.extension = extension;
    }

    public String typeMime() {
        return typeMime;
    }

    public String extension() {
        return extension;
    }
}
