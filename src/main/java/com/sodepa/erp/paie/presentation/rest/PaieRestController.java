package com.sodepa.erp.paie.presentation.rest;

import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.paie.application.PaieService;
import com.sodepa.erp.paie.presentation.requests.AjouterVariablePaieRequest;
import com.sodepa.erp.paie.presentation.requests.CreerPeriodePaieRequest;
import com.sodepa.erp.paie.presentation.responses.BulletinPaieResponse;
import com.sodepa.erp.paie.presentation.responses.DipeDeclarationResponse;
import com.sodepa.erp.paie.presentation.responses.PeriodePaieChoixResponse;
import com.sodepa.erp.paie.presentation.responses.PeriodePaieResponse;
import com.sodepa.erp.share.RejectOrValidateSubmitRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST exposant les points de terminaison pour `PaieRestController`.
 * Permet la gestion sécurisée des opérations de l'ERP SODEPA.
 */
@RestController
@RequestMapping({"/api/paie", "/api/v1/paie"})
@RequiredArgsConstructor
@Tag(name = "Solde, Salaires & Déclarations Cameroun (CNPS / DIPE)", description = "Calcul de la paie mensuelle, cotisations sociales, IRPP/CAC et liasse DIPE")
public class PaieRestController {

    private final PaieService paieService;

    @GetMapping("/periodes")
    @PreAuthorize("hasAuthority('VIEW_PAIE')")
    @Operation(summary = "Lister les périodes de paie mensuelles SODEPA")
    public ResponseEntity<List<PeriodePaieResponse>> listerPeriodes() {
        return ResponseEntity.ok(paieService.listerPeriodes());
    }

    @PostMapping("/periodes")
    @PreAuthorize("hasAuthority('CREATE_PERIODE_PAIE')")
    @Operation(summary = "Ouvrir une nouvelle période de paie mensuelle")
    public ResponseEntity<PeriodePaieResponse> creerPeriode(@Valid @RequestBody CreerPeriodePaieRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(paieService.creerPeriode(request));
    }

    /** Périodes existantes, sans montant, pour qui ouvre une période. */
    @GetMapping("/periodes/choix/ouverture")
    @PreAuthorize("hasAuthority('CREATE_PERIODE_PAIE')")
    @Operation(summary = "Voir les périodes existantes avant d'en ouvrir une (sans montant)")
    public ResponseEntity<List<PeriodePaieChoixResponse>> periodesPourOuverture() {
        return ResponseEntity.ok(paieService.periodesPourOuverture());
    }

    /** Périodes, sans montant, pour qui saisit une variable. */
    @GetMapping("/periodes/choix/variable")
    @PreAuthorize("hasAuthority('CREATE_VARIABLE_PAIE')")
    @Operation(summary = "Choisir la période où saisir une variable (sans montant)")
    public ResponseEntity<List<PeriodePaieChoixResponse>> periodesPourVariable() {
        return ResponseEntity.ok(paieService.periodesPourVariable());
    }

    /**
     * Employés à choisir pour une variable de paie : en fonction ou en essai,
     * identité seule ({@code id, matricule, nom, prenom}), au plus 50, filtrés
     * par matricule, nom ou prénom. Évite d'exiger {@code LIST_EMPLOYE}.
     */
    @GetMapping("/employes-saisissables")
    @PreAuthorize("hasAuthority('CREATE_VARIABLE_PAIE')")
    @Operation(summary = "Employés actifs à choisir pour saisir une variable de paie (au plus 50)")
    public List<com.sodepa.erp.paie.presentation.responses.EmployeSaisissableResponse> employesSaisissables(
            @RequestParam(required = false) String recherche) {
        return paieService.employesSaisissables(recherche);
    }

    @PutMapping("/periodes/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_PERIODE_PAIE')")
    @Operation(summary = "Valider ou rejeter l'ouverture d'une période de paie (Maker-Checker)")
    public ResponseEntity<Void> validateOrRejectPeriodePaie(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        paieService.validateOrRejectPeriodePaie(input);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/periodes/{id}")
    @PreAuthorize("hasAuthority('VIEW_PAIE')")
    @Operation(summary = "Consulter le récapitulatif d'une période de paie")
    public ResponseEntity<PeriodePaieResponse> getPeriodeById(@PathVariable UUID id) {
        return ResponseEntity.ok(paieService.getPeriodeById(id));
    }

    /** Contrôle une ouverture de période sans rien écrire : même mois déjà ouvert ou en attente (doublon certain). */
    @PostMapping("/periodes/verifier-creation")
    @PreAuthorize("hasAuthority('CREATE_PERIODE_PAIE')")
    @io.swagger.v3.oas.annotations.Operation(summary = "Vérifier une ouverture de période de paie, sans rien écrire")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationPeriode(
            @RequestBody CreerPeriodePaieRequest request) {
        return paieService.verifierCreationPeriode(request);
    }

    /**
     * Contrôle une variable de paie sans rien écrire : période ouverte, employé
     * connu, même rubrique déjà saisie pour l'employé (doublon probable, à
     * maintenir par {@code motifDoublon}).
     */
    @PostMapping("/periodes/{id}/variables/verifier-creation")
    @PreAuthorize("hasAuthority('CREATE_VARIABLE_PAIE')")
    @io.swagger.v3.oas.annotations.Operation(summary = "Vérifier une variable de paie, sans rien écrire")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationVariable(
            @PathVariable UUID id, @RequestBody AjouterVariablePaieRequest request) {
        return paieService.verifierCreationVariable(id, request);
    }

    @PostMapping("/periodes/{id}/variables")
    @PreAuthorize("hasAuthority('CREATE_VARIABLE_PAIE')")
    @Operation(summary = "Saisir une variable de paie mensuelle pour un employé (prime, acompte, heures supplémentaires)")
    public ResponseEntity<Void> ajouterVariable(
            @PathVariable UUID id,
            @Valid @RequestBody AjouterVariablePaieRequest request) {
        paieService.ajouterVariable(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PutMapping("/variables/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_VARIABLE_PAIE')")
    @Operation(summary = "Valider ou rejeter une variable de paie (Maker-Checker)")
    public ResponseEntity<Void> validateOrRejectVariablePaie(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        paieService.validateOrRejectVariablePaie(input);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/periodes/{id}/calculer")
    @PreAuthorize("hasAuthority('CALCULATE_PAIE')")
    @Operation(summary = "Lancer le calcul automatisé de la paie et des bulletins pour l'ensemble du personnel actif")
    public ResponseEntity<PeriodePaieResponse> calculerPaie(@PathVariable UUID id) {
        return ResponseEntity.ok(paieService.calculerPaie(id));
    }

    @PostMapping("/periodes/{id}/valider")
    @PreAuthorize("hasAuthority('VALIDATE_PERIODE_PAIE')")
    @Operation(summary = "Valider la paie mensuelle (déclenche l'ordonnancement et les flux budgétaires/comptables)")
    public ResponseEntity<PeriodePaieResponse> validerPaie(@PathVariable UUID id) {
        return ResponseEntity.ok(paieService.validerPaie(id));
    }

    @PostMapping("/periodes/{id}/cloturer")
    @PreAuthorize("hasAuthority('CLOSE_PERIODE_PAIE')")
    @Operation(summary = "Clôturer définitivement la période de paie")
    public ResponseEntity<PeriodePaieResponse> cloturerPeriode(@PathVariable UUID id) {
        return ResponseEntity.ok(paieService.cloturerPeriode(id));
    }

    @GetMapping("/periodes/{id}/bulletins")
    @PreAuthorize("hasAuthority('VIEW_PAIE')")
    @Operation(summary = "Consulter la liste paginée des bulletins de paie de la période")
    public ResponseEntity<Page<BulletinPaieResponse>> getBulletins(
            @PathVariable UUID id,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(paieService.getBulletins(id, pageable));
    }

    @GetMapping("/bulletins/{bulletinId}")
    @PreAuthorize("hasAuthority('VIEW_PAIE')")
    @Operation(summary = "Consulter le détail complet d'un bulletin de paie avec toutes ses rubriques")
    public ResponseEntity<BulletinPaieResponse> getBulletinById(@PathVariable UUID bulletinId) {
        return ResponseEntity.ok(paieService.getBulletinById(bulletinId));
    }

    @GetMapping("/periodes/{id}/dipe")
    @PreAuthorize("hasAuthority('VIEW_PAIE')")
    @Operation(summary = "Générer la liasse officielle DIPE (Document d'Information sur le Personnel Employé - format DGI & CNPS Cameroun)")
    public ResponseEntity<DipeDeclarationResponse> genererDipe(@PathVariable UUID id) {
        return ResponseEntity.ok(paieService.genererDipe(id));
    }

    @GetMapping("/mes-bulletins")
    @Operation(summary = "Consulter mes bulletins de paie, toutes périodes, du plus récent au plus ancien")
    public ResponseEntity<Page<BulletinPaieResponse>> mesBulletins(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(paieService.mesBulletins(pageable));
    }

    @GetMapping("/mes-bulletins/{bulletinId}")
    @Operation(summary = "Consulter le détail de l'un de mes bulletins de paie")
    public ResponseEntity<BulletinPaieResponse> monBulletin(@PathVariable UUID bulletinId) {
        return ResponseEntity.ok(paieService.monBulletin(bulletinId));
    }
}
