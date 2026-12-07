package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * #221, lot 4 : les lacunes laissées par le durcissement de #218.
 * <ul>
 *   <li>4.1 — un délégataire tient les profils du poste du délégant : il ne
 *       modifie pas ces profils, et la matrice SoD le contrôle ;</li>
 *   <li>4.2 — une règle socle garde son type, ses éléments et son caractère bloquant ;</li>
 *   <li>4.3 — modifier un profil ne compte plus son ancienne version dans l'état « après » ;</li>
 *   <li>4.4 — refus en 400 et 409 avec un code et des {@code details}.</li>
 * </ul>
 */
class SuitesDurcissementIamTest {

    private final ProfilFonctionnelRepository profils = mock(ProfilFonctionnelRepository.class);
    private final AffectationProfilUtilisateurRepository attributions = mock(AffectationProfilUtilisateurRepository.class);
    private final RegleSodRepository regles = mock(RegleSodRepository.class);
    private final UserRepository utilisateurs = mock(UserRepository.class);
    private final ProfilPosteRepository rattachements = mock(ProfilPosteRepository.class);
    private final PosteRepository postes = mock(PosteRepository.class);
    private final AffectationPosteRepository affectations = mock(AffectationPosteRepository.class);
    private final DelegationPouvoirRepository delegations = mock(DelegationPouvoirRepository.class);
    private final UtilsService utilsService = mock(UtilsService.class);
    private final UserManagementEnginePort moteur = mock(UserManagementEnginePort.class);

    private final IamGouvernanceService iam = new IamGouvernanceService(profils, attributions, regles, utilisateurs,
            null, null, rattachements, postes, affectations);

    /** Saisir et valider un compte : la règle que les cas ci-dessous éprouvent. */
    private final RegleSodEntity saisieContreValidation = RegleSodEntity.builder().codeRegle("SOD-IAM-001")
            .libelle("Saisie contre validation des comptes").typeIncompatibilite("PERMISSION_VS_PERMISSION")
            .elementA(Permissions.INIT_UPDATE_USER.name()).elementB(Permissions.VALIDATE_OR_REJECT_USER.name())
            .regleGestionRef("RG-REF-021").risqueMetier("Un compte créé et validé par la même personne")
            .bloquant(true).actif(true).build();

    private final UUID posteId = UUID.randomUUID();
    private final PosteEntity poste = PosteEntity.builder().id(posteId).codePoste("POSTE_CHEF_CI").intitule("Chef CI").build();
    private final UtilisateurEntity titulaire = employe("chef.ci");
    private final UtilisateurEntity interimaire = employe("adjoint.ci");
    private final UUID administrateur = UUID.randomUUID();

    @BeforeEach
    void preparer() {
        ReflectionTestUtils.setField(iam, "utilsService", utilsService);
        ReflectionTestUtils.setField(iam, "userManagementEnginePort", moteur);
        ReflectionTestUtils.setField(iam, "delegationPouvoirRepository", delegations);
        when(utilsService.getCurrentUserIdOrNull()).thenReturn(administrateur);
        when(regles.findByActifTrueOrderByCodeRegleAsc()).thenReturn(List.of(saisieContreValidation));
        when(postes.findById(posteId)).thenReturn(Optional.of(poste));
    }

    private static UtilisateurEntity employe(String username) {
        return UtilisateurEntity.builder().id(UUID.randomUUID()).username(username).actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build();
    }

    private AffectationPosteEntity occupe(UtilisateurEntity compte) {
        return AffectationPosteEntity.builder().employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(compte).build())
                .poste(poste).dateDebut(LocalDate.now().minusYears(1)).statut(StatutAffectation.ACTIF).build();
    }

    private static DelegationPouvoirEntity delegation(UtilisateurEntity delegant, UtilisateurEntity delegataire, Instant fin) {
        return DelegationPouvoirEntity.builder().id(UUID.randomUUID()).delegant(delegant).delegataire(delegataire)
                .dateDebut(Instant.now().minus(Duration.ofDays(2))).dateFin(fin).statut(StatutDelegation.ACTIVE).build();
    }

    private static ProfilFonctionnelEntity profil(String code, Permissions... permissions) {
        return ProfilFonctionnelEntity.builder().id(UUID.randomUUID()).code(code).libelle(code).actif(true)
                .permissions(new HashSet<>(Set.of(permissions))).build();
    }

    /** Le titulaire occupe le poste ; l'intérimaire le remplace par une délégation qui court encore. */
    private void interimEnCours(Instant fin) {
        when(affectations.findByPosteIdAndStatut(posteId, StatutAffectation.ACTIF)).thenReturn(List.of(occupe(titulaire)));
        when(affectations.findByEmployeUtilisateurIdAndStatut(titulaire.getId(), StatutAffectation.ACTIF))
                .thenReturn(List.of(occupe(titulaire)));
        DelegationPouvoirEntity interim = delegation(titulaire, interimaire, fin);
        when(delegations.findByDelegantIdAndStatut(titulaire.getId(), StatutDelegation.ACTIVE)).thenReturn(List.of(interim));
        when(delegations.findByDelegataireIdAndStatut(interimaire.getId(), StatutDelegation.ACTIVE)).thenReturn(List.of(interim));
    }

    @Nested
    @DisplayName("4.1 — délégataires")
    class Delegataires {

        private final ProfilFonctionnelEntity profilDuPoste = profil("PROFIL_ADMIN_CI", Permissions.GET_FULL_USER_INFO);

        @BeforeEach
        void rattacher() {
            when(profils.findByCodeIgnoreCase("PROFIL_ADMIN_CI")).thenReturn(Optional.of(profilDuPoste));
            when(rattachements.findByPosteIdIn(Set.of(posteId))).thenReturn(List.of(
                    ProfilPosteEntity.builder().posteId(posteId).profil(profilDuPoste).build()));
        }

        @Test
        @DisplayName("l'intérimaire ne propose pas la modification d'un profil qu'il reçoit par délégation")
        void autoElevationParDelegation() {
            interimEnCours(Instant.now().plus(Duration.ofDays(5)));
            when(utilsService.getCurrentUserIdOrNull()).thenReturn(interimaire.getId());

            ConflitMetierException refus = assertThrows(ConflitMetierException.class, () -> iam.controlerProfilFonctionnel(
                    profil("PROFIL_ADMIN_CI", Permissions.GET_FULL_USER_INFO, Permissions.SYSTEM_CONFIG)));

            assertEquals("AUTO_ELEVATION_PROFIL_INTERDITE", refus.getCode());
        }

        @Test
        @DisplayName("une délégation échue ne transmet plus rien : l'ancien intérimaire peut proposer")
        void delegationEchue() {
            interimEnCours(Instant.now().minus(Duration.ofDays(1)));
            when(utilsService.getCurrentUserIdOrNull()).thenReturn(interimaire.getId());

            assertDoesNotThrow(() -> iam.controlerProfilFonctionnel(
                    profil("PROFIL_ADMIN_CI", Permissions.GET_FULL_USER_INFO, Permissions.SYSTEM_CONFIG)));
        }

        @Test
        @DisplayName("rattacher un profil au poste refuse le cumul qu'il créerait chez l'intérimaire")
        void cumulChezLeDelegataire() {
            interimEnCours(Instant.now().plus(Duration.ofDays(5)));
            when(moteur.resolveEffectivePermissions(titulaire.getId())).thenReturn(Set.of());
            when(moteur.resolveEffectivePermissions(interimaire.getId())).thenReturn(Set.of(Permissions.INIT_UPDATE_USER));
            when(profils.findByCodeIgnoreCase("PROFIL_VALIDEUR")).thenReturn(Optional.of(
                    profil("PROFIL_VALIDEUR", Permissions.VALIDATE_OR_REJECT_USER)));

            ConflitMetierException refus = assertThrows(ConflitMetierException.class,
                    () -> iam.rattacherProfilAuPoste(posteId, "PROFIL_VALIDEUR"));

            assertEquals("CONFLIT_SOD", refus.getCode());
            assertEquals("adjoint.ci", refus.getDetails().get("cible"));
            verify(rattachements, never()).save(any());
        }
    }

    @Nested
    @DisplayName("4.3 — modification d'un profil")
    class ModificationDUnProfil {

        private final UtilisateurEntity consultant = UtilisateurEntity.builder().id(UUID.randomUUID()).username("m.ewane")
                .actif(true).natureCompte(NatureCompte.HORS_EMPLOYE).build();
        private final ProfilFonctionnelEntity saisie = profil("PROFIL_GESTION_COMPTES", Permissions.INIT_UPDATE_USER);

        @BeforeEach
        void porteur() {
            when(profils.findByCodeIgnoreCase("PROFIL_GESTION_COMPTES")).thenReturn(Optional.of(saisie));
            when(attributions.findByProfilIdAndActifTrue(saisie.getId())).thenReturn(List.of(
                    AffectationProfilUtilisateurEntity.builder().utilisateurId(consultant.getId()).profil(saisie).actif(true).build()));
            when(attributions.findByUtilisateurIdAndActifTrue(consultant.getId())).thenReturn(List.of(
                    AffectationProfilUtilisateurEntity.builder().utilisateurId(consultant.getId()).profil(saisie).actif(true).build()));
            when(utilisateurs.findById(consultant.getId())).thenReturn(Optional.of(consultant));
            when(moteur.resolveEffectivePermissions(consultant.getId())).thenReturn(Set.of(Permissions.INIT_UPDATE_USER));
        }

        @Test
        @DisplayName("remplacer X par Y incompatible avec X est accepté : personne ne cumule X et Y")
        void remplacementAccepte() {
            when(moteur.resolveEffectivePermissionsSansProfil(consultant.getId(), saisie.getId())).thenReturn(Set.of());

            assertDoesNotThrow(() -> iam.controlerProfilFonctionnel(
                    profil("PROFIL_GESTION_COMPTES", Permissions.VALIDATE_OR_REJECT_USER)));
        }

        @Test
        @DisplayName("le porteur qui tient X d'ailleurs ne reçoit pas Y : 409 CONFLIT_SOD, avec la règle et le porteur")
        void cumulVenuDAilleurs() {
            when(moteur.resolveEffectivePermissionsSansProfil(consultant.getId(), saisie.getId()))
                    .thenReturn(Set.of(Permissions.INIT_UPDATE_USER));

            ConflitMetierException refus = assertThrows(ConflitMetierException.class, () -> iam.controlerProfilFonctionnel(
                    profil("PROFIL_GESTION_COMPTES", Permissions.VALIDATE_OR_REJECT_USER)));

            assertEquals("CONFLIT_SOD", refus.getCode());
            assertEquals(Map.of("regle", "SOD-IAM-001", "regleGestionRef", "RG-REF-021", "cible", "m.ewane",
                    "elementA", "INIT_UPDATE_USER", "elementB", "VALIDATE_OR_REJECT_USER",
                    "profil", "PROFIL_GESTION_COMPTES", "risque", "Un compte créé et validé par la même personne"),
                    refus.getDetails());
        }

        @Test
        @DisplayName("au niveau du poste aussi, l'ancienne version du profil ne compte plus")
        void posteRattache() {
            when(moteur.resolveEffectivePermissionsSansProfil(any(), any())).thenReturn(Set.of());
            when(rattachements.findByProfilId(saisie.getId())).thenReturn(List.of(
                    ProfilPosteEntity.builder().posteId(posteId).profil(saisie).build()));
            when(rattachements.findByPosteId(posteId)).thenReturn(List.of(
                    ProfilPosteEntity.builder().posteId(posteId).profil(saisie).build()));

            assertDoesNotThrow(() -> iam.controlerProfilFonctionnel(
                    profil("PROFIL_GESTION_COMPTES", Permissions.VALIDATE_OR_REJECT_USER)));
        }
    }

    @Nested
    @DisplayName("4.2 — règles socles")
    class ReglesSocles {

        private final RegleSodEntity socle = RegleSodEntity.builder().id(UUID.randomUUID()).codeRegle("SOD-REF-001")
                .libelle("Tiers : création contre validation").typeIncompatibilite("PERMISSION_VS_PERMISSION")
                .elementA(Permissions.INIT_CREATE_TIERS.name()).elementB(Permissions.VALIDATE_OR_REJECT_TIERS.name())
                .regleGestionRef("RG-REF-020").bloquant(true).socle(true).actif(true).build();

        @BeforeEach
        void enVigueur() {
            when(regles.findByCodeRegleIgnoreCase("SOD-REF-001")).thenReturn(Optional.of(socle));
        }

        private RegleSodEntity demande(String type, String a, String b, boolean bloquant) {
            return RegleSodEntity.builder().codeRegle("sod-ref-001").libelle("Nouveau libellé").typeIncompatibilite(type)
                    .elementA(a).elementB(b).regleGestionRef("RG-REF-020").risqueMetier("Tiers fictif").bloquant(bloquant).build();
        }

        @Test
        @DisplayName("changer un élément d'une règle socle : 409, champ signalé")
        void elements() {
            ConflitMetierException refus = assertThrows(ConflitMetierException.class, () -> iam.controlerRegleSod(
                    demande("PERMISSION_VS_PERMISSION", "INIT_CREATE_TIERS", "GET_FULL_USER_INFO", true)));

            assertEquals("REGLE_SOD_SOCLE_INALTERABLE", refus.getCode());
            assertEquals(List.of("elements"), refus.getDetails().get("champs"));
        }

        @Test
        @DisplayName("changer le type et rendre non bloquante : 409, les deux champs signalés")
        void typeEtBloquant() {
            ConflitMetierException refus = assertThrows(ConflitMetierException.class, () -> iam.controlerRegleSod(
                    demande("PROFIL_VS_PROFIL", "INIT_CREATE_TIERS", "VALIDATE_OR_REJECT_TIERS", false)));

            assertEquals(List.of("bloquant", "typeIncompatibilite"), refus.getDetails().get("champs"));
        }

        @Test
        @DisplayName("libellé, référence et risque se modifient ; A contre B vaut B contre A")
        void libelleModifiable() {
            assertEquals(Optional.of(socle), iam.controlerRegleSod(
                    demande(null, "validate_or_reject_tiers", "INIT_CREATE_TIERS", true)));
        }

        @Test
        @DisplayName("une règle qui n'est pas socle change d'éléments")
        void regleOrdinaire() {
            socle.setSocle(false);

            assertDoesNotThrow(() -> iam.controlerRegleSod(
                    demande("PERMISSION_VS_PERMISSION", "INIT_CREATE_TIERS", "GET_FULL_USER_INFO", true)));
        }

        @Test
        @DisplayName("un type d'incompatibilité inconnu est refusé en 400, au lieu d'être lu comme une incompatibilité de permissions")
        void typeInconnu() {
            RequeteInvalideException refus = assertThrows(RequeteInvalideException.class, () -> iam.controlerRegleSod(
                    demande("PERMISSION_CONTRE_PROFIL", "INIT_CREATE_TIERS", "VALIDATE_OR_REJECT_TIERS", true)));

            assertEquals("TYPE_REGLE_SOD_INCONNU", refus.getCode());
        }
    }

    @Test
    @DisplayName("4.4 — une saisie incomplète est un 400 avec son code, plus une IllegalArgumentException")
    void saisieIncomplete() {
        RequeteInvalideException refus = assertThrows(RequeteInvalideException.class,
                () -> iam.controlerProfilFonctionnel(ProfilFonctionnelEntity.builder().code(" ").libelle("x").build()));
        assertEquals("CODE_PROFIL_OBLIGATOIRE", refus.getCode());

        refus = assertThrows(RequeteInvalideException.class, () -> iam.controlerRegleSod(RegleSodEntity.builder()
                .codeRegle("SOD-X").libelle("x").elementA("A").build()));
        assertEquals("ELEMENTS_REGLE_SOD_OBLIGATOIRES", refus.getCode());
    }
}
