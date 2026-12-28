package com.sodepa.erp.budgetaire.reallocation.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.application.usecase.ExporterReallocationsUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ClasserReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.CompleterReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DemanderReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ExporterEtatInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ExporterTableauInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerReallocationsInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.PieceReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ClassementOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtatReallocationsOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneReallouableOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.AbandonnerReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ChercherLignesReallouablesUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ClasserReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.CompleterReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ConsulterEtatReallocationsUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ConsulterReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.DemanderReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ExporterEtatReallocationsUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ExporterTableauRectifieUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ListerReallocationsATraiterUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ListerReallocationsUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.TelechargerPieceReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.presentation.requests.DemanderReallocationRequest;
import com.sodepa.erp.budgetaire.reallocation.presentation.requests.TexteReallocationRequest;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Demandes de réallocation : présentation et consultation (US-BUD-301, 303, 307, 308). */
@RestController
@RequestMapping("/api/budget/reallocations")
@RequiredArgsConstructor
@Tag(name = "Budget — réallocations", description = "Demandes de réallocation de crédits, dossiers et état consolidé")
public class ReallocationRestController {

    private final DemanderReallocationUseCase demanderReallocationUseCase;
    private final CompleterReallocationUseCase completerReallocationUseCase;
    private final AbandonnerReallocationUseCase abandonnerReallocationUseCase;
    private final ChercherLignesReallouablesUseCase chercherLignesReallouablesUseCase;
    private final ClasserReallocationUseCase classerReallocationUseCase;
    private final ListerReallocationsUseCase listerReallocationsUseCase;
    private final ExporterReallocationsUseCase exporterReallocationsUseCase;
    private final ListerReallocationsATraiterUseCase listerReallocationsATraiterUseCase;
    private final ConsulterEtatReallocationsUseCase consulterEtatReallocationsUseCase;
    private final ExporterEtatReallocationsUseCase exporterEtatReallocationsUseCase;
    private final ConsulterReallocationUseCase consulterReallocationUseCase;
    private final TelechargerPieceReallocationUseCase telechargerPieceReallocationUseCase;
    private final ExporterTableauRectifieUseCase exporterTableauRectifieUseCase;

    /**
     * Formulaire multipart : la partie {@code demande} (JSON) et les {@code pieces}. 400
     * {@code DEMANDE_INCOMPLETE} avec les {@code champsManquants}.
     */
    @Operation(summary = "Demander une réallocation")
    @PreAuthorize("hasAuthority('DEMANDER_BUDGET_REALLOCATION')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ReallocationDetailOutput demander(@Valid @RequestPart("demande") DemanderReallocationRequest request,
                                             @RequestPart(value = "pieces", required = false) List<MultipartFile> pieces) {
        return demanderReallocationUseCase.execute(new DemanderReallocationInput(request.ligneSourceId(),
                request.ligneCibleId(), request.montant(), request.objet(), request.justification(), request.urgence(),
                request.impact(), request.risques(), pieces));
    }

    @Operation(summary = "Répondre à un complément demandé")
    @PreAuthorize("hasAuthority('DEMANDER_BUDGET_REALLOCATION')")
    @PostMapping(value = "/{id}/complement", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ReallocationDetailOutput completer(@PathVariable UUID id, @RequestParam String reponse,
                                              @RequestPart(value = "pieces", required = false) List<MultipartFile> pieces) {
        return completerReallocationUseCase.execute(new CompleterReallocationInput(id, reponse, pieces));
    }

    @Operation(summary = "Abandonner sa demande de réallocation")
    @PreAuthorize("hasAuthority('DEMANDER_BUDGET_REALLOCATION')")
    @PostMapping("/{id}/abandonner")
    public ReallocationDetailOutput abandonner(@PathVariable UUID id, @Valid @RequestBody TexteReallocationRequest request) {
        return abandonnerReallocationUseCase.execute(new TexteReallocationInput(id, request.texte()));
    }

    /** Toutes structures ; sans {@code disponible} hors du périmètre de l'appelant. */
    @Operation(summary = "Chercher une ligne à diminuer ou à renforcer")
    @PreAuthorize("hasAuthority('DEMANDER_BUDGET_REALLOCATION')")
    @GetMapping("/lignes")
    public List<LigneReallouableOutput> chercherLignes(@RequestParam(required = false) String recherche) {
        return chercherLignesReallouablesUseCase.execute(recherche);
    }

    @Operation(summary = "Connaître le niveau d'une demande avant de la soumettre")
    @PreAuthorize("hasAuthority('DEMANDER_BUDGET_REALLOCATION')")
    @GetMapping("/classement")
    public ClassementOutput classer(@RequestParam UUID ligneSourceId, @RequestParam UUID ligneCibleId,
                                    @RequestParam Long montant) {
        return classerReallocationUseCase.execute(new ClasserReallocationInput(ligneSourceId, ligneCibleId, montant));
    }

    @Operation(summary = "Lister les réallocations")
    @PreAuthorize("hasAuthority('GET_BUDGET_REALLOCATION_INFO')")
    @GetMapping
    public PageRecord<ReallocationOutput> lister(@RequestParam(required = false) UUID exerciceId,
                                                 @RequestParam(required = false) UUID structureId,
                                                 @RequestParam(required = false) Integer niveau,
                                                 @RequestParam(required = false) EtatReallocation etat,
                                                 @RequestParam(required = false) String texte, Pageable pageable) {
        return listerReallocationsUseCase.execute(new ListerReallocationsInput(exerciceId, structureId, niveau, etat,
                texte, pageable));
    }

    /** Toutes les lignes de la liste filtrée, sans pagination. */
    @Operation(summary = "Exporter les réallocations (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_REALLOCATION_INFO')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exporterReallocations(@RequestParam(required = false) UUID exerciceId,
                                                        @RequestParam(required = false) UUID structureId,
                                                        @RequestParam(required = false) Integer niveau,
                                                        @RequestParam(required = false) EtatReallocation etat,
                                                        @RequestParam(required = false) String texte,
                                                        @RequestParam(required = false) FormatExport format) {
        return exporterReallocationsUseCase.execute(new ExporterListeInput<>(new ListerReallocationsInput(exerciceId,
                structureId, niveau, etat, texte, Pageable.unpaged()), format)).enReponse();
    }

    @Operation(summary = "Lister les réallocations qui attendent un geste de l'utilisateur")
    @PreAuthorize("hasAuthority('GET_BUDGET_REALLOCATION_INFO')")
    @GetMapping("/a_traiter")
    public PageRecord<ReallocationOutput> aTraiter(Pageable pageable) {
        return listerReallocationsATraiterUseCase.execute(pageable);
    }

    @Operation(summary = "Consulter l'état consolidé des réallocations d'un budget")
    @PreAuthorize("hasAuthority('GET_BUDGET_REALLOCATION_INFO')")
    @GetMapping("/etat")
    public EtatReallocationsOutput etatConsolide(@RequestParam int annee) {
        return consulterEtatReallocationsUseCase.execute(annee);
    }

    @Operation(summary = "Exporter l'état consolidé des réallocations (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_REALLOCATION_INFO')")
    @GetMapping("/etat/export")
    public ResponseEntity<byte[]> exporterEtat(@RequestParam int annee,
                                               @RequestParam(required = false) FormatExport format) {
        return exporterEtatReallocationsUseCase.execute(new ExporterEtatInput(annee, format)).enReponse();
    }

    @Operation(summary = "Consulter le dossier d'une réallocation")
    @PreAuthorize("hasAuthority('GET_BUDGET_REALLOCATION_INFO')")
    @GetMapping("/{id}")
    public ReallocationDetailOutput consulter(@PathVariable UUID id) {
        return consulterReallocationUseCase.execute(id);
    }

    @Operation(summary = "Télécharger une pièce du dossier de réallocation")
    @PreAuthorize("hasAuthority('GET_BUDGET_REALLOCATION_INFO')")
    @GetMapping("/{id}/pieces/{pieceId}")
    public ResponseEntity<byte[]> telechargerPiece(@PathVariable UUID id, @PathVariable UUID pieceId) {
        return telechargerPieceReallocationUseCase.execute(new PieceReallocationInput(id, pieceId)).enReponse();
    }

    @Operation(summary = "Exporter le tableau budgétaire rectifié (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_REALLOCATION_INFO')")
    @GetMapping("/{id}/tableau/export")
    public ResponseEntity<byte[]> exporterTableau(@PathVariable UUID id,
                                                  @RequestParam(required = false) FormatExport format) {
        return exporterTableauRectifieUseCase.execute(new ExporterTableauInput(id, format)).enReponse();
    }
}
