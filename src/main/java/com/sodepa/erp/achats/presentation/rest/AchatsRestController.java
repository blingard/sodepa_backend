package com.sodepa.erp.achats.presentation.rest;

import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.presentation.requests.CreerExpressionBesoinRequest;
import com.sodepa.erp.achats.presentation.requests.CreerFournisseurRequest;
import com.sodepa.erp.achats.presentation.requests.CreerMarcheDossierRequest;
import com.sodepa.erp.achats.presentation.requests.EnregistrerPvReceptionRequest;
import com.sodepa.erp.achats.presentation.requests.RejectOrValidateAchatsSubmitRequest;
import com.sodepa.erp.achats.presentation.responses.ExpressionBesoinResponse;
import com.sodepa.erp.achats.presentation.responses.FournisseurChoixResponse;
import com.sodepa.erp.achats.presentation.responses.FournisseurResponse;
import com.sodepa.erp.achats.presentation.responses.MarcheDossierResponse;
import com.sodepa.erp.achats.presentation.responses.MarcheReceptionPvResponse;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.share.doublons.VerificationCreation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Service de Gestion des Achats, Approvisionnements et Marchés Publics SODEPA (Module 04 - ACH / Marches).
 * <p>
 * Ce service digitalise la chaîne d'acquisition complète de la SODEPA conformément au Code des Marchés Publics :
 * <ul>
 *   <li><b>Gestion du répertoire des fournisseurs et prestataires</b> : Agrément, dossier fiscal à jour et attestation de non-redevance.</li>
 *   <li><b>Expressions de Besoins (EB)</b> : Émission et validation hiérarchique des demandes d'achat par les ranches, abattoirs et services.</li>
 *   <li><b>Dossiers de commande et marchés</b> : Aiguillage automatique selon les seuils (Achat direct &lt; 500k, Bon de Commande, Lettre-Commande, Appel d'offres CIPM).</li>
 *   <li><b>Mise en concurrence obligatoire</b> : Collecte et contrôle d'au moins 3 devis proforma contradictoires pour les commandes en unités.</li>
 *   <li><b>Réception technique et conformité</b> : Constatation contradictoire du service fait par commission de réception, procès-verbaux et liquidation de facture.</li>
 * </ul>
 */
@RestController
@RequestMapping({"/api/achats", "/api/v1/achats"})
@RequiredArgsConstructor
@Tag(name = "Achats & Marchés Publics SODEPA", description = "Gestion des expressions de besoins, bons de commande, lettres-commandes, marchés CIPM et réceptions")
public class AchatsRestController {

    private final AchatsService achatsService;

    // ==========================================
    // FOURNISSEURS & PRESTATAIRES
    // ==========================================

    /**
     * Liste les fournisseurs et prestataires référencés par la SODEPA.
     *
     * @param agreeSeulement si true, filtre uniquement les prestataires titulaires d'un agrément officiel valide
     * @return la liste des fournisseurs correspondants
     */
    @GetMapping("/fournisseurs")
    @PreAuthorize("hasAuthority('LIST_PROVIDERS')")
    @Operation(summary = "Lister les prestataires et fournisseurs SODEPA")
    public ResponseEntity<List<FournisseurResponse>> listerFournisseurs(
            @RequestParam(required = false, defaultValue = "false") boolean agreeSeulement) {
        return ResponseEntity.ok(achatsService.listerFournisseurs(agreeSeulement));
    }

    /**
     * Enregistre un nouveau prestataire au fichier central des fournisseurs.
     * <p>
     * Soumet la création à une procédure de validation contradictoire (Maker-Checker)
     * pour vérifier la régularité fiscale et juridique de l'entreprise.
     *
     * @param request données du prestataire (raison sociale, identifiant fiscal unique, localisation, coordonnées)
     * @return l'identifiant du fournisseur créé
     */
    @PostMapping("/fournisseurs")
    @PreAuthorize("hasAuthority('CREATE_PROVIDER')")
    @Operation(summary = "Enregistrer un nouveau fournisseur / prestataire")
    public ResponseEntity<UUID> creerFournisseur(@Valid @RequestBody CreerFournisseurRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(achatsService.creerFournisseur(request));
    }

    /**
     * Contrôle une création de fournisseur sans rien écrire : fournisseur de
     * même raison sociale ou de même numéro de contribuable (doublon probable,
     * à maintenir par {@code motifDoublon}). Le code est attribué à la création.
     */
    @PostMapping("/fournisseurs/verifier-creation")
    @PreAuthorize("hasAuthority('CREATE_PROVIDER')")
    @Operation(summary = "Vérifier une création de fournisseur, sans rien écrire")
    public VerificationCreation verifierCreationFournisseur(@RequestBody CreerFournisseurRequest request) {
        return achatsService.verifierCreationFournisseur(request);
    }

    /**
     * Liste reduite des fournisseurs actifs, pour en choisir un dans un dossier de commande.
     *
     * @return code et raison sociale, sans coordonnees bancaires
     */
    @GetMapping("/fournisseurs/choix")
    @PreAuthorize("hasAuthority('CREATE_FOLDER')")
    @Operation(summary = "Choisir un fournisseur dans un formulaire (code et raison sociale, sans RIB)")
    public ResponseEntity<List<FournisseurChoixResponse>> choisirFournisseur() {
        return ResponseEntity.ok(achatsService.choisirFournisseur());
    }

    @GetMapping("/fournisseurs/{id}")
    @PreAuthorize("hasAuthority('LIST_PROVIDERS')")
    @Operation(summary = "Consulter le détail d'un fournisseur / prestataire (y compris en cours de validation)")
    public ResponseEntity<FournisseurResponse> obtenirFournisseur(@PathVariable UUID id) {
        return ResponseEntity.ok(achatsService.obtenirFournisseur(id));
    }

    @PutMapping("/fournisseurs/{id}")
    @PreAuthorize("hasAuthority('CREATE_PROVIDER')")
    @Operation(summary = "Soumettre la modification d'un fournisseur au circuit de validation workflow")
    public ResponseEntity<FournisseurResponse> modifierFournisseur(
            @PathVariable UUID id,
            @Valid @RequestBody CreerFournisseurRequest request) {
        return ResponseEntity.ok(achatsService.modifierFournisseur(id, request));
    }

    // ==========================================
    // EXPRESSIONS DE BESOINS (EB)
    // ==========================================

    /**
     * Liste l'ensemble des expressions de besoins émises par les différentes entités de la SODEPA.
     *
     * @return la liste des demandes d'achats en cours
     */
    @GetMapping("/expressions-besoin")
    @PreAuthorize("hasAuthority('LIST_EXPRESSIONS')")
    @Operation(summary = "Lister toutes les expressions de besoins")
    public ResponseEntity<List<ExpressionBesoinResponse>> listerExpressionsBesoin() {
        return ResponseEntity.ok(achatsService.listerExpressionsBesoin());
    }

    /**
     * Émet une nouvelle expression de besoin pour acquisition de fournitures, matériels ou prestations.
     * <p>
     * Constitue le point d'entrée initial de toute commande publique au sein des services ou des ranches.
     *
     * @param request caractéristiques du besoin (désignation des articles, quantités estimées, unité demanderesse)
     * @return l'expression de besoin créée
     */
    @PostMapping("/expressions-besoin")
    @PreAuthorize("hasAuthority('CREATE_EXPRESSION')")
    @Operation(summary = "Émettre une nouvelle expression de besoin")
    public ResponseEntity<ExpressionBesoinResponse> creerExpressionBesoin(@Valid @RequestBody CreerExpressionBesoinRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(achatsService.creerExpressionBesoin(request));
    }

    /**
     * Contrôle une expression de besoin sans rien écrire : unité et demandeur
     * existants, article déjà demandé par l'unité cette année (doublon
     * probable, à maintenir par {@code motifDoublon}).
     */
    @PostMapping("/expressions-besoin/verifier-creation")
    @PreAuthorize("hasAuthority('CREATE_EXPRESSION')")
    @Operation(summary = "Vérifier une expression de besoin, sans rien écrire")
    public VerificationCreation verifierCreationExpressionBesoin(@RequestBody CreerExpressionBesoinRequest request) {
        return achatsService.verifierCreationExpressionBesoin(request);
    }

    /**
     * Consulte le détail exhaustif d'une expression de besoin donnée.
     *
     * @param id identifiant unique de l'expression de besoin
     * @return les données complètes de la demande d'achat
     */
    @GetMapping("/expressions-besoin/{id}")
    @PreAuthorize("hasAuthority('VIEW_EXPRESSION')")
    @Operation(summary = "Consulter le détail d'une expression de besoin")
    public ResponseEntity<ExpressionBesoinResponse> obtenirExpressionBesoin(@PathVariable UUID id) {
        return ResponseEntity.ok(achatsService.obtenirExpressionBesoin(id));
    }

    /**
     * Initie une demande de modification d'une expression de besoin existante via circuit de validation workflow.
     * L'entité PostgreSQL n'est mise à jour qu'à la validation finale et apparaît en attendant avec le flag {@code enCoursDeModification}.
     */
    @PutMapping("/expressions-besoin/{id}")
    @PreAuthorize("hasAuthority('UPDATE_EXPRESSION')")
    @Operation(summary = "Soumettre une modification d'expression de besoin au circuit de validation")
    public ResponseEntity<ExpressionBesoinResponse> modifierExpressionBesoin(
            @PathVariable UUID id,
            @Valid @RequestBody CreerExpressionBesoinRequest request) {
        return ResponseEntity.ok(achatsService.modifierExpressionBesoin(id, request));
    }

    /**
     * Demande le visa budgétaire d'un besoin approuvé qui n'en a pas : ligne non choisie, visa
     * refusé, ligne ou montant modifiés depuis (US-BUD-241).
     *
     * @param ligneBudgetaireId autre ligne à viser ; celle de la demande à défaut
     */
    @PostMapping("/expressions-besoin/{id}/demander-visa")
    @PreAuthorize("hasAuthority('CREATE_EXPRESSION')")
    @Operation(summary = "Demander le visa budgétaire d'une expression de besoin")
    public ExpressionBesoinResponse demanderVisa(@PathVariable UUID id,
                                                 @RequestParam(required = false) UUID ligneBudgetaireId) {
        return achatsService.demanderVisa(id, ligneBudgetaireId);
    }

    // ==========================================
    // DOSSIERS D'ACHAT / BONS DE COMMANDE / MARCHÉS
    // ==========================================

    /**
     * Liste tous les dossiers d'achat, bons de commande et marchés en cours de passation ou d'exécution.
     *
     * @return la liste ordonnée des dossiers d'acquisition
     */
    @GetMapping("/dossiers")
    @PreAuthorize("hasAuthority('LIST_FOLDERS')")
    @Operation(summary = "Lister les dossiers d'achat, bons de commande et marchés")
    public ResponseEntity<List<MarcheDossierResponse>> listerDossiers() {
        return ResponseEntity.ok(achatsService.listerDossiers());
    }

    /**
     * Crée un dossier d'acquisition avec qualification et routage automatique selon les seuils réglementaires.
     * <p>
     * Analyse le montant prévisionnel TTC pour déterminer automatiquement la procédure obligatoire :
     * <ul>
     *   <li>Bon de commande d'unité (&lt; 5 millions FCFA).</li>
     *   <li>Lettre-commande formalisée (5 à 50 millions FCFA).</li>
     *   <li>Dossier d'Appel d'Offres soumis à la Commission Interne des Marchés (&gt; 50 millions FCFA).</li>
     * </ul>
     *
     * @param request caractéristiques du dossier (objet du marché, prestataire retenu, montant estimé, pièces jointes)
     * @return le dossier d'achat initialisé
     */
    @PostMapping("/dossiers")
    @PreAuthorize("hasAuthority('CREATE_FOLDER')")
    @Operation(summary = "Créer un dossier de commande / marché avec routage automatique des seuils SODEPA")
    public ResponseEntity<MarcheDossierResponse> creerDossier(@Valid @RequestBody CreerMarcheDossierRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(achatsService.creerDossier(request));
    }

    /**
     * Contrôle un dossier de commande sans rien écrire : fournisseur actif,
     * expression de besoin connue et non rejetée, dossier du même fournisseur
     * pour le même besoin ou le même objet (doublon probable).
     */
    @PostMapping("/dossiers/verifier-creation")
    @PreAuthorize("hasAuthority('CREATE_FOLDER')")
    @Operation(summary = "Vérifier un dossier de commande, sans rien écrire")
    public VerificationCreation verifierCreationDossier(@RequestBody CreerMarcheDossierRequest request) {
        return achatsService.verifierCreationDossier(request);
    }

    /**
     * Consulte le détail complet d'un dossier de marché ou bon de commande.
     *
     * @param id identifiant unique du dossier
     * @return le détail administratif, technique et financier du marché
     */
    @GetMapping("/dossiers/{id}")
    @PreAuthorize("hasAuthority('VIEW_FOLDER')")
    @Operation(summary = "Consulter le détail d'un dossier de marché ou bon de commande")
    public ResponseEntity<MarcheDossierResponse> obtenirDossier(@PathVariable UUID id) {
        return ResponseEntity.ok(achatsService.obtenirDossier(id));
    }

    /**
     * Enregistre le dépôt des factures proforma de mise en concurrence (au moins 3 devis requis pour bon de commande).
     *
     * @param id identifiant du dossier d'achat
     * @param count nombre de devis contradictoires reçus
     * @param file document scanné ou bordereau de dépouillement des offres
     * @return le dossier mis à jour avec constatation de la mise en concurrence
     */
    @PostMapping("/dossiers/{id}/proformas")
    @PreAuthorize("hasAuthority('UPDATE_FOLDER')")
    @Operation(summary = "Enregistrer la réception des factures proforma (minimum 3 pour BC/LC)")
    public ResponseEntity<MarcheDossierResponse> enregistrerProformas(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "3") int count,
            @RequestParam(required = false) MultipartFile file) {
        return ResponseEntity.ok(achatsService.enregistrerProformas(id, count, file));
    }

    /**
     * Attribue la commande au fournisseur du dossier. Une fois l'attribution validée, le service du
     * budget reçoit le bon d'engagement à établir ; signé, le dossier passe « engagé » (US-BUD-242).
     *
     * @param id identifiant du dossier d'achat
     * @param ligneBudgetaireId ligne d'une lettre commande ou d'un marché sans expression de besoin
     * @return le dossier, inchangé tant que l'attribution n'est pas validée
     */
    @PostMapping("/dossiers/{id}/engager-budget")
    @PreAuthorize("hasAuthority('ENGAGE_BUDGET')")
    @Operation(summary = "Attribuer la commande et demander son bon d'engagement")
    public ResponseEntity<MarcheDossierResponse> engagerBudget(
            @PathVariable UUID id,
            @RequestParam(required = false) UUID ligneBudgetaireId) {
        return ResponseEntity.ok(achatsService.engagerBudget(id, ligneBudgetaireId));
    }

    /**
     * Notifie officiellement le bon de commande ou l'ordre de service (OS) de démarrage au prestataire retenu.
     * <p>
     * Déclenche le décompte contractuel des délais d'exécution ou de livraison.
     *
     * @param id identifiant du dossier
     * @param dateNotification date formelle de notification de l'ordre de service
     * @param delaiJours délai contractuel accordé pour l'exécution (en jours calendaires)
     * @return le dossier avec statut 'NOTIFIE'
     */
    @PostMapping("/dossiers/{id}/notifier")
    @PreAuthorize("hasAuthority('NOTIFY_PROVIDER')")
    @Operation(summary = "Notification de l'ordre de service ou bon de commande au prestataire")
    public ResponseEntity<MarcheDossierResponse> notifierFournisseur(
            @PathVariable UUID id,
            @RequestParam(required = false) LocalDate dateNotification,
            @RequestParam(required = false) Integer delaiJours) {
        return ResponseEntity.ok(achatsService.notifierFournisseur(id, dateNotification, delaiJours));
    }

    // ==========================================
    // RÉCEPTIONS TECHNIQUES & LIQUIDATION
    // ==========================================

    /**
     * Liste l'ensemble des procès-verbaux de réceptions techniques établis par les commissions de recette.
     *
     * @return la liste des réceptions techniques enregistrées
     */
    @GetMapping("/receptions")
    @PreAuthorize("hasAuthority('LIST_RECEPTIONS')")
    @Operation(summary = "Lister les procès-verbaux de réceptions techniques")
    public ResponseEntity<List<MarcheReceptionPvResponse>> listerReceptions() {
        return ResponseEntity.ok(achatsService.listerReceptions());
    }

    /**
     * Établit et enregistre un procès-verbal de réception contradictoire (livraison de bétail, aliments, travaux).
     * <p>
     * Constate la conformité physique, qualitative et quantitative des biens livrés avant toute autorisation de paiement.
     *
     * @param request données du procès-verbal (dossier rattaché, composition de la commission, conformité constatée, réserves éventuelles)
     * @return l'identifiant du procès-verbal de réception
     */
    @PostMapping(value = "/receptions", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('CREATE_RECEPTION')")
    @Operation(summary = "Établir un procès-verbal de réception par la commission technique SODEPA")
    public ResponseEntity<UUID> enregistrerPvReception(
            @Valid @org.springframework.web.bind.annotation.ModelAttribute EnregistrerPvReceptionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(achatsService.enregistrerPvReception(request));
    }

    /**
     * Contrôle un procès-verbal de réception sans rien écrire : dossier
     * existant et non annulé, procès-verbal déjà établi pour ce dossier
     * (doublon probable). Le fichier n'est ni attendu ni déposé ici.
     */
    @PostMapping("/receptions/verifier-creation")
    @PreAuthorize("hasAuthority('CREATE_RECEPTION')")
    @Operation(summary = "Vérifier un procès-verbal de réception, sans rien écrire")
    public VerificationCreation verifierCreationPvReception(@RequestBody EnregistrerPvReceptionRequest request) {
        return achatsService.verifierCreationPvReception(request);
    }

    /**
     * Traite l'arbitrage Maker-Checker sur la création ou modification d'un prestataire.
     *
     * @param id identifiant du ticket de soumission
     * @param request décision et notes de conformité
     * @return statut de validation
     */
    @PutMapping("/fournisseurs/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_PROVIDER')")
    @Operation(summary = "Valider ou rejeter la création d'un fournisseur (Maker-Checker)")
    public ResponseEntity<Void> validateOrRejectFournisseur(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateAchatsSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        achatsService.validateOrRejectFournisseur(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Traite l'arbitrage sur une expression de besoin soumise à validation hiérarchique.
     *
     * @param id identifiant de l'expression de besoin
     * @param request décision d'approbation ou de rejet
     * @return confirmation de prise en compte
     */
    @PutMapping("/expressions-besoin/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_EXPRESSION')")
    @Operation(summary = "Valider ou rejeter une expression de besoin (Maker-Checker)")
    public ResponseEntity<Void> validateOrRejectExpressionBesoin(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateAchatsSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        achatsService.validateOrRejectExpressionBesoin(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Traite l'approbation définitive d'un dossier de marché ou bon de commande dans le cadre du contrôle à 4 yeux.
     *
     * @param id identifiant du ticket de passation
     * @param request décision formalisée
     * @return confirmation d'exécution
     */
    @PutMapping("/dossiers/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_FOLDER')")
    @Operation(summary = "Valider ou rejeter un dossier de marché / commande (Maker-Checker)")
    public ResponseEntity<Void> validateOrRejectMarcheDossier(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateAchatsSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        achatsService.validateOrRejectMarcheDossier(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Valide ou rejette un procès-verbal de réception technique dressé en unité.
     *
     * @param id identifiant du procès-verbal soumis à vérification
     * @param request décision d'acceptation technique
     * @return confirmation
     */
    @PutMapping("/receptions/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_RECEPTION')")
    @Operation(summary = "Valider ou rejeter un procès-verbal de réception (Maker-Checker)")
    public ResponseEntity<Void> validateOrRejectPvReception(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateAchatsSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        achatsService.validateOrRejectPvReception(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Arbitre la liquidation définitive d'une facture pour transmission au bon à payer.
     *
     * @param id identifiant du dossier de liquidation
     * @param request décision du responsable financier
     * @return confirmation
     */
    @PutMapping("/liquidations/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_LIQUIDATION')")
    @Operation(summary = "Valider ou rejeter une liquidation de facture (Maker-Checker)")
    public ResponseEntity<Void> validateOrRejectLiquidationFacture(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateAchatsSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        achatsService.validateOrRejectLiquidationFacture(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Émet la liquidation financière de la facture après attestation de conformité technique sans réserve.
     * <p>
     * Ouvre la voie à l'ordonnancement et à l'émission de l'ordre de virement par la trésorerie.
     *
     * @param id identifiant de la réception technique rattachée
     * @param numeroFacture numéro officiel de la facture transmise par le prestataire
     * @param montantLiquide montant final arrêté pour le règlement
     * @return le procès-verbal avec visa de liquidation
     */
    @PostMapping("/receptions/{id}/liquider")
    @PreAuthorize("hasAuthority('LIQUIDATE_INVOICE')")
    @Operation(summary = "Liquider la facture pour paiement après conformité technique")
    public ResponseEntity<MarcheReceptionPvResponse> liquiderFacture(
            @PathVariable UUID id,
            @RequestParam(required = false) String numeroFacture,
            @RequestParam(required = false) BigDecimal montantLiquide) {
        return ResponseEntity.ok(achatsService.liquiderFacture(id, numeroFacture, montantLiquide));
    }
}
