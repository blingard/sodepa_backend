package com.sodepa.erp.user.presentation.rest;

import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.share.MakerCheckerSmartOutput;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeRequest;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.user.application.inputs.*;
import com.sodepa.erp.user.application.outputs.AnnuaireUtilisateurOutput;
import com.sodepa.erp.user.application.outputs.FinInitialisationOutput;
import com.sodepa.erp.user.application.outputs.HabilitationOutput;
import com.sodepa.erp.user.application.outputs.DemandeRemiseMotDePasseOutput;
import com.sodepa.erp.user.application.outputs.RemiseMotDePasseOutput;
import com.sodepa.erp.user.application.outputs.UserOutput;
import com.sodepa.erp.user.application.usecase.*;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.presentation.requests.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * Service d'Administration des Comptes Utilisateurs et Collaborateurs SODEPA (Module IAM / User).
 * <p>
 * Ce service regit le cycle de vie des identites numeriques au sein de l'ERP SODEPA :
 * <ul>
 *   <li><b>Creation securisee en double controle (Maker-Checker)</b> : L'ouverture d'un compte utilisateur fait l'objet d'une demande prealable par un initiateur, validee ensuite par un responsable habilite.</li>
 *   <li><b>Mise a jour des donnees signaletiques</b> : Modification de l'identite, contacts, adresses email et numeros de telephone professionnels.</li>
 *   <li><b>Habilitations</b> : lecture des habilitations effectives d'un compte et de leur provenance. Un compte ne porte aucune permission propre : celles d'un employé viennent de son poste, celles d'un compte hors employé de ses profils (US-HAB-001).</li>
 *   <li><b>Gestion de l'avatar et photo de profil</b> : Mise a jour par l'agent de sa propre photo sans necessiter de validation hierarchique.</li>
 *   <li><b>Recherche et annuaire d'entreprise</b> : Consultation de la fiche profil connectee et recherche multicritere dans l'annuaire des employes SODEPA.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "Utilisateurs & Gestion des Identités", description = "Administration des comptes collaborateurs, annuaire d'entreprise et circuit Maker-Checker des utilisateurs")
public class UserRestController {

    private final CreateUserUseCase createUserUseCase;
    private final UserAdapter userAdapter;
    private final UpdateUserUseCase updateUserUseCase;
    private final ChangePhotoUseCase changePhotoUseCase;
    private final ChangeOwnPhotoUseCase changeOwnPhotoUseCase;
    private final GetHabilitationsUtilisateurUseCase getHabilitationsUtilisateurUseCase;
    private final TerminerInitialisationUseCase terminerInitialisationUseCase;
    private final UserValidateOrRejectUseCase userValidateOrRejectUseCase;
    private final GetUserByIdUseCase getUserByIdUseCase;
    private final GetUserProfileUseCase getUserProfileUseCase;
    private final GetPageUsersUseCase getPageUsersUseCase;
    private final SearchUsersUseCase searchUsersUseCase;
    private final GetPendingUserRequestsUseCase getPendingUserRequestsUseCase;
    private final RechercherAnnuaireUseCase rechercherAnnuaireUseCase;
    private final RemettreMotDePasseProvisoireUseCase remettreMotDePasseProvisoireUseCase;
    private final DeciderRemiseMotDePasseUseCase deciderRemiseMotDePasseUseCase;
    private final DemandesRemiseMotDePasseUseCase demandesRemiseMotDePasseUseCase;

    /**
     * Initie une demande de creation de compte hors employe (consultant, auditeur) dans le circuit a 4 yeux.
     * <p>
     * Le compte d'un employe nait de son recrutement, jamais d'ici. Le compte cree n'a aucun droit
     * avant qu'un profil lui soit attribue ; sa fin d'acces est obligatoire.
     * Ne cree pas immediatement le compte dans la base, mais depose un ticket d'approbation.
     * La reponse fournit le numero de ticket ainsi que l'identifiant pre-reserve pour le futur utilisateur.
     *
     * @param request donnees d'identite du titulaire (nom, prenom, email, telephone) et fin d'acces
     * @param file photo d'identite optionnelle du collaborateur
     * @return la confirmation de soumission HTTP 202 (ACCEPTED) avec les identifiants de suivi
     */
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PostMapping("/init_create")
    @PreAuthorize("hasAuthority('INIT_CREATE_USER')")
    @Operation(summary = "Initier la création d'un compte hors employé (Maker-Checker)")
    public ResponseEntity<SubmissionOutput> initCreate(
            @Valid @RequestPart("request") CreateUserRequest request,
            @RequestPart(name = "file", required = false) MultipartFile file
    ) {
        CreateUserInput input = new CreateUserInput(
                request.nom(),
                request.prenom(),
                request.email(),
                request.telephones(),
                request.finAcces(),
                file
        );
        return ResponseEntity.accepted().body(createUserUseCase.execute(input));
    }

    /**
     * Contrôle une création de compte sans rien écrire : fin d'accès, compte de
     * même e-mail (doublon certain). La photo n'est pas contrôlée ici.
     */
    @PostMapping("/verifier-creation")
    @PreAuthorize("hasAuthority('INIT_CREATE_USER')")
    @Operation(summary = "Vérifier une création de compte hors employé, sans rien écrire")
    public VerificationCreation verifierCreation(@RequestBody CreateUserRequest request) {
        return userAdapter.verifierCreation(new CreateUserInput(request.nom(), request.prenom(), request.email(),
                request.telephones(), request.finAcces(), null));
    }

    /**
     * Liste l'ensemble des demandes de creation ou modification de comptes actuellement en attente d'arbitrage.
     * <p>
     * Constitue la file de travail des validateurs et administrateurs d'identite (Checker inbox).
     *
     * @param pageable informations de pagination
     * @return la page des demandes d'utilisateurs en instance
     */
    @GetMapping("/pending")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Lister les demandes de comptes en attente de validation (Boîte Checker)")
    public ResponseEntity<PageRecord<MakerCheckerSmartOutput>> getPending(Pageable pageable) {
        return ResponseEntity.ok(getPendingUserRequestsUseCase.execute(pageable));
    }

    /**
     * Initie une mise a jour des coordonnees ou du statut d'activite d'un collaborateur existant.
     *
     * @param id identifiant unique du compte a modifier
     * @param request nouvelles informations signaletiques (nom, prenom, email, telephone, etat actif)
     * @return confirmation d'enregistrement
     */
    @PutMapping("/init_update/{id}")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Initier la mise à jour des coordonnées d'un collaborateur")
    public ResponseEntity<Void> initUpdate(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequest request
    ) {
        UpdateUserInput input = new UpdateUserInput(
                id,
                request.nom(),
                request.prenom(),
                request.email(),
                request.telephones(),
                request.actif(),
                request.finAcces()
        );
        updateUserUseCase.execute(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Initie le changement de la photo de profil d'un collaborateur tiers par un gestionnaire administratif.
     *
     * @param id identifiant du collaborateur concerne
     * @param file nouveau fichier image
     * @return confirmation
     */
    @PutMapping("/init_change_photo/{id}")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Initier le changement de photo d'un collaborateur")
    public ResponseEntity<Void> initChangePhoto(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file
    ) {
        ChangePhotoInput input = new ChangePhotoInput(id, file);
        changePhotoUseCase.execute(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Permet a l'utilisateur connecte de modifier directement et librement sa propre photo de profil.
     * <p>
     * Mise a jour immediate ne necessitant aucune validation hierarchique Maker-Checker.
     *
     * @param file nouvelle photo de profil de l'utilisateur
     * @return confirmation
     */
    @PutMapping("/change_photo")
    @Operation(summary = "Modifier ma propre photo de profil (mise à jour directe)")
    public ResponseEntity<Void> changePhoto(
            @RequestPart("file") MultipartFile file
    ) {
        ChangePhotoInput input = new ChangePhotoInput(null, file);
        changeOwnPhotoUseCase.execute(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Approuve ou rejette formellement une demande de creation ou modification de compte soumise au double controle.
     *
     * @param id identifiant du ticket Maker-Checker
     * @param request decision d'accord ou de refus motive
     * @return confirmation de prise en compte
     */
    @PutMapping("/validate_or_reject/{id}")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Valider ou rejeter une demande relative à un compte utilisateur")
    public ResponseEntity<Void> validateOrReject(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrValidateUserSubmitRequest request
    ) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        userValidateOrRejectUseCase.execute(input);
        return ResponseEntity.ok().build();
    }

    /**
     * Annuaire léger des comptes actifs, pour désigner une personne (responsable
     * d'un programme, etc.).
     * <p>
     * Ouvert à tout compte connecté : il ne rend que l'identifiant et le nom,
     * jamais l'e-mail, le téléphone ni les habilitations. Les fiches complètes
     * restent réservées à la gestion des comptes.
     *
     * @param q        saisie libre, cherchée dans « prénom nom », « nom prénom » et
     *                 l'identifiant de connexion, sans casse ni accent ; absente, toute la liste
     * @param pageable page demandée, 20 entrées par défaut ; le tri par nom est imposé
     * @return la page des comptes actifs correspondants
     */
    @GetMapping("/annuaire")
    @Operation(summary = "Annuaire des comptes actifs : identifiant et nom seulement")
    public ResponseEntity<PageRecord<AnnuaireUtilisateurOutput>> annuaire(
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(rechercherAnnuaireUseCase.execute(new RechercheAnnuaireInput(q, pageable)));
    }

    /**
     * Consulte la fiche detaillee d'un utilisateur a partir de son identifiant technique.
     * <p>
     * Réservée à qui consulte les comptes ({@code GET_FULL_USER_INFO}). Sa propre
     * fiche se lit par {@code /profile}, ouverte à tous.
     *
     * @param id identifiant unique du compte
     * @return les donnees d'identite, permissions et statut du compte
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Consulter la fiche détaillée d'un utilisateur")
    public ResponseEntity<UserOutput> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(getUserByIdUseCase.execute(id));
    }

    /**
     * Renvoie la fiche de profil complete de l'utilisateur actuellement connecte a l'application.
     *
     * @return les informations d'identite et d'habilitations de l'agent connecte
     */
    /**
     * Habilitations effectives d'un compte, chacune avec sa provenance : poste,
     * profil du poste, delegation, derogation ou profil attribue.
     *
     * @param id identifiant du compte
     * @return les habilitations, triees par code
     */
    @GetMapping("/{id}/habilitations")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Habilitations effectives d'un compte et leur provenance")
    public ResponseEntity<java.util.List<HabilitationOutput>> habilitations(@PathVariable UUID id) {
        return ResponseEntity.ok(getHabilitationsUtilisateurUseCase.execute(id));
    }

    /**
     * Remet un mot de passe provisoire à un compte jamais activé (#219, #224).
     * <p>
     * Le recours quand le courriel de création n'est pas arrivé ou que le compte
     * n'a pas d'adresse. Refusée (409 {@code COMPTE_DEJA_ACTIVE}) dès que le
     * compte a défini son mot de passe.
     * <ul>
     *   <li>compte ordinaire : 200 {@code REMIS}, le mot de passe affiché une
     *       seule fois ; la réponse ne doit être gardée par aucun cache ;</li>
     *   <li>compte sensible (il valide, approuve, signe ou administre les accès) :
     *       202 {@code SOUMIS}, la remise attend un second administrateur
     *       ({@code /mot-de-passe-provisoire/validate_or_reject/{requestId}}).</li>
     * </ul>
     *
     * @param id identifiant du compte
     */
    @PostMapping("/{id}/mot-de-passe-provisoire")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Remettre un mot de passe provisoire à un compte jamais activé (quatre yeux pour un compte sensible)")
    public ResponseEntity<RemiseMotDePasseOutput> remettreMotDePasseProvisoire(@PathVariable UUID id) {
        RemiseMotDePasseOutput remise = remettreMotDePasseProvisoireUseCase.execute(id);
        HttpStatus statut = remise.statut() == RemiseMotDePasseOutput.StatutRemise.SOUMIS ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(statut).cacheControl(CacheControl.noStore()).body(remise);
    }

    /**
     * Demandes de remise de mot de passe provisoire que l'appelant peut
     * trancher (#224) : les siennes sont écartées.
     */
    @GetMapping("/mot-de-passe-provisoire/pending")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Lister les remises de mot de passe provisoire à valider (comptes sensibles)")
    public ResponseEntity<PageRecord<DemandeRemiseMotDePasseOutput>> demandesRemiseMotDePasse(Pageable pageable) {
        return ResponseEntity.ok(demandesRemiseMotDePasseUseCase.execute(pageable));
    }

    /**
     * Valide ou rejette la remise du mot de passe provisoire d'un compte
     * sensible (#224). Validée, le mot de passe part au titulaire par courriel
     * s'il a une adresse ; sinon il est rendu ici, une seule fois, au valideur.
     *
     * @param requestId identifiant de la demande, jamais celui du compte
     */
    @PutMapping("/mot-de-passe-provisoire/validate_or_reject/{requestId}")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_USER')")
    @Operation(summary = "Valider ou rejeter la remise du mot de passe provisoire d'un compte sensible")
    public ResponseEntity<RemiseMotDePasseOutput> deciderRemiseMotDePasse(@PathVariable UUID requestId,
                                                                          @Valid @RequestBody DeciderDemandeRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(deciderRemiseMotDePasseUseCase.execute(
                        new DeciderRemiseMotDePasseInput(requestId, request.decision(), request.notes())));
    }

    /**
     * Termine le demarrage d'une base : desactive admin_maker et admin_checker.
     * <p>
     * Reservee aux comptes racines. Refusee (409) tant que deux employes actifs et
     * distincts ne peuvent pas, par leur poste, soumettre et valider la creation et la
     * modification des comptes et l'affectation aux postes : sans eux, plus personne
     * ne pourrait administrer les acces.
     *
     * @return les comptes desactives
     */
    @PostMapping("/initialisation/terminer")
    @PreAuthorize("hasAuthority('INIT_UPDATE_USER')")
    @Operation(summary = "Terminer l'initialisation : désactiver les comptes racines")
    public ResponseEntity<FinInitialisationOutput> terminerInitialisation() {
        return ResponseEntity.ok(terminerInitialisationUseCase.execute(null));
    }

    @GetMapping("/profile")
    @Operation(summary = "Consulter mon profil utilisateur connecté")
    public ResponseEntity<UserOutput> getUserProfile() {
        return ResponseEntity.ok(getUserProfileUseCase.execute(null));
    }

    /**
     * Restitue la liste paginee de l'ensemble des utilisateurs enregistres dans l'ERP SODEPA.
     *
     * @param nature filtre facultatif : comptes d'employe ou comptes hors employe
     * @param pageable parametres de pagination et de tri
     * @return la page des comptes collaborateurs
     */
    @GetMapping
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Lister l'ensemble des collaborateurs enregistrés avec pagination")
    public ResponseEntity<PageRecord<UserOutput>> getPage(
            @RequestParam(required = false) NatureCompte nature,
            Pageable pageable) {
        return ResponseEntity.ok(getPageUsersUseCase.execute(new PageUsersInput(pageable, nature)));
    }

    /**
     * Recherche des collaborateurs dans l'annuaire d'entreprise a l'aide de criteres multicriteres.
     * <p>
     * Permet le filtrage par nom, prenom, adresse email ou numero de telephone professionnel.
     *
     * @param nom fragment du nom de famille
     * @param prenom fragment du prenom
     * @param email adresse email professionnelle
     * @param telephone numero de telephone
     * @param pageable pagination des resultats
     * @return la liste paginee des collaborateurs correspondants
     */
    @GetMapping("/search")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Rechercher des collaborateurs dans l'annuaire d'entreprise")
    public ResponseEntity<PageRecord<UserOutput>> search(
            @RequestParam(required = false) String nom,
            @RequestParam(required = false) String prenom,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String telephone,
            @RequestParam(required = false) NatureCompte nature,
            Pageable pageable
    ) {
        SearchUsersInput input = new SearchUsersInput(nom, prenom, email, telephone, nature, pageable);
        return ResponseEntity.ok(searchUsersUseCase.execute(input));
    }
}
