package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.authorisation.application.inputs.AttributionProfilInput;
import com.sodepa.erp.authorisation.application.inputs.RattachementProfilInput;
import com.sodepa.erp.authorisation.presentation.requests.DemandeProfilFonctionnelRequest;
import com.sodepa.erp.authorisation.presentation.requests.DemandeRegleSodRequest;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.presentation.responses.ProfilPosteResponse;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.ContratTravailEntity;
import com.sodepa.erp.rh.infrastructure.entities.StatutContrat;
import com.sodepa.erp.rh.infrastructure.repo.ContratTravailRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.adapter.ComptesRacines;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service de Gouvernance IAM, Profils Fonctionnels, Permissions Multidimensionnelles,
 * Matrice de Séparation des Tâches (SoD) et Désactivation Automatique sur Sortie RH
 * (REF-06 / F-REF-024 à F-REF-028 / RG-REF-018, RG-REF-021, RG-REF-022, RG-REF-024, RG-REF-027).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IamGouvernanceService {

    private final ProfilFonctionnelRepository profilRepository;
    private final AffectationProfilUtilisateurRepository affectationProfilRepository;
    private final RegleSodRepository regleSodRepository;
    private final UserRepository userRepository;
    private final ContratTravailRepository contratTravailRepository;
    private final NotificationService notificationService;
    private final ProfilPosteRepository profilPosteRepository;
    private final PosteRepository posteRepository;
    private final AffectationPosteRepository affectationPosteRepository;

    @Autowired(required = false)
    private UtilsService utilsService;

    @Autowired(required = false)
    private KeycloakProvisioningPort keycloakProvisioningPort;

    @Autowired(required = false)
    private UserManagementEnginePort userManagementEnginePort;

    /**
     * Délégations de pouvoir : un délégataire reçoit les postes du délégant, et
     * donc les profils qui y sont rattachés (#221).
     */
    @Autowired(required = false)
    private DelegationPouvoirRepository delegationPouvoirRepository;

    /** Codes des profils et des règles SoD créés ; sans lui (tests), la séquence est tenue en mémoire. */
    @Autowired(required = false)
    private GenerateurDeCodes generateurDeCodes;

    static final String PREFIXE_CODE_PROFIL = "PF";
    static final String SEQUENCE_CODE_PROFIL = "seq_code_profil_fonctionnel";
    static final String PREFIXE_CODE_REGLE_SOD = "RS";
    static final String SEQUENCE_CODE_REGLE_SOD = "seq_code_regle_sod";

    private GenerateurDeCodes codes() {
        return generateurDeCodes != null ? generateurDeCodes : new GenerateurDeCodes(null);
    }

    /**
     * Code d'un profil créé : {@code PF-AAAA-NNNN} de la séquence, l'année étant
     * celle de la création. Une demande soumise avant l'attribution des codes
     * garde le sien s'il est encore libre ; un code déjà pris est sauté.
     */
    public String codeDeNouveauProfil(String saisi) {
        if (saisi != null && !saisi.isBlank() && !profilRepository.existsByCodeIgnoreCase(saisi.trim())) {
            return saisi.trim().toUpperCase(Locale.ROOT);
        }
        for (int essai = 0; essai < 1000; essai++) {
            String code = codes().attribuer(PREFIXE_CODE_PROFIL, SEQUENCE_CODE_PROFIL, profilRepository::count);
            if (!profilRepository.existsByCodeIgnoreCase(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Aucun code de profil libre : la séquence " + SEQUENCE_CODE_PROFIL + " est à recaler.");
    }

    /** Code d'une règle SoD créée : {@code RS-AAAA-NNNN}, mêmes principes que {@link #codeDeNouveauProfil}. */
    public String codeDeNouvelleRegleSod(String saisi) {
        if (saisi != null && !saisi.isBlank() && !regleSodRepository.existsByCodeRegleIgnoreCase(saisi.trim())) {
            return saisi.trim().toUpperCase(Locale.ROOT);
        }
        for (int essai = 0; essai < 1000; essai++) {
            String code = codes().attribuer(PREFIXE_CODE_REGLE_SOD, SEQUENCE_CODE_REGLE_SOD, regleSodRepository::count);
            if (!regleSodRepository.existsByCodeRegleIgnoreCase(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Aucun code de règle SoD libre : la séquence " + SEQUENCE_CODE_REGLE_SOD + " est à recaler.");
    }

    /**
     * Règles d'une création de profil, sous leur champ : libellé renseigné,
     * permissions sans conflit SoD entre elles. Le code est attribué à la
     * création ; le doublon relève de la clé de la règle de création. N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerCreationProfil(DemandeProfilFonctionnelRequest demande, Constats constats) {
        if (demande.libelle() == null || demande.libelle().isBlank()) {
            constats.refuser("libelle", "LIBELLE_PROFIL_OBLIGATOIRE", "Le libellé du profil fonctionnel est obligatoire.");
        }
        ProfilFonctionnelEntity candidat = ProfilFonctionnelEntity.builder()
                .code("")
                .libelle(demande.libelle())
                .permissions(demande.permissions() != null ? new HashSet<>(demande.permissions()) : new HashSet<>())
                .build();
        constats.verifier("permissions", () -> verifierAbsenceConflitSodInterneProfil(candidat));
    }

    /**
     * Règles d'une création de règle SoD, sous leur champ : libellé, type
     * connu, deux éléments renseignés et distincts. Le code est attribué à la
     * création ; le doublon relève de la clé de la règle de création. N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerCreationRegleSod(DemandeRegleSodRequest demande, Constats constats) {
        if (demande.libelle() == null || demande.libelle().isBlank()) {
            constats.refuser("libelle", "LIBELLE_REGLE_SOD_OBLIGATOIRE", "Le libellé de la règle SoD est obligatoire.");
        }
        if (!TYPES_INCOMPATIBILITE.contains(typeIncompatibilite(demande.typeIncompatibilite()))) {
            constats.refuser("typeIncompatibilite", "TYPE_REGLE_SOD_INCONNU",
                    "Le type d'incompatibilité est PERMISSION_VS_PERMISSION ou PROFIL_VS_PROFIL.");
        }
        boolean sansA = demande.elementA() == null || demande.elementA().isBlank();
        boolean sansB = demande.elementB() == null || demande.elementB().isBlank();
        if (sansA) {
            constats.refuser("elementA", "ELEMENTS_REGLE_SOD_OBLIGATOIRES", "L'élément A de la règle SoD est obligatoire.");
        }
        if (sansB) {
            constats.refuser("elementB", "ELEMENTS_REGLE_SOD_OBLIGATOIRES", "L'élément B de la règle SoD est obligatoire.");
        }
        if (!sansA && !sansB && paire(demande.elementA(), demande.elementB()).size() < 2) {
            constats.refuser("elementB", "ELEMENTS_REGLE_SOD_IDENTIQUES",
                    "Les deux éléments incompatibles doivent être distincts.");
        }
    }

    /**
     * Règles d'une attribution, chacune sous son champ : compte et profil
     * existants, puis celles de {@link #preparerAttribution} (le compte, le
     * terme, le profil, la séparation des tâches). N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerAttribution(AttributionProfilInput demande, Constats constats) {
        if (demande.utilisateurId() == null || userRepository.findById(demande.utilisateurId()).isEmpty()) {
            constats.refuser("utilisateurId", "COMPTE_INTROUVABLE", "Le compte choisi n'existe pas.");
        }
        if (demande.codeProfil() == null || demande.codeProfil().isBlank()
                || profilRepository.findByCodeIgnoreCase(demande.codeProfil().trim()).isEmpty()) {
            constats.refuser("codeProfil", "PROFIL_INTROUVABLE", "Le profil choisi n'existe pas.");
        }
        if (constats.refuse("utilisateurId") || constats.refuse("codeProfil")) {
            return;
        }
        try {
            preparerAttribution(demande.utilisateurId(), demande.codeProfil(), demande.dateFin());
        } catch (ApiException e) {
            String champ = switch (e.getCode()) {
                case "DATE_FIN_PASSEE" -> "dateFin";
                case "PROFIL_INACTIF", "PROFIL_RESERVE_AUX_RACINES", "PROFIL_DEJA_ATTRIBUE", "CONFLIT_SOD" -> "codeProfil";
                default -> "utilisateurId";
            };
            constats.refuser(champ, e.getCode(), e.getMessage());
        }
    }

    /**
     * Règles d'un rattachement, chacune sous son champ : poste et profil
     * existants, puis celles de {@link #preparerRattachement} (profil actif,
     * auteur hors du poste, séparation des tâches). Le profil déjà rattaché
     * relève de la clé certaine de la règle de création. N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerRattachement(RattachementProfilInput demande, Constats constats) {
        if (demande.posteId() == null || posteRepository.findById(demande.posteId()).isEmpty()) {
            constats.refuser("posteId", "POSTE_INTROUVABLE", "Le poste choisi n'existe pas.");
        }
        if (demande.codeProfil() == null || demande.codeProfil().isBlank()
                || profilRepository.findByCodeIgnoreCase(demande.codeProfil().trim()).isEmpty()) {
            constats.refuser("codeProfil", "PROFIL_INTROUVABLE", "Le profil choisi n'existe pas.");
        }
        if (constats.refuse("posteId") || constats.refuse("codeProfil")) {
            return;
        }
        try {
            preparerRattachement(demande.posteId(), demande.codeProfil());
        } catch (ApiException e) {
            if (!"PROFIL_DEJA_RATTACHE".equals(e.getCode())) {
                constats.refuser("AUTO_ATTRIBUTION_INTERDITE".equals(e.getCode()) ? "posteId" : "codeProfil",
                        e.getCode(), e.getMessage());
            }
        }
    }

    /**
     * Exige une permission précise de l'appelant, la même que celle de la route :
     * {@code GET_FULL_USER_INFO} pour lire (profils, affectations, règles et
     * conflits de séparation des tâches), {@code INIT_UPDATE_USER} pour écrire.
     * <p>
     * Ne contrôle rien hors requête authentifiée : le seeder des profils et la
     * revue nocturne des comptes appellent ce service sans session.
     * </p>
     */
    private void exigerPermission(Permissions permission) {
        if (utilsService == null || SecurityContextHolder.getContext().getAuthentication() == null) {
            return;
        }
        utilsService.hasPermission(permission);
    }

    private void evictCacheSafe(UUID userId) {
        if (userManagementEnginePort != null) {
            userManagementEnginePort.evictAuthCache(userId);
        }
    }

    // ==========================================
    // PROFILS FONCTIONNELS & PROPAGATION (CA-REF-025-03 / RG-REF-018)
    // ==========================================

    /**
     * Liste tous les profils fonctionnels actifs du référentiel IAM SODEPA.
     *
     * @return Liste triée par code des entités {@link ProfilFonctionnelEntity}.
     */
    @Transactional(readOnly = true)
    public List<ProfilFonctionnelEntity> listerProfilsFonctionnels() {
        exigerPermission(Permissions.GET_FULL_USER_INFO);
        return profilRepository.findByActifTrueOrderByCodeAsc();
    }

    /** Types d'incompatibilité que le contrôle SoD sait lire. */
    private static final Set<String> TYPES_INCOMPATIBILITE = Set.of("PERMISSION_VS_PERMISSION", "PROFIL_VS_PROFIL");

    /**
     * Contrôle la création ou modification d'un profil fonctionnel avant soumission
     * et à la validation du workflow (#217, CRIT-01) :
     * <ul>
     *   <li>interdiction d'auto-élévation : un utilisateur porteur du profil (directement, par un poste
     *       qu'il occupe ou par un poste reçu en délégation, #221) ne peut ni proposer ni valider sa modification ;</li>
     *   <li>contrôle SoD interne du profil ;</li>
     *   <li>contrôle SoD croisé sur tous les porteurs directs, titulaires de postes rattachés et leurs délégataires.</li>
     * </ul>
     *
     * @return le profil existant s'il s'agit d'une mise à jour (résolu uniquement par code)
     */
    @Transactional(readOnly = true)
    public Optional<ProfilFonctionnelEntity> controlerProfilFonctionnel(ProfilFonctionnelEntity input) {
        if (input == null || input.getCode() == null || input.getCode().isBlank()) {
            throw new RequeteInvalideException("CODE_PROFIL_OBLIGATOIRE", "Le code du profil fonctionnel est obligatoire.");
        }
        if (input.getLibelle() == null || input.getLibelle().isBlank()) {
            throw new RequeteInvalideException("LIBELLE_PROFIL_OBLIGATOIRE", "Le libellé du profil fonctionnel est obligatoire.");
        }
        String normalizedCode = input.getCode().trim().toUpperCase(Locale.ROOT);
        Optional<ProfilFonctionnelEntity> existantOpt = profilRepository.findByCodeIgnoreCase(normalizedCode);

        // CRIT-01 : bloquer toute auto-élévation sur un profil porté par l'appelant (directement, par poste ou délégation)
        UUID acteurId = utilsService != null ? utilsService.getCurrentUserIdOrNull() : null;
        if (acteurId != null) {
            boolean porteDirectement = affectationProfilRepository != null
                    && affectationProfilRepository.findByUtilisateurIdAndActifTrue(acteurId).stream()
                            .anyMatch(a -> a.getProfil() != null && normalizedCode.equalsIgnoreCase(a.getProfil().getCode()));
            boolean porteParPoste = codesProfilsDesPostesOccupes(acteurId).contains(normalizedCode);
            if (porteDirectement || porteParPoste) {
                throw new ConflitMetierException("AUTO_ELEVATION_PROFIL_INTERDITE",
                        "Vous êtes porteur du profil " + normalizedCode
                                + " : vous ne pouvez ni proposer ni valider sa modification.");
            }
        }

        ProfilFonctionnelEntity candidat = ProfilFonctionnelEntity.builder()
                .code(normalizedCode)
                .libelle(input.getLibelle().trim())
                .description(input.getDescription())
                .plafondEngagementFcfa(input.getPlafondEngagementFcfa())
                .mfaRequis(input.isMfaRequis())
                .permissions(input.getPermissions() != null ? new HashSet<>(input.getPermissions()) : new HashSet<>())
                .actif(true)
                .build();

        verifierAbsenceConflitSodInterneProfil(candidat);

        // CRIT-01 : contrôle SoD croisé sur les porteurs existants (directs + titulaires de postes)
        if (existantOpt.isPresent()) {
            verifierModificationProfilConformeSodPorteurs(existantOpt.get(), candidat);
        }

        return existantOpt;
    }

    /**
     * Contrôle SoD croisé d'une modification de profil (#217, #221) : aucun
     * poste rattaché, et aucune personne qui tient le profil (porteur nommé,
     * titulaire d'un poste rattaché, délégataire d'un tel titulaire), ne doit
     * y gagner un cumul interdit qu'il n'avait pas.
     * <p>
     * L'état « après » se calcule sans l'ancienne version du profil : les
     * permissions qu'il perd ne comptent plus. Sinon, remplacer une permission
     * X par une permission Y incompatible avec X serait refusé, alors que
     * personne ne cumulerait X et Y.
     * </p>
     */
    private void verifierModificationProfilConformeSodPorteurs(
            ProfilFonctionnelEntity existant,
            ProfilFonctionnelEntity candidat) {
        if (existant.getId() == null) {
            return;
        }
        Set<String> permsProposees = noms(candidat.getPermissions());
        Map<UUID, UtilisateurEntity> personnes = new LinkedHashMap<>();
        if (affectationProfilRepository != null && userRepository != null) {
            for (AffectationProfilUtilisateurEntity aff : affectationProfilRepository.findByProfilIdAndActifTrue(existant.getId())) {
                userRepository.findById(aff.getUtilisateurId()).ifPresent(u -> personnes.putIfAbsent(u.getId(), u));
            }
        }
        if (profilPosteRepository != null && affectationPosteRepository != null && posteRepository != null) {
            List<UtilisateurEntity> titulaires = new ArrayList<>();
            for (ProfilPosteEntity rattachement : profilPosteRepository.findByProfilId(existant.getId())) {
                posteRepository.findById(rattachement.getPosteId()).ifPresent(poste -> {
                    verifierPosteApresModification(poste, existant, candidat);
                    titulaires.addAll(titulairesEnCours(poste.getId()));
                });
            }
            titulaires.forEach(u -> personnes.putIfAbsent(u.getId(), u));
            delegatairesDe(titulaires).forEach(u -> personnes.putIfAbsent(u.getId(), u));
        }
        for (UtilisateurEntity personne : personnes.values()) {
            Set<String> codes = codesProfilsDe(personne.getId());
            Set<String> permsApres = new HashSet<>(permsProposees);
            if (userManagementEnginePort != null) {
                userManagementEnginePort.resolveEffectivePermissionsSansProfil(personne.getId(), existant.getId())
                        .forEach(p -> permsApres.add(p.name()));
            }
            verifierAucunNouveauConflitSod(personne.getUsername(), codes, permissionsEffectives(personne.getId()),
                    codes, permsApres, candidat.getCode());
        }
    }

    /**
     * Un poste auquel le profil modifié est rattaché : ses permissions propres
     * et celles de ses autres profils, plus l'ancienne puis la nouvelle version
     * du profil.
     */
    private void verifierPosteApresModification(PosteEntity poste, ProfilFonctionnelEntity existant,
                                                ProfilFonctionnelEntity candidat) {
        Set<String> codes = new HashSet<>();
        Set<String> permsSansLeProfil = new HashSet<>(noms(poste.getPermissions()));
        for (ProfilPosteEntity rattachement : profilPosteRepository.findByPosteId(poste.getId())) {
            ProfilFonctionnelEntity profil = rattachement.getProfil();
            if (profil == null || !profil.isActif()) {
                continue;
            }
            codes.add(profil.getCode().toUpperCase(Locale.ROOT));
            if (!existant.getId().equals(profil.getId())) {
                permsSansLeProfil.addAll(noms(profil.getPermissions()));
            }
        }
        Set<String> permsAvant = new HashSet<>(permsSansLeProfil);
        if (existant.isActif()) {
            permsAvant.addAll(noms(existant.getPermissions()));
        }
        Set<String> permsApres = new HashSet<>(permsSansLeProfil);
        permsApres.addAll(noms(candidat.getPermissions()));
        verifierAucunNouveauConflitSod("POSTE:" + poste.getCodePoste(), codes, permsAvant, codes, permsApres,
                candidat.getCode());
    }

    /**
     * Crée ou met à jour un profil fonctionnel après contrôle d'auto-élévation et de matrice SoD
     * (interne et croisée), puis propage MFA et invalide globalement le cache ({@code CA-REF-025-03}, #217).
     * <p>
     * Appelée à la validation du workflow par {@link ProfilsSousControle} (jamais directement par une route).
     * </p>
     */
    @Transactional
    public ProfilFonctionnelEntity creerOuMettreAJourProfil(ProfilFonctionnelEntity input) {
        Optional<ProfilFonctionnelEntity> existantOpt = controlerProfilFonctionnel(input);
        String normalizedCode = input.getCode().trim().toUpperCase(Locale.ROOT);
        ProfilFonctionnelEntity target = existantOpt.orElseGet(ProfilFonctionnelEntity::new);

        target.setCode(normalizedCode);
        target.setLibelle(input.getLibelle().trim());
        target.setDescription(input.getDescription());
        target.setPlafondEngagementFcfa(input.getPlafondEngagementFcfa());
        target.setMfaRequis(input.isMfaRequis());
        target.setPermissions(input.getPermissions() != null ? new HashSet<>(input.getPermissions()) : new HashSet<>());
        target.setActif(true);

        ProfilFonctionnelEntity saved = profilRepository.save(target);

        // Synchronisation MFA sur les porteurs directs
        List<AffectationProfilUtilisateurEntity> porteurs = affectationProfilRepository != null
                ? affectationProfilRepository.findByProfilIdAndActifTrue(saved.getId())
                : List.of();
        for (AffectationProfilUtilisateurEntity aff : porteurs) {
            if (userRepository != null) {
                userRepository.findById(aff.getUtilisateurId()).ifPresent(u -> {
                    if (saved.isMfaRequis() && !u.isMfaActive()) {
                        u.setMfaActive(true);
                        userRepository.save(u);
                    }
                });
            }
        }

        // LOW-02 : synchronisation MFA et invalidation cache pour les titulaires des postes rattachés + délégataires
        int titulairesPostes = 0;
        if (profilPosteRepository != null && affectationPosteRepository != null) {
            for (ProfilPosteEntity rattachement : profilPosteRepository.findByProfilId(saved.getId())) {
                List<AffectationPosteEntity> titulaires =
                        affectationPosteRepository.findByPosteIdAndStatut(rattachement.getPosteId(), StatutAffectation.ACTIF);
                titulairesPostes += titulaires.size();
                synchroniserTitulaires(titulaires, saved);
            }
        }
        evictCacheSafe(null);

        log.info("Profil fonctionnel {} sauvegardé (résolution dynamique active : {} porteurs directs, {} titulaires de postes).",
                saved.getCode(), porteurs.size(), titulairesPostes);
        return saved;
    }

    /**
     * Contrôle un profil créé par un circuit : les règles de
     * {@link #controlerProfilFonctionnel}, et un code encore libre. Un circuit
     * crée, il ne modifie pas un profil existant.
     */
    @Transactional(readOnly = true)
    public void controlerNouveauProfil(ProfilFonctionnelEntity input) {
        if (controlerProfilFonctionnel(input).isPresent()) {
            throw new ConflitMetierException("CODE_PROFIL_EXISTANT",
                    "Le profil fonctionnel " + input.getCode().trim().toUpperCase(Locale.ROOT) + " existe déjà.");
        }
    }

    /** Crée un profil fonctionnel au terme d'un circuit de validation ; un code existant est refusé. */
    @Transactional
    public ProfilFonctionnelEntity creerProfilDepuisCircuit(ProfilFonctionnelEntity input) {
        input.setCode(codeDeNouveauProfil(input.getCode()));
        controlerNouveauProfil(input);
        return creerOuMettreAJourProfil(input);
    }

    // ==========================================
    // AFFECTATION DE PROFIL MULTIDIMENSIONNELLE & CONTRÔLE SOD (CA-REF-025-01 & CA-REF-027-01)
    // ==========================================

    /**
     * Contrôle une demande d'attribution avant sa soumission au maker-checker
     * (#208) : les règles de {@link #affecterProfilAUtilisateur} sont vérifiées
     * sans rien enregistrer, pour qu'une demande vouée au refus ne parte pas.
     *
     * @throws ConflitMetierException si le demandeur vise son propre compte ou si une règle refuse le profil
     */
    @Transactional(readOnly = true)
    public void controlerAttribution(UUID utilisateurId, String codeProfil, LocalDate dateFin) {
        preparerAttribution(utilisateurId, codeProfil, dateFin);
    }

    /**
     * Attribue un profil fonctionnel à un compte hors employé, sur un périmètre
     * multidimensionnel, après vérification bloquante de la matrice de séparation
     * des tâches ({@code CA-REF-025-01} &amp; {@code CA-REF-027-01}).
     * <p>
     * Appelée à la validation de la demande (#208), jamais directement par une
     * route : les règles sont rejouées, car le compte, le profil ou les droits du
     * compte ont pu changer depuis la soumission. L'appelant est alors le
     * valideur, qui ne peut pas être le bénéficiaire. Le droit de décider est
     * contrôlé par {@link ProfilsSousControle}.
     * </p>
     *
     * @param utilisateurId            compte bénéficiaire
     * @param codeProfil               code du profil à attribuer
     * @param uniteOrganisationnelleId périmètre d'unité organisationnelle (optionnel)
     * @param codeMagasinOuSite        périmètre de site ou magasin (optionnel)
     * @param exerciceAutorise         millésime d'exercice autorisé (optionnel)
     * @param dateFin                  terme demandé ; sans terme, ou au-delà, la fin d'accès du compte
     * @return l'attribution créée
     * @throws ConflitMetierException {@code CONFLIT_SOD} si le cumul avec les droits existants enfreint la matrice SoD
     */
    @Transactional
    public AffectationProfilUtilisateurEntity affecterProfilAUtilisateur(
            UUID utilisateurId,
            String codeProfil,
            UUID uniteOrganisationnelleId,
            String codeMagasinOuSite,
            Integer exerciceAutorise,
            LocalDate dateFin) {
        AttributionPreparee preparee = preparerAttribution(utilisateurId, codeProfil, dateFin);
        UtilisateurEntity user = preparee.compte();
        ProfilFonctionnelEntity nouveauProfil = preparee.profil();

        AffectationProfilUtilisateurEntity affectation = AffectationProfilUtilisateurEntity.builder()
                .utilisateurId(utilisateurId)
                .profil(nouveauProfil)
                .uniteOrganisationnelleId(uniteOrganisationnelleId != null ? uniteOrganisationnelleId : user.getUniteOrganisationnelleId())
                .codeMagasinOuSite(codeMagasinOuSite)
                .exerciceAutorise(exerciceAutorise)
                .plafondSpecifiqueFcfa(nouveauProfil.getPlafondEngagementFcfa())
                .dateDebut(LocalDate.now())
                .dateFin(preparee.dateFin())
                .actif(true)
                .build();
        affectation = affectationProfilRepository.save(affectation);

        // Synchronisation du MFA sans figer les droits du profil dans le compte (résolution dynamique dans UserManagementEngine)
        if (nouveauProfil.isMfaRequis() && !user.isMfaActive()) {
            user.setMfaActive(true);
            userRepository.save(user);
        }
        evictCacheSafe(utilisateurId);

        return affectation;
    }

    /**
     * Attribue un profil au terme d'un circuit de validation. La session est
     * alors celle du dernier valideur : la personne qui a saisi l'attribution
     * est contrôlée ici, en plus, pour qu'elle ne se vise pas elle-même.
     *
     * @param makerId compte qui a saisi l'attribution
     */
    @Transactional
    public AffectationProfilUtilisateurEntity affecterProfilDepuisCircuit(
            UUID utilisateurId, String codeProfil, UUID uniteOrganisationnelleId, String codeMagasinOuSite,
            Integer exerciceAutorise, LocalDate dateFin, UUID makerId) {
        if (makerId != null && makerId.equals(utilisateurId)) {
            throw new ConflitMetierException("AUTO_ATTRIBUTION_INTERDITE",
                    "La personne qui a saisi cette attribution en est la bénéficiaire : un autre administrateur doit la saisir.");
        }
        return affecterProfilAUtilisateur(utilisateurId, codeProfil, uniteOrganisationnelleId, codeMagasinOuSite,
                exerciceAutorise, dateFin);
    }

    /** Compte, profil et terme d'une attribution qui a passé toutes les règles. */
    private record AttributionPreparee(UtilisateurEntity compte, ProfilFonctionnelEntity profil, LocalDate dateFin) {
    }

    /**
     * Règles d'une attribution, communes à la soumission et à la validation :
     * personne ne s'attribue un profil, le compte doit pouvoir le recevoir
     * (nature, activité, fin d'accès), il ne l'a pas déjà, et le cumul respecte
     * la matrice de séparation des tâches.
     */
    private AttributionPreparee preparerAttribution(UUID utilisateurId, String codeProfil, LocalDate dateFinDemandee) {
        UUID acteurId = utilsService != null ? utilsService.getCurrentUserIdOrNull() : null;
        if (acteurId != null && acteurId.equals(utilisateurId)) {
            throw new ConflitMetierException("AUTO_ATTRIBUTION_INTERDITE",
                    "Vous ne pouvez pas vous attribuer un profil : un autre administrateur doit le faire.");
        }

        UtilisateurEntity user = userRepository.findById(utilisateurId)
                .orElseThrow(() -> new RessourceIntrouvableException("Utilisateur introuvable : " + utilisateurId + "."));
        ProfilFonctionnelEntity nouveauProfil = profilRepository.findByCodeIgnoreCase(codeProfil == null ? "" : codeProfil.trim())
                .orElseThrow(() -> new RessourceIntrouvableException("Profil fonctionnel introuvable : " + codeProfil + "."));
        exigerProfilAttribuable(user, nouveauProfil);

        LocalDate today = LocalDate.now();
        if (user.getFinAcces() != null && user.getFinAcces().isBefore(today)) {
            throw new ConflitMetierException("FIN_ACCES_ECHUE",
                    "L'accès du compte " + user.getUsername() + " a pris fin le " + user.getFinAcces() + " : il ne reçoit plus de profil.");
        }
        if (dateFinDemandee != null && dateFinDemandee.isBefore(today)) {
            throw new RequeteInvalideException("DATE_FIN_PASSEE", "La date de fin du profil est déjà passée.");
        }
        // Le profil ne survit pas au compte : sans terme demandé, ou au-delà, il court jusqu'à la fin d'accès.
        LocalDate dateFin = dateFinDemandee == null
                || (user.getFinAcces() != null && dateFinDemandee.isAfter(user.getFinAcces()))
                ? user.getFinAcces()
                : dateFinDemandee;

        List<AffectationProfilUtilisateurEntity> affectationsActuelles =
                affectationProfilRepository.findByUtilisateurIdAndActifTrue(utilisateurId).stream()
                        .filter(a -> (a.getDateFin() == null || !a.getDateFin().isBefore(today)))
                        .toList();
        if (affectationsActuelles.stream().anyMatch(a -> nouveauProfil.getCode().equalsIgnoreCase(a.getProfil().getCode()))) {
            throw new ConflitMetierException("PROFIL_DEJA_ATTRIBUE",
                    "Le compte " + user.getUsername() + " a déjà le profil " + nouveauProfil.getCode() + ".");
        }

        // Matrice SoD (CA-REF-027-01 / RG-REF-021, 022, 027)
        Set<String> codesProfilsCumules = affectationsActuelles.stream()
                .map(a -> a.getProfil().getCode().toUpperCase())
                .collect(Collectors.toSet());
        codesProfilsCumules.addAll(codesProfilsDesPostesOccupes(utilisateurId));
        codesProfilsCumules.add(nouveauProfil.getCode().toUpperCase());

        Set<String> permissionsCumulees = new HashSet<>();
        if (userManagementEnginePort != null) {
            userManagementEnginePort.resolveEffectivePermissions(utilisateurId)
                    .forEach(p -> permissionsCumulees.add(p.name()));
        }
        affectationsActuelles.forEach(a -> a.getProfil().getPermissions().forEach(p -> permissionsCumulees.add(p.name())));
        nouveauProfil.getPermissions().forEach(p -> permissionsCumulees.add(p.name()));

        verifierConformiteMatriceSod(user.getUsername(), codesProfilsCumules, permissionsCumulees);
        return new AttributionPreparee(user, nouveauProfil, dateFin);
    }

    /**
     * Seul un compte hors employé reçoit un profil (RG-HAB-005, RG-HAB-006) :
     * l'employé reçoit ses droits de son poste, et un profil attribué à son
     * compte lui resterait après un changement de poste. Le profil
     * « Administration initiale » ne va qu'aux comptes racines.
     */
    private static void exigerProfilAttribuable(UtilisateurEntity compte, ProfilFonctionnelEntity profil) {
        if (compte.estCompteEmploye()) {
            throw new ConflitMetierException("PROFIL_SUR_COMPTE_EMPLOYE",
                    "Le compte d'un employé reçoit ses droits de son poste : on ne lui attribue pas de profil.");
        }
        if (!compte.isActif()) {
            throw new ConflitMetierException("COMPTE_INACTIF",
                    "Le compte " + compte.getUsername() + " est désactivé : il ne reçoit pas de profil.");
        }
        if (!profil.isActif()) {
            throw new ConflitMetierException("PROFIL_INACTIF",
                    "Le profil " + profil.getCode() + " est désactivé : il ne peut pas être attribué.");
        }
        if (ComptesRacines.CODE_PROFIL.equalsIgnoreCase(profil.getCode()) && !compte.estCompteRacine()) {
            throw new ConflitMetierException("PROFIL_RESERVE_AUX_RACINES",
                    "Le profil « Administration initiale » est réservé aux comptes racines.");
        }
    }

    /**
     * Contrôle une demande de retrait avant sa soumission (#208).
     *
     * @return l'attribution visée, active et propre au compte
     * @throws RessourceIntrouvableException si l'attribution n'existe pas, n'est plus active, ou vise un autre compte
     */
    @Transactional(readOnly = true)
    public AffectationProfilUtilisateurEntity controlerRetrait(UUID utilisateurId, UUID affectationId) {
        return attributionActive(utilisateurId, affectationId);
    }

    /**
     * Retire un profil attribué à un compte : l'attribution est close à la date
     * du jour, et le compte perd aussitôt les habilitations qu'elle lui donnait.
     * Appelée à la validation de la demande (#208) ; l'attribution a pu être
     * retirée entre-temps, d'où le contrôle rejoué.
     *
     * @param utilisateurId compte concerné
     * @param affectationId attribution à retirer
     * @throws RessourceIntrouvableException si l'attribution n'existe pas, n'est plus active, ou vise un autre compte
     */
    @Transactional
    public void retirerProfilDUtilisateur(UUID utilisateurId, UUID affectationId) {
        AffectationProfilUtilisateurEntity affectation = attributionActive(utilisateurId, affectationId);
        affectation.setActif(false);
        affectation.setDateFin(LocalDate.now());
        affectationProfilRepository.save(affectation);
        evictCacheSafe(utilisateurId);
        log.info("Profil {} retiré du compte {}.", affectation.getProfil().getCode(), utilisateurId);
    }

    private AffectationProfilUtilisateurEntity attributionActive(UUID utilisateurId, UUID affectationId) {
        return affectationProfilRepository.findById(affectationId)
                .filter(a -> a.isActif() && utilisateurId.equals(a.getUtilisateurId()))
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Aucune attribution de profil active " + affectationId + " pour ce compte."));
    }

    /**
     * Liste les affectations de profils fonctionnels actives pour un utilisateur donné.
     *
     * @param utilisateurId Identifiant UUID de l'utilisateur.
     * @return Liste des affectations actives de l'utilisateur.
     */
    @Transactional(readOnly = true)
    public List<AffectationProfilUtilisateurEntity> listerAffectationsUtilisateur(UUID utilisateurId) {
        exigerPermission(Permissions.GET_FULL_USER_INFO);
        return affectationProfilRepository.findByUtilisateurIdAndActifTrue(utilisateurId);
    }

    // ==========================================
    // PROFILS RATTACHÉS AUX POSTES
    // ==========================================

    /**
     * Liste les profils rattachés à un poste.
     *
     * @param posteId poste consulté
     * @return les rattachements, triés par code de profil
     * @throws RessourceIntrouvableException si le poste n'existe pas
     */
    @Transactional(readOnly = true)
    public List<ProfilPosteResponse> listerProfilsDuPoste(UUID posteId) {
        exigerPermission(Permissions.GET_FULL_USER_INFO);
        chargerPoste(posteId);
        return profilPosteRepository.findByPosteId(posteId).stream()
                .sorted(Comparator.comparing(r -> r.getProfil().getCode()))
                .map(ProfilPosteResponse::depuis)
                .toList();
    }

    /**
     * Contrôle une demande de rattachement avant sa soumission (#208), sans
     * rien enregistrer.
     */
    @Transactional(readOnly = true)
    public void controlerRattachement(UUID posteId, String codeProfil) {
        preparerRattachement(posteId, codeProfil);
    }

    /**
     * Rattache un profil fonctionnel à un poste : tout titulaire actif du poste,
     * présent ou futur, en reçoit les permissions.
     * <p>
     * Le rattachement passe par la matrice de séparation des tâches, au niveau
     * du poste (permissions propres et profils déjà rattachés) et au niveau de
     * chaque titulaire actif (tous ses droits effectifs). N'est refusé que le
     * rattachement qui <em>crée</em> un cumul interdit : un conflit déjà présent
     * (par exemple un poste semé avec toutes les permissions) relève de l'audit
     * des conflits, et bloquer tout rattachement à ce poste ne le corrigerait pas.
     * </p>
     * <p>
     * Appelée à la validation de la demande (#208) et par le peuplement des
     * profils au démarrage, jamais directement par une route. Le titulaire d'un
     * poste ne peut ni demander ni valider un rattachement à son propre poste :
     * ce serait une auto-attribution.
     * </p>
     *
     * @param posteId    poste cible
     * @param codeProfil code du profil à rattacher
     * @return le rattachement créé
     * @throws RessourceIntrouvableException si le poste ou le profil n'existe pas
     * @throws ConflitMetierException        si le profil est inactif, déjà rattaché, ou si l'appelant occupe le poste
     * @throws ConflitMetierException        {@code CONFLIT_SOD} si le rattachement crée un cumul interdit par la matrice SoD
     */
    @Transactional
    public ProfilPosteResponse rattacherProfilAuPoste(UUID posteId, String codeProfil) {
        RattachementPrepare prepare = preparerRattachement(posteId, codeProfil);
        UUID acteurId = utilsService != null ? utilsService.getCurrentUserIdOrNull() : null;
        ProfilPosteEntity rattachement = profilPosteRepository.save(ProfilPosteEntity.builder()
                .posteId(posteId)
                .profil(prepare.profil())
                .dateRattachement(Instant.now())
                .rattachePar(acteurId)
                .build());
        synchroniserTitulaires(prepare.titulaires(), prepare.profil());
        log.info("Profil {} rattaché au poste {} ({} titulaire(s) actif(s)).",
                prepare.profil().getCode(), prepare.poste().getCodePoste(), prepare.titulaires().size());
        return ProfilPosteResponse.depuis(rattachement);
    }

    /**
     * Rattache un profil à un poste au terme d'un circuit de validation. La
     * session est celle du dernier valideur : la personne qui a saisi le
     * rattachement est contrôlée ici, en plus, pour qu'elle n'occupe pas le poste.
     *
     * @param makerId compte qui a saisi le rattachement
     */
    @Transactional
    public ProfilPosteResponse rattacherProfilDepuisCircuit(UUID posteId, String codeProfil, UUID makerId) {
        boolean saisiParUnTitulaire = makerId != null
                && affectationPosteRepository.findByPosteIdAndStatut(posteId, StatutAffectation.ACTIF).stream()
                        .anyMatch(a -> a.compte() != null && makerId.equals(a.compte().getId()));
        if (saisiParUnTitulaire) {
            throw new ConflitMetierException("AUTO_ATTRIBUTION_INTERDITE",
                    "La personne qui a saisi ce rattachement occupe le poste : un autre administrateur doit le saisir.");
        }
        return rattacherProfilAuPoste(posteId, codeProfil);
    }

    /** Poste, profil et titulaires d'un rattachement qui a passé toutes les règles. */
    private record RattachementPrepare(PosteEntity poste, ProfilFonctionnelEntity profil, List<AffectationPosteEntity> titulaires) {
    }

    private RattachementPrepare preparerRattachement(UUID posteId, String codeProfil) {
        PosteEntity poste = chargerPoste(posteId);
        ProfilFonctionnelEntity profil = profilRepository.findByCodeIgnoreCase(codeProfil == null ? "" : codeProfil.trim())
                .orElseThrow(() -> new RessourceIntrouvableException("Profil fonctionnel introuvable : " + codeProfil + "."));
        if (!profil.isActif()) {
            throw new ConflitMetierException("PROFIL_INACTIF",
                    "Le profil " + profil.getCode() + " est désactivé : il ne peut pas être rattaché à un poste.");
        }
        if (profilPosteRepository.findByPosteIdAndProfilCodeIgnoreCase(posteId, profil.getCode()).isPresent()) {
            throw new ConflitMetierException("PROFIL_DEJA_RATTACHE",
                    "Le profil " + profil.getCode() + " est déjà rattaché au poste " + poste.getCodePoste() + ".");
        }

        List<AffectationPosteEntity> titulaires = affectationPosteRepository.findByPosteIdAndStatut(posteId, StatutAffectation.ACTIF);
        UUID acteurId = utilsService != null ? utilsService.getCurrentUserIdOrNull() : null;
        if (acteurId != null && titulaires.stream().anyMatch(a -> a.compte() != null && acteurId.equals(a.compte().getId()))) {
            throw new ConflitMetierException("AUTO_ATTRIBUTION_INTERDITE",
                    "Vous occupez le poste " + poste.getCodePoste() + " : un autre administrateur doit y rattacher ce profil.");
        }

        verifierRattachementConformeSod(poste, profil, titulaires);
        return new RattachementPrepare(poste, profil, titulaires);
    }

    /**
     * Contrôle une demande de détachement avant sa soumission (#208).
     *
     * @return le rattachement visé
     * @throws RessourceIntrouvableException si le poste n'existe pas ou si le profil n'y est pas rattaché
     */
    @Transactional(readOnly = true)
    public ProfilPosteEntity controlerDetachement(UUID posteId, String codeProfil) {
        return rattachementExistant(posteId, codeProfil);
    }

    /**
     * Détache un profil d'un poste. Les titulaires perdent aussitôt les
     * permissions qu'ils ne tenaient que de ce profil. Appelée à la validation
     * de la demande (#208).
     *
     * @param posteId    poste concerné
     * @param codeProfil code du profil à détacher
     * @throws RessourceIntrouvableException si le poste n'existe pas ou si le profil n'y est pas rattaché
     */
    @Transactional
    public void detacherProfilDuPoste(UUID posteId, String codeProfil) {
        ProfilPosteEntity rattachement = rattachementExistant(posteId, codeProfil);
        profilPosteRepository.delete(rattachement);
        // Délégataires compris : le cache entier est invalidé, il ne vit que quelques secondes.
        evictCacheSafe(null);
        log.info("Profil {} détaché du poste {}.", rattachement.getProfil().getCode(), posteId);
    }

    private ProfilPosteEntity rattachementExistant(UUID posteId, String codeProfil) {
        PosteEntity poste = chargerPoste(posteId);
        return profilPosteRepository.findByPosteIdAndProfilCodeIgnoreCase(posteId, codeProfil)
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Le profil " + codeProfil + " n'est pas rattaché au poste " + poste.getCodePoste() + "."));
    }

    private PosteEntity chargerPoste(UUID posteId) {
        return posteRepository.findById(posteId)
                .orElseThrow(() -> new RessourceIntrouvableException("Poste introuvable : " + posteId + "."));
    }

    /**
     * Codes des profils rattachés aux postes qu'un utilisateur occupe
     * aujourd'hui, ou qu'il reçoit par une délégation en cours (#221) : le
     * délégataire tient alors les droits du poste du délégant. Ils comptent
     * dans les règles « profil contre profil » et dans l'interdiction
     * d'auto-élévation, au même titre que les profils attribués nommément.
     */
    private Set<String> codesProfilsDesPostesOccupes(UUID utilisateurId) {
        if (affectationPosteRepository == null || profilPosteRepository == null) {
            return Set.of();
        }
        Set<UUID> posteIds = new HashSet<>(postesEnCours(utilisateurId));
        if (delegationPouvoirRepository != null) {
            for (DelegationPouvoirEntity delegation : delegationsEnCours(
                    delegationPouvoirRepository.findByDelegataireIdAndStatut(utilisateurId, StatutDelegation.ACTIVE))) {
                if (delegation.getDelegant() != null && delegation.getDelegant().getId() != null) {
                    posteIds.addAll(postesEnCours(delegation.getDelegant().getId()));
                }
            }
        }
        if (posteIds.isEmpty()) {
            return Set.of();
        }
        return profilPosteRepository.findByPosteIdIn(posteIds).stream()
                .filter(r -> r.getProfil() != null && r.getProfil().isActif())
                .map(r -> r.getProfil().getCode().toUpperCase())
                .collect(Collectors.toSet());
    }

    /** Postes qu'un utilisateur occupe aujourd'hui, par une affectation active dans sa fenêtre. */
    private Set<UUID> postesEnCours(UUID utilisateurId) {
        return affectationPosteRepository.findByEmployeUtilisateurIdAndStatut(utilisateurId, StatutAffectation.ACTIF).stream()
                .filter(IamGouvernanceService::enCours)
                .filter(a -> a.getPoste() != null && a.getPoste().getId() != null)
                .map(a -> a.getPoste().getId())
                .collect(Collectors.toSet());
    }

    /** Comptes des titulaires d'un poste aujourd'hui. */
    private List<UtilisateurEntity> titulairesEnCours(UUID posteId) {
        return affectationPosteRepository.findByPosteIdAndStatut(posteId, StatutAffectation.ACTIF).stream()
                .filter(IamGouvernanceService::enCours)
                .map(AffectationPosteEntity::compte)
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * Délégataires en cours de ces titulaires, qui ne sont pas eux-mêmes
     * titulaires : ils reçoivent les postes du délégant, et donc ses profils
     * de poste (#221).
     */
    private List<UtilisateurEntity> delegatairesDe(Collection<UtilisateurEntity> titulaires) {
        if (delegationPouvoirRepository == null) {
            return List.of();
        }
        Set<UUID> dejaComptes = titulaires.stream().map(UtilisateurEntity::getId).collect(Collectors.toSet());
        Map<UUID, UtilisateurEntity> delegataires = new LinkedHashMap<>();
        for (UtilisateurEntity titulaire : titulaires) {
            for (DelegationPouvoirEntity delegation : delegationsEnCours(
                    delegationPouvoirRepository.findByDelegantIdAndStatut(titulaire.getId(), StatutDelegation.ACTIVE))) {
                UtilisateurEntity delegataire = delegation.getDelegataire();
                if (delegataire != null && !dejaComptes.contains(delegataire.getId())) {
                    delegataires.putIfAbsent(delegataire.getId(), delegataire);
                }
            }
        }
        return List.copyOf(delegataires.values());
    }

    /** Profils d'une personne : attributions nommées actives, profils des postes occupés ou reçus en délégation. */
    private Set<String> codesProfilsDe(UUID utilisateurId) {
        Set<String> codes = new HashSet<>();
        if (affectationProfilRepository != null) {
            affectationProfilRepository.findByUtilisateurIdAndActifTrue(utilisateurId).stream()
                    .filter(a -> a.getProfil() != null)
                    .map(a -> a.getProfil().getCode().toUpperCase(Locale.ROOT))
                    .forEach(codes::add);
        }
        codes.addAll(codesProfilsDesPostesOccupes(utilisateurId));
        return codes;
    }

    private Set<String> permissionsEffectives(UUID utilisateurId) {
        Set<String> permissions = new HashSet<>();
        if (userManagementEnginePort != null) {
            userManagementEnginePort.resolveEffectivePermissions(utilisateurId).forEach(p -> permissions.add(p.name()));
        }
        return permissions;
    }

    private static Set<String> noms(Collection<Permissions> permissions) {
        return permissions == null ? new HashSet<>()
                : permissions.stream().filter(Objects::nonNull).map(Enum::name).collect(Collectors.toCollection(HashSet::new));
    }

    /**
     * Nombre de personnes qui tiennent un profil, ce que le valideur d'une
     * modification doit mesurer avant de l'approuver (#221). Chacune n'est
     * comptée qu'une fois, à son premier titre : porteur nommé, titulaire d'un
     * poste rattaché, puis délégataire d'un tel titulaire.
     *
     * @param porteursDirects  comptes hors employé qui portent le profil nommément
     * @param titulairesPostes employés qui occupent aujourd'hui un poste auquel le profil est rattaché
     * @param delegataires     employés qui le reçoivent par une délégation en cours d'un titulaire
     */
    public record PorteursProfil(int porteursDirects, int titulairesPostes, int delegataires) {

        /** Profil qui n'existe pas encore, ou que personne ne tient. */
        public static final PorteursProfil AUCUN = new PorteursProfil(0, 0, 0);
    }

    /**
     * Compte les porteurs d'un profil (#221). Aucun contrôle d'habilitation :
     * l'appelant, la file des demandes à valider, a contrôlé le sien.
     *
     * @param profilId profil en vigueur ; {@code null} pour un profil à créer
     */
    @Transactional(readOnly = true)
    public PorteursProfil porteursDuProfil(UUID profilId) {
        if (profilId == null || affectationProfilRepository == null) {
            return PorteursProfil.AUCUN;
        }
        Set<UUID> directs = affectationProfilRepository.findByProfilIdAndActifTrue(profilId).stream()
                .map(AffectationProfilUtilisateurEntity::getUtilisateurId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, UtilisateurEntity> titulaires = new LinkedHashMap<>();
        if (profilPosteRepository != null && affectationPosteRepository != null) {
            for (ProfilPosteEntity rattachement : profilPosteRepository.findByProfilId(profilId)) {
                titulairesEnCours(rattachement.getPosteId()).forEach(u -> titulaires.putIfAbsent(u.getId(), u));
            }
        }
        Set<UUID> delegataires = delegatairesDe(titulaires.values()).stream()
                .map(UtilisateurEntity::getId)
                .collect(Collectors.toCollection(HashSet::new));
        Set<UUID> titulairesNonComptes = new HashSet<>(titulaires.keySet());
        titulairesNonComptes.removeAll(directs);
        delegataires.removeAll(directs);
        return new PorteursProfil(directs.size(), titulairesNonComptes.size(), delegataires.size());
    }

    /** Une affectation active compte dans sa fenêtre de dates, bornes comprises. */
    private static boolean enCours(AffectationPosteEntity affectation) {
        LocalDate today = LocalDate.now();
        return (affectation.getDateDebut() == null || !affectation.getDateDebut().isAfter(today))
                && (affectation.getDateFin() == null || !affectation.getDateFin().isBefore(today));
    }

    /**
     * Délégations actives dans leur fenêtre, comme les lit le calcul des droits
     * ({@code UserManagementEngine}) : une délégation programmée ou échue ne
     * transmet rien.
     */
    private static List<DelegationPouvoirEntity> delegationsEnCours(List<DelegationPouvoirEntity> delegations) {
        Instant maintenant = Instant.now();
        return delegations.stream()
                .filter(d -> d.getDateDebut() == null || !d.getDateDebut().isAfter(maintenant))
                .filter(d -> d.getDateFin() == null || !d.getDateFin().isBefore(maintenant))
                .toList();
    }

    private void verifierRattachementConformeSod(PosteEntity poste, ProfilFonctionnelEntity profil,
                                                 List<AffectationPosteEntity> titulaires) {
        Set<String> codesAvant = new HashSet<>();
        Set<String> permsAvant = new HashSet<>();
        if (poste.getPermissions() != null) {
            poste.getPermissions().forEach(p -> permsAvant.add(p.name()));
        }
        for (ProfilPosteEntity existant : profilPosteRepository.findByPosteId(poste.getId())) {
            if (existant.getProfil() != null && existant.getProfil().isActif()) {
                codesAvant.add(existant.getProfil().getCode().toUpperCase());
                existant.getProfil().getPermissions().forEach(p -> permsAvant.add(p.name()));
            }
        }
        verifierAucunNouveauConflitSod("POSTE:" + poste.getCodePoste(), codesAvant, permsAvant, profil);

        // Titulaires, puis leurs délégataires en cours (#221) : eux aussi reçoivent le profil.
        List<UtilisateurEntity> comptesTitulaires = titulaires.stream()
                .map(AffectationPosteEntity::compte)
                .filter(Objects::nonNull)
                .toList();
        List<UtilisateurEntity> personnes = new ArrayList<>(comptesTitulaires);
        personnes.addAll(delegatairesDe(comptesTitulaires));
        for (UtilisateurEntity personne : personnes) {
            verifierAucunNouveauConflitSod(personne.getUsername(), codesProfilsDe(personne.getId()),
                    permissionsEffectives(personne.getId()), profil);
        }
    }

    /**
     * Refuse l'ajout d'un profil s'il fait apparaître un cumul interdit qui
     * n'existait pas avant lui.
     */
    private void verifierAucunNouveauConflitSod(String cible, Set<String> codesAvant, Set<String> permsAvant,
                                                ProfilFonctionnelEntity ajout) {
        Set<String> codesApres = new HashSet<>(codesAvant);
        codesApres.add(ajout.getCode().toUpperCase());
        Set<String> permsApres = new HashSet<>(permsAvant);
        permsApres.addAll(noms(ajout.getPermissions()));
        verifierAucunNouveauConflitSod(cible, codesAvant, permsAvant, codesApres, permsApres, ajout.getCode());
    }

    /**
     * Refuse un changement qui fait apparaître un cumul interdit absent avant
     * lui. Un conflit déjà présent relève de l'audit des conflits : le
     * refuser ici bloquerait toute écriture sans le corriger.
     *
     * @param codeProfil profil ajouté ou modifié, cité dans le refus
     * @throws ConflitMetierException {@code CONFLIT_SOD}, avec la règle, la cible et les deux éléments
     */
    private void verifierAucunNouveauConflitSod(String cible, Set<String> codesAvant, Set<String> permsAvant,
                                                Set<String> codesApres, Set<String> permsApres, String codeProfil) {
        for (RegleSodEntity r : regleSodRepository.findByActifTrueOrderByCodeRegleAsc()) {
            if (!r.isBloquant() || r.getElementA() == null || r.getElementB() == null) {
                continue;
            }
            boolean parProfil = "PROFIL_VS_PROFIL".equalsIgnoreCase(r.getTypeIncompatibilite());
            Set<String> avant = parProfil ? codesAvant : permsAvant;
            Set<String> apres = parProfil ? codesApres : permsApres;
            String a = r.getElementA().toUpperCase();
            String b = r.getElementB().toUpperCase();
            boolean conflitAvant = avant.contains(a) && avant.contains(b);
            boolean conflitApres = apres.contains(a) && apres.contains(b);
            if (conflitApres && !conflitAvant) {
                throw conflitSod(r, cible, codeProfil);
            }
        }
    }

    /**
     * Refus d'un cumul interdit (#221) : un 409 que le front sait lire, avec
     * la règle, la personne ou le poste concerné et les deux éléments
     * incompatibles dans {@code details}.
     */
    private static ConflitMetierException conflitSod(RegleSodEntity r, String cible, String codeProfil) {
        String a = r.getElementA().toUpperCase();
        String b = r.getElementB().toUpperCase();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("regle", r.getCodeRegle());
        if (r.getRegleGestionRef() != null) {
            details.put("regleGestionRef", r.getRegleGestionRef());
        }
        details.put("cible", cible);
        details.put("elementA", a);
        details.put("elementB", b);
        if (codeProfil != null) {
            details.put("profil", codeProfil);
        }
        if (r.getRisqueMetier() != null) {
            details.put("risque", r.getRisqueMetier());
        }
        String cause = codeProfil != null
                ? "le profil " + codeProfil + " ferait cumuler " + a + " et " + b
                : "impossible de cumuler " + a + " et " + b;
        return new ConflitMetierException("CONFLIT_SOD",
                "Séparation des tâches (" + r.getCodeRegle() + ") sur " + cible + " : " + cause + "."
                        + (r.getRisqueMetier() != null ? " Risque : " + r.getRisqueMetier() : ""),
                details);
    }

    /** Active le MFA exigé par le profil chez les titulaires et invalide le cache des droits. */
    private void synchroniserTitulaires(List<AffectationPosteEntity> titulaires, ProfilFonctionnelEntity profil) {
        for (AffectationPosteEntity affectation : titulaires) {
            UtilisateurEntity titulaire = affectation.compte();
            if (titulaire != null && profil.isMfaRequis() && !titulaire.isMfaActive()) {
                titulaire.setMfaActive(true);
                userRepository.save(titulaire);
            }
        }
        evictCacheSafe(null);
    }

    // ==========================================
    // MATRICE DE SÉPARATION DES TÂCHES (SOD — CA-REF-027-01 & 02)
    // ==========================================

    /**
     * Liste toutes les règles actives de la matrice de Séparation des Tâches (SoD).
     *
     * @return Liste triée par code des règles {@link RegleSodEntity}.
     */
    @Transactional(readOnly = true)
    public List<RegleSodEntity> listerReglesSod() {
        exigerPermission(Permissions.GET_FULL_USER_INFO);
        return regleSodRepository.findByActifTrueOrderByCodeRegleAsc();
    }

    /**
     * Contrôle la création ou mise à jour d'une règle SoD avant soumission et à la validation
     * du workflow (#217, HIGH-01 ; #221) :
     * <ul>
     *   <li>code, libellé et éléments obligatoires, type d'incompatibilité connu ;</li>
     *   <li>une règle socle ({@link RegleSodEntity#isSocle()}) garde son type, ses éléments et son
     *       caractère bloquant : seuls son libellé, sa référence et son risque se modifient ;</li>
     *   <li>une règle bloquante ne redevient pas non bloquante.</li>
     * </ul>
     */
    @Transactional(readOnly = true)
    public Optional<RegleSodEntity> controlerRegleSod(RegleSodEntity input) {
        if (input == null || input.getCodeRegle() == null || input.getCodeRegle().isBlank()) {
            throw new RequeteInvalideException("CODE_REGLE_SOD_OBLIGATOIRE", "Le code de la règle SoD est obligatoire.");
        }
        if (input.getLibelle() == null || input.getLibelle().isBlank()) {
            throw new RequeteInvalideException("LIBELLE_REGLE_SOD_OBLIGATOIRE", "Le libellé de la règle SoD est obligatoire.");
        }
        if (input.getElementA() == null || input.getElementA().isBlank()
                || input.getElementB() == null || input.getElementB().isBlank()) {
            throw new RequeteInvalideException("ELEMENTS_REGLE_SOD_OBLIGATOIRES",
                    "Les éléments A et B de la règle SoD sont obligatoires.");
        }
        String type = typeIncompatibilite(input.getTypeIncompatibilite());
        if (!TYPES_INCOMPATIBILITE.contains(type)) {
            throw new RequeteInvalideException("TYPE_REGLE_SOD_INCONNU",
                    "Le type d'incompatibilité est PERMISSION_VS_PERMISSION ou PROFIL_VS_PROFIL.");
        }
        String code = input.getCodeRegle().trim().toUpperCase(Locale.ROOT);
        Optional<RegleSodEntity> existanteOpt = regleSodRepository.findByCodeRegleIgnoreCase(code);
        if (existanteOpt.isEmpty()) {
            return existanteOpt;
        }
        RegleSodEntity existante = existanteOpt.get();
        if (existante.isSocle()) {
            List<String> champs = new ArrayList<>();
            if (!input.isBloquant()) {
                champs.add("bloquant");
            }
            if (!type.equalsIgnoreCase(existante.getTypeIncompatibilite())) {
                champs.add("typeIncompatibilite");
            }
            if (!paire(input.getElementA(), input.getElementB()).equals(paire(existante.getElementA(), existante.getElementB()))) {
                champs.add("elements");
            }
            if (!champs.isEmpty()) {
                throw new ConflitMetierException("REGLE_SOD_SOCLE_INALTERABLE",
                        "La règle socle " + code + " garde son type, ses éléments et son caractère bloquant : "
                                + "seuls son libellé, sa référence et son risque se modifient.",
                        Map.of("regle", code, "champs", champs));
            }
        }
        if (existante.isBloquant() && !input.isBloquant()) {
            throw new ConflitMetierException("RETROGRADATION_REGLE_SOD_INTERDITE",
                    "La règle SoD bloquante " + code + " ne peut pas être rétrogradée en non bloquante.");
        }
        return existanteOpt;
    }

    /** Type saisi, en majuscules ; sans type, une incompatibilité entre permissions. */
    private static String typeIncompatibilite(String saisi) {
        return saisi == null || saisi.isBlank() ? "PERMISSION_VS_PERMISSION" : saisi.trim().toUpperCase(Locale.ROOT);
    }

    /** Les deux éléments d'une règle, sans ordre : A contre B vaut B contre A. */
    private static Set<String> paire(String a, String b) {
        Set<String> elements = new HashSet<>();
        elements.add(a == null ? "" : a.trim().toUpperCase(Locale.ROOT));
        elements.add(b == null ? "" : b.trim().toUpperCase(Locale.ROOT));
        return elements;
    }

    /**
     * Ajoute ou met à jour une règle d'incompatibilité dans la matrice SoD.
     * Appelée à la validation du workflow par {@link ProfilsSousControle} (#217, HIGH-01).
     */
    @Transactional
    public RegleSodEntity creerRegleSod(RegleSodEntity input) {
        Optional<RegleSodEntity> existanteOpt = controlerRegleSod(input);
        String code = input.getCodeRegle().trim().toUpperCase(Locale.ROOT);
        RegleSodEntity target = existanteOpt.orElseGet(RegleSodEntity::new);
        target.setCodeRegle(code);
        target.setLibelle(input.getLibelle().trim());
        target.setTypeIncompatibilite(typeIncompatibilite(input.getTypeIncompatibilite()));
        target.setElementA(input.getElementA().trim().toUpperCase(Locale.ROOT));
        target.setElementB(input.getElementB().trim().toUpperCase(Locale.ROOT));
        target.setRegleGestionRef(input.getRegleGestionRef());
        target.setRisqueMetier(input.getRisqueMetier());
        target.setBloquant(input.isBloquant());
        target.setActif(true);
        return regleSodRepository.save(target);
    }

    /**
     * Contrôle une règle créée par un circuit : les règles de
     * {@link #controlerRegleSod}, deux éléments distincts, et un code encore
     * libre. Un circuit crée, il ne modifie pas une règle existante.
     */
    @Transactional(readOnly = true)
    public void controlerNouvelleRegleSod(RegleSodEntity input) {
        if (controlerRegleSod(input).isPresent()) {
            throw new ConflitMetierException("CODE_REGLE_SOD_EXISTANT",
                    "La règle SoD " + input.getCodeRegle().trim().toUpperCase(Locale.ROOT) + " existe déjà.");
        }
        if (paire(input.getElementA(), input.getElementB()).size() < 2) {
            throw new RequeteInvalideException("ELEMENTS_REGLE_SOD_IDENTIQUES",
                    "Les deux éléments incompatibles doivent être distincts.");
        }
    }

    /** Crée une règle SoD au terme d'un circuit de validation ; un code existant est refusé. */
    @Transactional
    public RegleSodEntity creerRegleSodDepuisCircuit(RegleSodEntity input) {
        input.setCodeRegle(codeDeNouvelleRegleSod(input.getCodeRegle()));
        controlerNouvelleRegleSod(input);
        return creerRegleSod(input);
    }

    /**
     * Vérifie qu'un profil fonctionnel ne contient pas en lui-même deux permissions mutuellement incompatibles.
     *
     * @param profil Profil fonctionnel à contrôler.
     */
    private void verifierAbsenceConflitSodInterneProfil(ProfilFonctionnelEntity profil) {
        if (profil.getPermissions() == null || profil.getPermissions().isEmpty()) {
            return;
        }
        Set<String> perms = profil.getPermissions().stream().map(Enum::name).collect(Collectors.toSet());
        verifierConformiteMatriceSod("PROFIL:" + profil.getCode(), Set.of(profil.getCode().toUpperCase()), perms);
    }

    /**
     * Contrôle qu'un ensemble de profils et de permissions respecte l'intégralité des règles bloquantes
     * de la matrice de Séparation des Tâches (SoD — {@code CA-REF-027-01}).
     *
     * @param cible        Identifiant ou nom d'utilisateur contrôlé.
     * @param codesProfils Ensemble des codes de profils cumulés.
     * @param permissions  Ensemble des permissions cumulées.
     * @throws ConflitMetierException {@code CONFLIT_SOD} si une incompatibilité bloquante est détectée
     */
    public void verifierConformiteMatriceSod(String cible, Set<String> codesProfils, Set<String> permissions) {
        List<RegleSodEntity> regles = regleSodRepository.findByActifTrueOrderByCodeRegleAsc();
        for (RegleSodEntity r : regles) {
            String a = r.getElementA().toUpperCase();
            String b = r.getElementB().toUpperCase();
            boolean conflit = false;
            if ("PROFIL_VS_PROFIL".equalsIgnoreCase(r.getTypeIncompatibilite())) {
                conflit = codesProfils.contains(a) && codesProfils.contains(b);
            } else {
                conflit = permissions.contains(a) && permissions.contains(b);
            }
            if (conflit && r.isBloquant()) {
                throw conflitSod(r, cible, null);
            }
        }
    }

    /**
     * Génère l'état de contrôle des conflits de Séparation des Tâches (SoD) sur l'ensemble des comptes actifs ({@code CA-REF-027-02}).
     *
     * @return Liste détaillée des anomalies SoD détectées.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> auditerConflitsSodUtilisateurs() {
        exigerPermission(Permissions.GET_FULL_USER_INFO);
        List<RegleSodEntity> regles = regleSodRepository.findByActifTrueOrderByCodeRegleAsc();
        List<UtilisateurEntity> users = userRepository.findAll();
        List<Map<String, Object>> anomalies = new ArrayList<>();

        for (UtilisateurEntity u : users) {
            if (!u.isActif()) continue;
            Set<String> perms = userManagementEnginePort != null
                    ? userManagementEnginePort.resolveEffectivePermissions(u.getId()).stream().map(Enum::name).collect(Collectors.toSet())
                    : Set.of();
            Set<String> profils = affectationProfilRepository.findByUtilisateurIdAndActifTrue(u.getId()).stream()
                    .map(a -> a.getProfil().getCode().toUpperCase())
                    .collect(Collectors.toSet());
            profils.addAll(codesProfilsDesPostesOccupes(u.getId()));

            for (RegleSodEntity r : regles) {
                String a = r.getElementA().toUpperCase();
                String b = r.getElementB().toUpperCase();
                boolean enConflit = "PROFIL_VS_PROFIL".equalsIgnoreCase(r.getTypeIncompatibilite())
                        ? (profils.contains(a) && profils.contains(b))
                        : (perms.contains(a) && perms.contains(b));
                if (enConflit) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("utilisateurId", u.getId());
                    item.put("username", u.getUsername());
                    item.put("nomComplet", u.getPrenom() + " " + u.getNom());
                    item.put("codeRegleSod", r.getCodeRegle());
                    item.put("regleGestionRef", r.getRegleGestionRef());
                    item.put("elementsIncompatibles", a + " <-> " + b);
                    item.put("risqueMetier", r.getRisqueMetier());
                    anomalies.add(item);
                }
            }
        }
        return anomalies;
    }

    // ==========================================
    // DÉSACTIVATION AUTOMATIQUE SUR SORTIE RH OU EXPIRATION (CA-REF-024-02 & 03 / RG-REF-024)
    // ==========================================

    /**
     * Exécute la revue quotidienne automatique (00h05) et à la demandée :
     * <ol>
     *   <li>Désactive immédiatement les comptes dont la {@code finAcces} est dépassée ({@code CA-REF-024-03}) ;</li>
     *   <li>Désactive immédiatement les comptes des agents dont le contrat RH est arrivé à échéance ou résilié ({@code CA-REF-024-02} / {@code RG-REF-024}) ;</li>
     *   <li>Envoie une notification de sécurité par Email et SMS pour chaque compte révoqué.</li>
     * </ol>
     *
     * @return Rapport synthétique des comptes désactivés lors de l'exécution.
     */
    @org.springframework.scheduling.annotation.Scheduled(cron = "0 5 0 * * *")
    @net.javacrumbs.shedlock.spring.annotation.SchedulerLock(name = "iamRevueAutomatiqueSortiesRh", lockAtMostFor = "PT10M", lockAtLeastFor = "PT2S")
    @Transactional
    public Map<String, Object> executerRevueAutomatiqueComptesEtSortiesRh() {
        exigerPermission(Permissions.INIT_UPDATE_USER);
        LocalDate today = LocalDate.now();
        List<String> comptesDesactives = new ArrayList<>();

        // 1. Comptes hors employé arrivés à leur fin d'accès (CA-REF-024-03, RG-HAB-010) : le
        // dernier jour est inclus, le compte est désactivé le lendemain.
        for (UtilisateurEntity u : userRepository.findByActifTrueAndFinAccesBefore(today)) {
            desactiverCompteEtKeycloak(u, "EXPIRE", "Fin d'accès au " + u.getFinAcces());
            comptesDesactives.add(u.getUsername() + " (FIN_ACCES : " + u.getFinAcces() + ")");
        }

        // 2. Agents RH en fin de contrat / sortie des effectifs (CA-REF-024-02 / RG-REF-024)
        // Un employé sorti perd aussi ses affectations (RG-HAB-009) : son compte n'est
        // jamais réattribué, et son poste se libère pour un successeur.
        for (ContratTravailEntity contrat : contratTravailRepository.findContratsEchusPourUtilisateursActifs(
                today, List.of(StatutContrat.RESILIE, StatutContrat.CLOTURE))) {
            UtilisateurEntity u = contrat.getEmploye().getUtilisateur();
            if (u != null && u.isActif()) {
                desactiverCompteEtKeycloak(u, "DESACTIVE_SORTIE_RH", "Sortie RH / Fin du contrat " + contrat.getNumeroContrat());
                comptesDesactives.add(u.getUsername() + " (SORTIE_RH_CONTRAT : " + contrat.getNumeroContrat() + ")");
            }
            cloturerAffectationsDeSortie(contrat.getEmploye().getId(), today);
        }

        Map<String, Object> rapport = new LinkedHashMap<>();
        rapport.put("dateExecution", today);
        rapport.put("nombreComptesDesactives", comptesDesactives.size());
        rapport.put("comptesDesactives", comptesDesactives);
        return rapport;
    }

    /** Clôt les affectations actives d'un employé sorti et recompte l'effectif de ses postes. */
    private void cloturerAffectationsDeSortie(UUID employeId, LocalDate today) {
        for (AffectationPosteEntity affectation : affectationPosteRepository.findByEmployeIdAndStatut(employeId, StatutAffectation.ACTIF)) {
            affectation.setStatut(StatutAffectation.CLOTURE);
            if (affectation.getDateFin() == null || affectation.getDateFin().isAfter(today)) {
                affectation.setDateFin(today);
            }
            affectation.setMotifFin("SORTIE_RH");
            affectationPosteRepository.save(affectation);
            PosteEntity poste = affectation.getPoste();
            poste.setEffectifActuel((int) affectationPosteRepository.countByPosteIdAndStatut(poste.getId(), StatutAffectation.ACTIF));
        }
    }

    private void desactiverCompteEtKeycloak(UtilisateurEntity u, String statutCompte, String motif) {
        u.setActif(false);
        u.setStatutCompte(statutCompte);
        userRepository.save(u);
        revoquerAffectationsProfils(u.getId());
        evictCacheSafe(u.getId());
        if (keycloakProvisioningPort != null) {
            try {
                keycloakProvisioningPort.setUserActive(u.getUsername(), false);
            } catch (Exception e) {
                log.warn("Impossible de désactiver le compte Keycloak '{}' lors de la revue RH : {}", u.getUsername(), e.getMessage());
            }
        }
        notifierSecuriteDesactivationCompte(u, motif);
    }

    /**
     * Révoque toutes les affectations de profils fonctionnels actives d'un utilisateur désactivé.
     *
     * @param utilisateurId Identifiant UUID de l'utilisateur.
     */
    private void revoquerAffectationsProfils(UUID utilisateurId) {
        List<AffectationProfilUtilisateurEntity> actives =
                affectationProfilRepository.findByUtilisateurIdAndActifTrue(utilisateurId);
        for (AffectationProfilUtilisateurEntity aff : actives) {
            aff.setActif(false);
            aff.setDateFin(LocalDate.now());
            affectationProfilRepository.save(aff);
        }
    }

    /**
     * Envoie une notification Email et SMS lors de la désactivation automatique d'un compte utilisateur.
     *
     * @param utilisateur Compte utilisateur désactivé.
     * @param motif       Motif de la révocation automatique.
     */
    private void notifierSecuriteDesactivationCompte(UtilisateurEntity utilisateur, String motif) {
        try {
            notificationService.notifierEmailEtSms(
                    utilisateur,
                    null,
                    "[ERP SODEPA - Sécurité IAM] Désactivation automatique du compte " + utilisateur.getUsername(),
                    "Le compte utilisateur " + utilisateur.getUsername() + " a été automatiquement désactivé conformément à la politique de sécurité IAM (RG-REF-024). Motif : " + motif,
                    "IAM_DESACTIVATION_AUTOMATIQUE",
                    "UTILISATEUR",
                    utilisateur.getId().toString()
            );
        } catch (Exception e) {
            log.warn("Notification de désactivation IAM non envoyée : {}", e.getMessage());
        }
    }
}
