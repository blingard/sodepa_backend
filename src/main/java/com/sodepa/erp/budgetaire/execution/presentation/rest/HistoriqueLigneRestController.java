package com.sodepa.erp.budgetaire.execution.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.execution.application.inputs.ExporterHistoriqueInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.HistoriqueLigneInput;
import com.sodepa.erp.budgetaire.execution.application.outputs.MouvementLigneOutput;
import com.sodepa.erp.budgetaire.execution.application.usecase.ConsulterHistoriqueLigneUseCase;
import com.sodepa.erp.budgetaire.execution.application.usecase.ExporterHistoriqueLigneUseCase;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Historique des mouvements d'une ligne budgétaire et son export
 * (US-BUD-114, F-BUD-029).
 *
 * <p>Les routes vivent sous {@code /api/budget/lignes} parce que l'historique
 * appartient à la fiche de la ligne ; le code, lui, est dans {@code execution/},
 * qui tient le journal. Aucune logique ici : tout est dans
 * {@code HistoriqueLigneAdapter}.</p>
 */
@RestController
@RequestMapping("/api/budget/lignes")
@RequiredArgsConstructor
@Tag(name = "Budget — lignes budgétaires", description = "Lignes d'un exercice et leurs montants")
public class HistoriqueLigneRestController {

    private final ConsulterHistoriqueLigneUseCase consulterHistoriqueLigneUseCase;
    private final ExporterHistoriqueLigneUseCase exporterHistoriqueLigneUseCase;

    /** Mouvements de la ligne, du plus récent au plus ancien, avec leur pièce et le disponible après chacun. */
    @Operation(summary = "Historique des mouvements d'une ligne budgétaire")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping("/{id}/mouvements")
    public PageRecord<MouvementLigneOutput> historique(@PathVariable UUID id,
                                                       @PageableDefault(size = 20) Pageable pageable) {
        return consulterHistoriqueLigneUseCase.execute(new HistoriqueLigneInput(id, pageable));
    }

    /** Tout l'historique de la ligne en un fichier Excel ou PDF, en pièce jointe. */
    @Operation(summary = "Exporter l'historique d'une ligne budgétaire (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping("/{id}/mouvements/export")
    public ResponseEntity<byte[]> exporterHistorique(@PathVariable UUID id,
                                                     @RequestParam(required = false) FormatExport format) {
        FichierExport fichier = exporterHistoriqueLigneUseCase.execute(new ExporterHistoriqueInput(id, format));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(fichier.typeMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(fichier.nomFichier(), StandardCharsets.UTF_8).build().toString())
                .body(fichier.contenu());
    }
}
