package com.sodepa.erp.rh.presentation.rest;

import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.organigramme.presentation.requests.AccorderDerogationRequest;
import com.sodepa.erp.organigramme.presentation.responses.DerogationPermissionResponse;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.presentation.requests.CreerEmployeRequest;
import com.sodepa.erp.rh.presentation.requests.ModifierEmployeRequest;
import com.sodepa.erp.rh.presentation.responses.EmployeChoixResponse;
import com.sodepa.erp.rh.presentation.responses.EmployeResponse;
import com.sodepa.erp.rh.presentation.responses.GrilleSalarialeResponse;
import com.sodepa.erp.rh.infrastructure.entities.StatutContrat;
import com.sodepa.erp.rh.presentation.requests.ApprobationContratDgRequest;
import com.sodepa.erp.rh.presentation.responses.ContratTravailResponse;
import com.sodepa.erp.share.RejectOrValidateSubmitRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Service de Gestion des Ressources Humaines, du Personnel et des Contrats de Travail (Module 05 - RH).
 * <p>
 * Ce service administre l'ensemble de la carriere des agents de la SODEPA conformement au Statut du Personnel :
 * <ul>
 *   <li><b>Gestion des dossiers employes</b> : Matricule automatique d'entreprise, donnees administratives, etat civil et situation d'activite (actif, detache, conge, retraite).</li>
 *   <li><b>Grille salariale indiciaire SODEPA</b> : Application de la convention d'entreprise (Categories 1 a 12, Echelons A a F, indices de remuneration).</li>
 *   <li><b>Contrats de travail & Recrutement</b> : Cycle de vie contractuel (CDD, CDI, stage, saisonniers) et approbation souveraine obligatoire par le Directeur General.</li>
 *   <li><b>Derogations d'habilitation exceptionnelles</b> : Octroi encadre dans le temps de droits superieurs a un agent sous reserve d'une double validation administrative (Maker-Checker).</li>
 * </ul>
 */
@RestController
@RequestMapping({"/api/rh", "/api/v1/rh"})
@RequiredArgsConstructor
@Tag(name = "Ressources Humaines & Statut SODEPA", description = "Endpoints de gestion du personnel, grille salariale, contrats et permissions dérogées")
public class RhRestController {

    private final RhService rhService;

    /**
     * Consulte la grille indiciaire de remuneration officielle de la SODEPA.
     * <p>
     * Presente le bareme des salaires de base par categorie socioprofessionnelle (ouvriers, agents de maitrise, cadres, directeurs) et echelon d'anciennete.
     *
     * @return la liste des echelons indiciaires en vigueur
     */
    @GetMapping("/grille-salariale")
    @PreAuthorize("hasAuthority('VIEW_EMPLOYE')")
    @Operation(summary = "Consulter la grille indiciaire de rémunération SODEPA (Catégories 1-12, Échelons A-F)")
    public ResponseEntity<List<GrilleSalarialeResponse>> getGrilleSalariale() {
        return ResponseEntity.ok(rhService.getGrilleSalariale());
    }

    /**
     * Liste les collaborateurs de la SODEPA avec possibilites de filtrage par unite d'affectation, statut et recherche textuelle.
     * Le salaire, la banque, le RIB et le numero CNPS sont absents de la liste : ils se lisent dans le dossier.
     *
     * @param uniteId filtre optionnel par direction, ranch ou abattoir
     * @param statut situation d'activite (ACTIF, CONGE, DETACHE, RETRAITE, SORTI)
     * @param recherche terme de recherche sur le nom, prenom ou matricule
     * @return la liste des employes correspondants
     */
    @GetMapping("/employes")
    @PreAuthorize("hasAuthority('LIST_EMPLOYE')")
    @Operation(summary = "Lister les employés SODEPA avec filtres (unité, statut, recherche)")
    public ResponseEntity<List<EmployeResponse>> listerEmployes(
            @RequestParam(required = false) UUID uniteId,
            @RequestParam(required = false) StatutActivite statut,
            @RequestParam(required = false) String recherche) {
        return ResponseEntity.ok(rhService.listerEmployes(uniteId, statut, recherche));
    }

    /**
     * Employes en fonction, a choisir pour une affectation : nom, matricule, poste et unite.
     *
     * @return la liste reduite, sans donnee personnelle ni remuneration
     */
    @GetMapping("/employes/choix/affectation")
    @PreAuthorize("hasAuthority('CREATE_AFFECTATION')")
    @Operation(summary = "Choisir l'employé à affecter à un poste (ni salaire ni RIB)")
    public ResponseEntity<List<EmployeChoixResponse>> employesAAffecter() {
        return ResponseEntity.ok(rhService.employesAAffecter());
    }

    /**
     * Employes en fonction, a choisir pour un reclassement ou une inscription en formation :
     * nom, matricule, poste et unite.
     *
     * @param recherche matricule, nom ou prenom (casse et accents indifferents) ; avec ce parametre,
     *                  ou avec {@code limite}, la liste est filtree et bornee
     * @param limite    nombre maximal d'employes rendus, de 1 a 50 (50 par defaut des qu'il y a une recherche)
     * @return la liste reduite, sans donnee personnelle ni remuneration ; complete sans aucun des deux parametres
     */
    @GetMapping("/employes/choix/reclassement")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Choisir l'employé à reclasser ou à inscrire en formation, avec recherche (ni salaire ni RIB)")
    public ResponseEntity<List<EmployeChoixResponse>> employesAReclasser(
            @RequestParam(required = false) String recherche,
            @RequestParam(required = false) Integer limite) {
        return ResponseEntity.ok(recherche == null && limite == null
                ? rhService.employesAReclasser()
                : rhService.employesAReclasser(recherche, limite));
    }

    /**
     * Consulte le dossier administratif exhaustif d'un employe a partir de son identifiant unique.
     *
     * @param id identifiant unique de l'employe
     * @return le dossier individuel complet de l'agent
     */
    @GetMapping("/employes/{id}")
    @PreAuthorize("hasAuthority('VIEW_EMPLOYE')")
    @Operation(summary = "Consulter le dossier complet d'un employé par son ID")
    public ResponseEntity<EmployeResponse> getEmployeById(@PathVariable UUID id) {
        return ResponseEntity.ok(rhService.getEmployeById(id));
    }

    /**
     * Recherche et affiche la fiche d'un employe a partir de son numero de matricule officiel SODEPA.
     *
     * @param matricule reference matriculaire de l'agent (ex: 'MAT-2026-0042')
     * @return le dossier individuel
     */
    @GetMapping("/employes/matricule/{matricule}")
    @PreAuthorize("hasAuthority('VIEW_EMPLOYE')")
    @Operation(summary = "Consulter le dossier d'un employé par son matricule")
    public ResponseEntity<EmployeResponse> getEmployeByMatricule(@PathVariable String matricule) {
        return ResponseEntity.ok(rhService.getEmployeByMatricule(matricule));
    }

    /**
     * Enregistre l'embauche d'un nouvel employe au sein de la SODEPA.
     * <p>
     * Genere automatiquement le matricule officiel chronologique, assigne la position dans la grille indiciaire
     * et soumet le dossier au circuit Maker-Checker pour controle d'embauche.
     *
     * @param request informations signaletiques, date de recrutement, categorie, echelon et unite d'affectation
     * @return le dossier employe initialise
     */
    @PostMapping("/employes")
    @PreAuthorize("hasAuthority('CREATE_EMPLOYE')")
    @Operation(summary = "Créer un nouvel employé SODEPA (matricule attribué à la création réelle, attribution de grille)")
    public ResponseEntity<EmployeResponse> creerEmploye(@Valid @RequestBody CreerEmployeRequest request) {
        EmployeResponse response = rhService.creerEmploye(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Contrôle un recrutement sans rien écrire : refus champ par champ, employé
     * de même nom, prénom et date de naissance (doublon probable, à maintenir
     * par {@code motifDoublon}).
     */
    @PostMapping("/employes/verifier-creation")
    @PreAuthorize("hasAuthority('CREATE_EMPLOYE')")
    @Operation(summary = "Vérifier un recrutement, sans rien écrire")
    public VerificationCreation verifierCreationEmploye(@RequestBody CreerEmployeRequest request) {
        return rhService.verifierCreationEmploye(request);
    }

    /**
     * Met a jour les donnees administratives, l'echelonnement indiciaire ou le poste d'un collaborateur.
     *
     * @param id identifiant de l'employe a actualiser
     * @param request nouvelles donnees administratives
     * @return le dossier actualise
     */
    @PutMapping("/employes/{id}")
    @PreAuthorize("hasAuthority('UPDATE_EMPLOYE')")
    @Operation(summary = "Mettre à jour le dossier administratif d'un employé")
    public ResponseEntity<EmployeResponse> modifierEmploye(
            @PathVariable UUID id,
            @Valid @RequestBody ModifierEmployeRequest request) {
        return ResponseEntity.ok(rhService.modifierEmploye(id, request));
    }

    /**
     * Supprime ou archive le dossier d'un agent du fichier actif des employes.
     *
     * @param id identifiant de l'agent
     * @return confirmation de suppression sans contenu
     */
    @DeleteMapping("/employes/{id}")
    @PreAuthorize("hasAuthority('DELETE_EMPLOYE')")
    @Operation(summary = "Supprimer un dossier employé")
    public ResponseEntity<Void> supprimerEmploye(@PathVariable UUID id) {
        rhService.supprimerEmploye(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Traite l'arbitrage Maker-Checker sur la creation, mise a jour ou radiation d'un collaborateur.
     *
     * @param id identifiant du ticket de recrutement/mutation
     * @param request decision formelle de l'autorite RH
     * @return confirmation
     */
    @PutMapping("/employes/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_EMPLOYE')")
    @Operation(summary = "Valider ou rejeter la création/modification/suppression d'un employé (Maker-Checker)")
    public ResponseEntity<Void> validateOrRejectEmploye(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        rhService.validateOrRejectEmploye(input);
        return ResponseEntity.ok().build();
    }

    // ==========================================
    // DOSSIER PERSONNEL
    // ==========================================

    /**
     * Dossier du personnel de la personne connectée.
     * <p>
     * Sans habilitation : chacun lit son propre dossier, jamais celui d'un autre.
     * Les routes {@code /employes} exigent {@code LIST_EMPLOYE} ou {@code VIEW_EMPLOYE}.
     *
     * @return le dossier rattaché au compte du jeton (404 si aucun)
     */
    @GetMapping("/mon-dossier")
    @Operation(summary = "Consulter son propre dossier du personnel")
    public ResponseEntity<EmployeResponse> monDossier() {
        return ResponseEntity.ok(rhService.monDossier());
    }

    /**
     * Contrats de travail de la personne connectée.
     *
     * @return ses contrats, du plus ancien au plus récent selon la base
     */
    @GetMapping("/mon-dossier/contrats")
    @Operation(summary = "Consulter ses propres contrats de travail")
    public ResponseEntity<List<ContratTravailResponse>> mesContrats() {
        return ResponseEntity.ok(rhService.mesContrats());
    }

    // ==========================================
    // DÉROGATIONS D'HABILITATION
    // ==========================================

    /**
     * Accorde une derogation exceptionnelle et temporaire d'acces ou de privilege a un agent.
     * <p>
     * Utilise lors de remplacements urgents ou d'audits ponctuels avec echeance temporelle stricte.
     *
     * @param request motif, perimetre de la permission derogee et date de fin de validite
     * @return la derogation enregistree
     */
    @PostMapping("/derogations")
    @PreAuthorize("hasAuthority('CREATE_DEROGATION')")
    @Operation(summary = "Accorder une dérogation temporaire d'habilitation à un collaborateur")
    public ResponseEntity<DerogationPermissionResponse> accorderDerogation(@Valid @RequestBody AccorderDerogationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(rhService.accorderDerogation(request));
    }

    /**
     * Contrôle un octroi de dérogation sans rien écrire : refus champ par champ,
     * dérogation active de la même permission au même compte (doublon probable,
     * à maintenir par {@code motifDoublon}).
     */
    @PostMapping("/derogations/verifier-creation")
    @PreAuthorize("hasAuthority('CREATE_DEROGATION')")
    @Operation(summary = "Vérifier un octroi de dérogation, sans rien écrire")
    public VerificationCreation verifierCreationDerogation(@RequestBody AccorderDerogationRequest request) {
        return rhService.verifierCreationDerogation(request);
    }

    /**
     * Interrompt et revoque immediatement une derogation d'habilitation avant son echeance prevue.
     *
     * @param id identifiant de la derogation a clore
     * @return la derogation mise a jour a l'etat revoque
     */
    @PostMapping("/derogations/{id}/revoquer")
    @PreAuthorize("hasAuthority('UPDATE_DEROGATION')")
    @Operation(summary = "Révoquer immédiatement une dérogation d'habilitation")
    public ResponseEntity<DerogationPermissionResponse> revoquerDerogation(@PathVariable UUID id) {
        return ResponseEntity.ok(rhService.revoquerDerogation(id));
    }

    /**
     * Valide ou rejette une demande d'octroi de derogation dans le cadre du controle a 4 yeux.
     *
     * @param id identifiant du ticket
     * @param request decision d'approbation
     * @return confirmation
     */
    @PutMapping("/derogations/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_DEROGATION')")
    @Operation(summary = "Valider ou rejeter une demande d'octroi ou de révocation de dérogation (Maker-Checker)")
    public ResponseEntity<Void> validateOrRejectDerogation(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        rhService.validateOrRejectDerogation(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Liste les derogations de privileges actives ou historisees, avec filtrage optionnel par utilisateur.
     *
     * @param utilisateurId identifiant optionnel de l'agent audite
     * @return la liste des derogations
     */
    @GetMapping("/derogations")
    @PreAuthorize("hasAuthority('VIEW_DEROGATION')")
    @Operation(summary = "Lister les dérogations d'habilitations (filtrables par utilisateur)")
    public ResponseEntity<List<DerogationPermissionResponse>> listerDerogations(
            @RequestParam(required = false) UUID utilisateurId) {
        return ResponseEntity.ok(rhService.listerDerogations(utilisateurId));
    }

    // ==========================================
    // CONTRATS DE TRAVAIL & APPROBATION DG
    // ==========================================

    /**
     * Liste les contrats de travail du personnel SODEPA (CDD, CDI, saisonniers des ranches et abattoirs).
     *
     * @param employeId filtre optionnel pour cibler un agent
     * @param statut etat du contrat (EN_ATTENTE_SIGNATURE, ACTIF, SUSPENDU, ECHU, RESILIE)
     * @return la liste des contrats de travail
     */
    @GetMapping("/contrats")
    @PreAuthorize("hasAuthority('LIST_EMPLOYE')")
    @Operation(summary = "Lister les contrats de travail du personnel SODEPA")
    public ResponseEntity<List<ContratTravailResponse>> listerContrats(
            @RequestParam(required = false) UUID employeId,
            @RequestParam(required = false) StatutContrat statut) {
        return ResponseEntity.ok(rhService.listerContrats(employeId, statut));
    }

    /**
     * Consulte les clauses et modalites completes d'un contrat de travail a partir de son identifiant.
     *
     * @param id identifiant unique du contrat
     * @return les donnees contractuelles detaillees
     */
    @GetMapping("/contrats/{id}")
    @PreAuthorize("hasAuthority('VIEW_EMPLOYE')")
    @Operation(summary = "Consulter les détails d'un contrat de travail par son ID")
    public ResponseEntity<ContratTravailResponse> getContratById(@PathVariable UUID id) {
        return ResponseEntity.ok(rhService.getContratById(id));
    }

    /**
     * Appose la signature et l'approbation institutionnelle definitive du Directeur General sur un contrat de travail.
     * <p>
     * Conforme a la procedure officielle SODEPA (circuit WF-DAF-07), un contrat ne devient legalement
     * executoire qu'apres signature officielle du Directeur General et rattachement d'une Note de Service ou Circulaire de nomination.
     *
     * @param id identifiant du contrat instruit
     * @param request reference officielle de l'acte de nomination (Note de service / Circulaire DG)
     * @return le contrat de travail approuve et promulgue
     */
    @PostMapping("/contrats/{id}/approuver-dg")
    @PreAuthorize("hasAuthority('VALIDATE_EMPLOYE')")
    @Operation(summary = "Approbation définitive du contrat par le Directeur Général (avec Note de Service ou Circulaire)")
    public ResponseEntity<ContratTravailResponse> approuverContratDg(
            @PathVariable UUID id,
            @Valid @RequestBody ApprobationContratDgRequest request) {
        return ResponseEntity.ok(rhService.approuverContratDg(id, request));
    }
}
