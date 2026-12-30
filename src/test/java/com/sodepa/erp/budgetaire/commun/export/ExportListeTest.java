package com.sodepa.erp.budgetaire.commun.export;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;

import static com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire.versPageRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

@DisplayName("Export des listes : un classeur porte le budget entier, un PDF renvoie vers Excel (#278)")
class ExportListeTest {

    private static final Instant INSTANT = Instant.parse("2026-11-30T09:00:00Z");

    private final ExportListe export = new ExportListe(mock(CircuitReferentielBudgetaire.class), new ExportTableaux(),
            Clock.fixed(INSTANT, ZoneId.of("Africa/Douala")));

    private FichierExport exporter(int lignes, FormatExport format) {
        return export.exporter("lignes", "Lignes", format, List.of(
                Colonne.<Integer>texte("Code", 20, i -> "P01-A01-" + i), Colonne.<Integer>texte("Nature", 30, i -> "Vaccins")),
                List.of(), page(lignes));
    }

    private static Function<Pageable, PageRecord<Integer>> page(int total) {
        return p -> versPageRecord(new PageImpl<>(IntStream.range((int) p.getOffset(),
                (int) Math.min(p.getOffset() + p.getPageSize(), total)).boxed().toList(), p, total));
    }

    @Test
    @DisplayName("20 000 lignes : le classeur les porte toutes, en moins de 30 secondes")
    void budgetEntier() throws IOException {
        long debut = System.nanoTime();
        FichierExport fichier = exporter(20_000, FormatExport.XLSX);
        assertThat(Duration.ofNanos(System.nanoTime() - debut)).isLessThan(Duration.ofSeconds(30));

        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(fichier.contenu()))) {
            var feuille = classeur.getSheetAt(0);
            assertThat(feuille.getRow(feuille.getLastRowNum()).getCell(0).getStringCellValue())
                    .isEqualTo("P01-A01-19999");
        }
    }

    @Test
    @DisplayName("Trop long pour un PDF : le refus propose Excel ; au-delà de 25 000 lignes, un filtre")
    void limites() {
        assertThatThrownBy(() -> exporter(5_001, FormatExport.PDF)).isInstanceOf(RequeteInvalideException.class)
                .hasFieldOrPropertyWithValue("code", "EXPORT_TROP_GRAND").hasMessageContaining("exportez-la en Excel");
        assertThatThrownBy(() -> exporter(25_001, FormatExport.XLSX)).isInstanceOf(RequeteInvalideException.class)
                .hasMessageContaining("ajoutez un filtre");
    }
}
