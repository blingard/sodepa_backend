package com.sodepa.erp.authorisation.presentation.rest;

import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.authorisation.application.inputs.AttributionProfilInput;
import com.sodepa.erp.authorisation.application.inputs.RattachementProfilInput;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.application.ProfilsSousControle;
import com.sodepa.erp.authorisation.presentation.responses.DemandeProfilFonctionnelOutput;
import com.sodepa.erp.authorisation.presentation.responses.DemandeProfilOutput;
import com.sodepa.erp.authorisation.presentation.responses.DemandeRegleSodOutput;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeRequest;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.PageRecord;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.presentation.requests.DemandeProfilFonctionnelRequest;
import com.sodepa.erp.authorisation.presentation.requests.DemandeRegleSodRequest;
import com.sodepa.erp.authorisation.presentation.requests.RattacherProfilPosteRequest;
import com.sodepa.erp.authorisation.presentation.responses.ProfilPosteResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service de Gouvernance des Identites, Profils Fonctionnels et Separation des Taches (REF-06 / IAM).
 * <p>
 * Ce service garantit le respect des principes fondamentaux de securite et de controle interne a la SODEPA :
 * <ul>
 *   <li><b>Administration des Profils Fonctionnels</b> : Profils metiers standardises (DG, DAF, Chef Service Budget, Magasinier, Controleur, etc.)
 *       regroupant des paquets de permissions et des plafonds d'engagement financiers.</li>
 *   <li><b>Affectations Multidimensionnelles</b> : Association d'un collaborateur a un profil sur un perimetre geographique
 *       et temporel strict (unite organisationnelle, magasin ou site precis, exercice budgetaire limite).</li>
 *   <li><b>Matrice de Separation des Taches (Segregation of Duties - SoD)</b> : Controle bloquant empechant l'attribution simultanee
 *       de profils ou droits incompatibles (ex: un gestionnaire de stock ne peut pas etre validateur de ses propres ecarts d'inventaire ;
 *       celui qui saisit une facture ne peut pas emettre le bon a payer).</li>
 *   <li><b>Revue d'acces et Synchronisation RH</b> : Suspension ou desactivation automatique immediate des comptes utilisateurs
 *       des que la fin de contrat ou le depart de l'agent est constate dans le module RH.</li>
 * </ul>
 */
@RestController
@RequestMapping({"/api/iam", "/api/v1/iam"})
@RequiredArgsConstructor
@Tag(name = "Gouvernance IAM, Profils Fonctionnels & Matrice SoD (REF-06)",
     description = "Administration des profils métiers SODEPA, affectations par périmètre, contrôle SoD bloquant et désactivation automatique sur sortie RH")
public class IamGouvernanceRestController {

    private final IamGouvernanceService iamService;
    private final ProfilsSousControle profilsSousControle;

    /**
     * Liste l'ensemble des profils fonctionnels reutilisables definis dans l'ERP SODEPA.
     * <p>
     * Presente le libelle du profil, son niveau d'engagement financier maximal et les permissions associees.
     *
     * @return la liste des profils fonctionnels enregistres
     */
    @GetMapping("/profils")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Lister les profils fonctionnels réutilisables SODEPA")
    public ResponseEntity<List<ProfilFonctionnelEntity>> listerProfils() {
        return ResponseEntity.ok(iamService.listerProfilsFonctionnels());
    }

    /**
     * Soumet la création ou la modification d'un profil fonctionnel au circuit workflow / maker-checker (#217, CRIT-01).
     * <p>
     * Aucune modification n'est appliquée avant la validation par un second utilisateur habilité
     * ({@code VALIDATE_OR_REJECT_USER}) ; l'auto-élévation sur un profil porté par l'appelant et tout
     * conflit SoD interne ou croisé sont bloqués dès la soumission et rejoués à la validation.
     *
     * @param request DTO strict du profil fonctionnel (aucun {@code id} technique accepté)
     * @return 202 : la demande soumise au circuit de validation
     */
    @PostMapping("/profils")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Demander la création ou mise à jour d'un profil fonctionnel (workflow / maker-checker)")
    public ResponseEntity<SubmissionOutput> creerOuModifierProfil(@Valid @RequestBody DemandeProfilFonctionnelRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(profilsSousControle.demanderProfilFonctionnel(request));
    }

    /**
     * Contrôle une création de profil (sans code) sans rien écrire : refus
     * champ par champ, profil de même libellé (doublon probable, à maintenir
     * par {@code motifDoublon}).
     */
    @PostMapping("/profils/verifier-creation")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Vérifier une création de profil fonctionnel, sans rien écrire")
    public VerificationCreation verifierCreationProfil(@RequestBody DemandeProfilFonctionnelRequest request) {
        return profilsSousControle.verifierProfilFonctionnel(request);
    }

    /**
     * Demandes de création/modification de profils fonctionnels que l'appelant
     * peut trancher, avec la fiche proposée, la fiche en vigueur et le nombre
     * de porteurs touchés (#221).
     */
    @GetMapping("/profils/pending")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Demandes de profils fonctionnels en attente de validation, avec leur contenu")
    public ResponseEntity<PageRecord<DemandeProfilFonctionnelOutput>> demandesProfilsFonctionnelsAValider(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(profilsSousControle.profilsFonctionnelsAValider(pageable));
    }

    /** Valide ou rejette une demande de création/modification de profil fonctionnel (#217, CRIT-01). */
    @PutMapping("/profils/validate_or_reject/{requestId}")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Valider ou rejeter une demande de profil fonctionnel")
    public ResponseEntity<Void> deciderProfilFonctionnel(@PathVariable UUID requestId,
                                                         @Valid @RequestBody DeciderDemandeRequest request) {
        profilsSousControle.deciderProfilFonctionnel(requestId, request.decision(), request.notes());
        return ResponseEntity.ok().build();
    }

    /**
     * Attribue un profil metier a un collaborateur sur un perimetre organisationnel delimite.
     * <p>
     * Realise une verification prealable bloquante aupres de la matrice de Separation des Taches (SoD) :
     * si l'attribution cree un cumul de fonctions interdit, l'operation est immediatement rejetee.
     *
     * @param utilisateurId identifiant unique du collaborateur
     * @param codeProfil reference du profil fonctionnel a assigner (ex: 'PROFIL_GESTIONNAIRE_ACHATS')
     * @param uniteOrganisationnelleId perimetre optionnel limitant les droits a une direction, ranch ou abattoir
     * @param codeMagasinOuSite perimetre optionnel limitant les droits a un entrepot ou magasin physique
     * @param exerciceAutorise annee budgetaire d'autorisation optionnelle (ex: 2026)
     * @param dateFin date d'expiration optionnelle de l'habilitation
     * @return 202 : la demande, soumise au maker-checker (#208) ; rien n'est accordé avant sa validation
     */
    @PostMapping("/utilisateurs/{utilisateurId}/affecter-profil")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Demander l'attribution d'un profil fonctionnel (maker-checker, vérification SoD bloquante)")
    public ResponseEntity<SubmissionOutput> affecterProfil(
            @PathVariable UUID utilisateurId,
            @RequestParam String codeProfil,
            @RequestParam(required = false) UUID uniteOrganisationnelleId,
            @RequestParam(required = false) String codeMagasinOuSite,
            @RequestParam(required = false) Integer exerciceAutorise,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(
                profilsSousControle.demanderAttribution(
                        utilisateurId, codeProfil, uniteOrganisationnelleId, codeMagasinOuSite, exerciceAutorise, dateFin));
    }

    /** Contrôle une attribution de profil sans rien écrire : refus champ par champ. */
    @PostMapping("/utilisateurs/{utilisateurId}/affecter-profil/verifier-creation")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Vérifier une attribution de profil, sans rien écrire")
    public VerificationCreation verifierAttribution(
            @PathVariable UUID utilisateurId,
            @RequestParam(required = false) String codeProfil,
            @RequestParam(required = false) UUID uniteOrganisationnelleId,
            @RequestParam(required = false) String codeMagasinOuSite,
            @RequestParam(required = false) Integer exerciceAutorise,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin) {
        return profilsSousControle.verifierAttribution(new AttributionProfilInput(
                utilisateurId, codeProfil, uniteOrganisationnelleId, codeMagasinOuSite, exerciceAutorise, dateFin));
    }

    /**
     * Consulte l'ensemble des profils fonctionnels et des perimetres actifs attribues a un agent donne.
     *
     * @param utilisateurId identifiant du collaborateur audite
     * @return la liste de ses affectations de droits actives
     */
    @GetMapping("/utilisateurs/{utilisateurId}/profils")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Consulter les profils fonctionnels et périmètres actifs d'un utilisateur")
    public ResponseEntity<List<AffectationProfilUtilisateurEntity>> listerProfilsUtilisateur(@PathVariable UUID utilisateurId) {
        return ResponseEntity.ok(iamService.listerAffectationsUtilisateur(utilisateurId));
    }

    /**
     * Demande le retrait d'un profil attribué à un compte hors employé ; le
     * compte garde ses habilitations jusqu'à la validation (#208).
     *
     * @param utilisateurId compte concerné
     * @param affectationId attribution à retirer, telle que la liste des profils du compte la donne
     * @return 202 : la demande soumise
     */
    @DeleteMapping("/utilisateurs/{utilisateurId}/profils/{affectationId}")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Demander le retrait d'un profil attribué à un compte (maker-checker)")
    public ResponseEntity<SubmissionOutput> retirerProfilUtilisateur(@PathVariable UUID utilisateurId, @PathVariable UUID affectationId) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(profilsSousControle.demanderRetrait(utilisateurId, affectationId));
    }

    /**
     * Demandes en attente sur les profils d'un compte, quel qu'en soit
     * l'auteur : la fiche du compte les affiche « en attente ».
     */
    @GetMapping("/utilisateurs/{utilisateurId}/profils/demandes")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Demandes en attente sur les profils d'un compte")
    public ResponseEntity<List<DemandeProfilOutput>> demandesProfilsDuCompte(@PathVariable UUID utilisateurId) {
        return ResponseEntity.ok(profilsSousControle.demandesEnCours(MakerCheckerEntityName.PROFIL_COMPTE, utilisateurId));
    }

    /** Demandes sur les profils des comptes que l'appelant peut trancher (les siennes exclues). */
    @GetMapping("/profils-comptes/pending")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Demandes sur les profils des comptes en attente de décision")
    public ResponseEntity<PageRecord<DemandeProfilOutput>> demandesProfilsComptesAValider(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(profilsSousControle.demandesAValider(MakerCheckerEntityName.PROFIL_COMPTE, pageable));
    }

    /**
     * Valide ou rejette une demande sur les profils d'un compte. Le valideur
     * diffère de l'auteur (409) ; les règles sont rejouées avant d'appliquer.
     *
     * @param requestId identifiant de la <strong>demande</strong>
     */
    @PutMapping("/profils-comptes/validate_or_reject/{requestId}")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Valider ou rejeter une demande sur les profils d'un compte")
    public ResponseEntity<Void> deciderProfilCompte(@PathVariable UUID requestId,
                                                    @Valid @RequestBody DeciderDemandeRequest request) {
        profilsSousControle.deciderProfilCompte(requestId, request.decision(), request.notes());
        return ResponseEntity.ok().build();
    }

    // --- PROFILS RATTACHÉS AUX POSTES ---

    /**
     * Liste les profils rattachés à un poste : leurs permissions reviennent à
     * tout titulaire actif du poste.
     *
     * @param posteId poste consulté
     * @return les profils rattachés, triés par code
     */
    @GetMapping("/postes/{posteId}/profils")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Lister les profils fonctionnels rattachés à un poste")
    public ResponseEntity<List<ProfilPosteResponse>> listerProfilsDuPoste(@PathVariable UUID posteId) {
        return ResponseEntity.ok(iamService.listerProfilsDuPoste(posteId));
    }

    /**
     * Rattache un profil à un poste, après contrôle de la matrice de séparation
     * des tâches sur le poste et sur chacun de ses titulaires actifs.
     *
     * @param posteId poste cible
     * @param request code du profil à rattacher
     * @return 202 : la demande, soumise au maker-checker (#208)
     */
    @PostMapping("/postes/{posteId}/profils")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Demander le rattachement d'un profil fonctionnel à un poste (maker-checker, vérification SoD bloquante)")
    public ResponseEntity<SubmissionOutput> rattacherProfilAuPoste(
            @PathVariable UUID posteId,
            @Valid @RequestBody RattacherProfilPosteRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(profilsSousControle.demanderRattachement(posteId, request.codeProfil()));
    }

    /**
     * Contrôle un rattachement de profil sans rien écrire : refus champ par
     * champ, profil déjà rattaché au poste (doublon certain).
     */
    @PostMapping("/postes/{posteId}/profils/verifier-creation")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Vérifier un rattachement de profil à un poste, sans rien écrire")
    public VerificationCreation verifierRattachement(@PathVariable UUID posteId,
                                                     @RequestBody RattacherProfilPosteRequest request) {
        return profilsSousControle.verifierRattachement(new RattachementProfilInput(posteId, request.codeProfil()));
    }

    /**
     * Demande le détachement d'un profil d'un poste ; les titulaires gardent
     * ses permissions jusqu'à la validation (#208).
     *
     * @param posteId    poste concerné
     * @param codeProfil code du profil à détacher
     * @return 202 : la demande soumise
     */
    @DeleteMapping("/postes/{posteId}/profils/{codeProfil}")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Demander le détachement d'un profil fonctionnel d'un poste (maker-checker)")
    public ResponseEntity<SubmissionOutput> detacherProfilDuPoste(@PathVariable UUID posteId, @PathVariable String codeProfil) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(profilsSousControle.demanderDetachement(posteId, codeProfil));
    }

    /** Demandes en attente sur les profils d'un poste, quel qu'en soit l'auteur. */
    @GetMapping("/postes/{posteId}/profils/demandes")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Demandes en attente sur les profils d'un poste")
    public ResponseEntity<List<DemandeProfilOutput>> demandesProfilsDuPoste(@PathVariable UUID posteId) {
        return ResponseEntity.ok(profilsSousControle.demandesEnCours(MakerCheckerEntityName.PROFIL_POSTE, posteId));
    }

    /** Demandes sur les profils des postes que l'appelant peut trancher (les siennes exclues). */
    @GetMapping("/profils-postes/pending")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Demandes sur les profils des postes en attente de décision")
    public ResponseEntity<PageRecord<DemandeProfilOutput>> demandesProfilsPostesAValider(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(profilsSousControle.demandesAValider(MakerCheckerEntityName.PROFIL_POSTE, pageable));
    }

    /**
     * Valide ou rejette une demande sur les profils d'un poste. Le valideur
     * diffère de l'auteur et n'occupe pas le poste (409).
     *
     * @param requestId identifiant de la <strong>demande</strong>
     */
    @PutMapping("/profils-postes/validate_or_reject/{requestId}")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Valider ou rejeter une demande sur les profils d'un poste")
    public ResponseEntity<Void> deciderProfilPoste(@PathVariable UUID requestId,
                                                   @Valid @RequestBody DeciderDemandeRequest request) {
        profilsSousControle.deciderProfilPoste(requestId, request.decision(), request.notes());
        return ResponseEntity.ok().build();
    }

    // --- MATRICE DE SÉPARATION DES TÂCHES (SoD) ---

    /**
     * Liste l'ensemble des regles formelles d'incompatibilite et d'antagonisme de la matrice SoD.
     *
     * @return la liste des regles d'incompatibilite actives
     */
    @GetMapping("/sod/regles")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Consulter la matrice des règles d'incompatibilité de Séparation des Tâches (SoD)")
    public ResponseEntity<List<RegleSodEntity>> listerReglesSod() {
        return ResponseEntity.ok(iamService.listerReglesSod());
    }

    /**
     * Soumet la création ou mise à jour d'une règle d'incompatibilité de la matrice SoD au circuit
     * workflow / maker-checker (#217, HIGH-01).
     *
     * @param request DTO strict de la règle SoD (aucun {@code id} technique accepté)
     * @return 202 : la demande soumise au circuit de validation
     */
    @PostMapping("/sod/regles")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Demander l'ajout ou la mise à jour d'une règle dans la matrice SoD (workflow / maker-checker)")
    public ResponseEntity<SubmissionOutput> creerRegleSod(@Valid @RequestBody DemandeRegleSodRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(profilsSousControle.demanderRegleSod(request));
    }

    /**
     * Contrôle une création de règle SoD (sans code) sans rien écrire : refus
     * champ par champ, règle de même type sur les mêmes éléments (doublon
     * probable, à maintenir par {@code motifDoublon}).
     */
    @PostMapping("/sod/regles/verifier-creation")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Vérifier une création de règle SoD, sans rien écrire")
    public VerificationCreation verifierCreationRegleSod(@RequestBody DemandeRegleSodRequest request) {
        return profilsSousControle.verifierRegleSod(request);
    }

    /** Demandes de règles SoD en attente que l'appelant peut trancher, avec la règle proposée et la règle en vigueur (#221). */
    @GetMapping("/sod/regles/pending")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Demandes de règles SoD en attente de validation, avec leur contenu")
    public ResponseEntity<PageRecord<DemandeRegleSodOutput>> demandesReglesSodAValider(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(profilsSousControle.reglesSodAValider(pageable));
    }

    /** Valide ou rejette une demande sur une règle de la matrice SoD (#217, HIGH-01). */
    @PutMapping("/sod/regles/validate_or_reject/{requestId}")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Valider ou rejeter une demande de règle SoD")
    public ResponseEntity<Void> deciderRegleSod(@PathVariable UUID requestId,
                                                @Valid @RequestBody DeciderDemandeRequest request) {
        profilsSousControle.deciderRegleSod(requestId, request.decision(), request.notes());
        return ResponseEntity.ok().build();
    }

    /**
     * Execute un audit de controle global sur l'ensemble des comptes utilisateurs actifs.
     * <p>
     * Detecte tout conflit potentiel ou derogation de separation des taches existant dans la base
     * et produit un rapport de conformite a destination des auditeurs internes.
     *
     * @return la liste des anomalies et cumuls de droits suspects detectes
     */
    @GetMapping("/sod/audit-conflits")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Générer le rapport d'audit des conflits SoD sur les comptes actifs")
    public ResponseEntity<List<Map<String, Object>>> auditerConflitsSod() {
        return ResponseEntity.ok(iamService.auditerConflitsSodUtilisateurs());
    }

    // --- DÉSACTIVATION AUTOMATIQUE RH & EXPIRATION ---

    /**
     * Declenche la revue systematique et la desactivation automatique des comptes d'agents dont le contrat est arrive a echeance.
     * <p>
     * Interroge les donnees du module RH pour identifier les departs ou fins de mission et verrouille
     * immediatement les identifiants Keycloak et sessions actives correspondantes.
     *
     * @return le bilan de la revue automatique (nombre de comptes controles, desactives ou suspendus)
     */
    @PostMapping("/comptes/executer-desactivation-rh")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Exécuter la désactivation automatique des comptes d'agents sortis du personnel RH")
    public ResponseEntity<Map<String, Object>> executerDesactivationRh() {
        return ResponseEntity.ok(iamService.executerRevueAutomatiqueComptesEtSortiesRh());
    }
}
