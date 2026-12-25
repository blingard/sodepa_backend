package com.sodepa.erp.workflow;

import com.sodepa.erp.comptabilite.analytique.application.usecase.AnalytiqueUseCase;
import com.sodepa.erp.comptabilite.analytique.infrastructure.adapter.regles.ReglesCreationAnalytique;
import com.sodepa.erp.dashboard.infrastructure.adapter.regles.ReglesCreationMdm;
import com.sodepa.erp.fiscalite.infrastructure.adapter.regles.ReglesCreationFiscalite;
import com.sodepa.erp.fiscalite.infrastructure.entities.RegimeFiscalEntity;
import com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationFormation;
import com.sodepa.erp.formation.presentation.requests.CreerPlanFormationRequest;
import com.sodepa.erp.organigramme.application.inputs.CreerVersionOrganigrammeInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.ReglesCreationStructuresOrganigramme;
import com.sodepa.erp.pastoral.infrastructure.adapter.regles.ReglesCreationReferentielTechnique;
import com.sodepa.erp.pastoral.infrastructure.entities.CatalogueProduitAnimalEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.LocaliteGeographiqueEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.RegleConversionUniteEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.UniteMesureEntity;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleSimple;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowDefinitionRepository;
import com.sodepa.erp.authorisation.application.inputs.RattachementProfilInput;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilFonctionnel;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilPoste;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationRegleSod;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.authorisation.presentation.requests.DemandeProfilFonctionnelRequest;
import com.sodepa.erp.authorisation.presentation.requests.DemandeRegleSodRequest;
import com.sodepa.erp.organigramme.application.inputs.AffecterCollaborateurInput;
import com.sodepa.erp.organigramme.application.inputs.CreerDelegationInput;
import com.sodepa.erp.organigramme.application.inputs.CreerPosteInput;
import com.sodepa.erp.organigramme.application.inputs.CreerUniteInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationAffectation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationDelegation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationPoste;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationUnite;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.CategorieConvention;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DerogationPermissionEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDerogation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.organigramme.presentation.requests.AccorderDerogationRequest;
import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationDerogation;
import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationEmploye;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.Sexe;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.rh.presentation.requests.CreerEmployeRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.user.application.inputs.CreateUserInput;
import com.sodepa.erp.user.infrastructure.adapter.regles.RegleCreationUser;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.BanqueEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.BanqueRepository;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les doublons se reconnaissent en base comme en Java : la fonction
 * {@code sodepa_cle} et {@link CleMetier} normalisent à l'identique, et les
 * demandes et saisies en attente se retrouvent par leur clé.
 */
class DoublonsEnBaseIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MakerCheckerRequestJpaRepo demandes;

    @Autowired
    private WorkflowOperationEnAttenteRepository saisies;

    @Autowired
    private BanqueRepository banques;

    @Autowired private ExerciceBudgetaireRepository exercices;
    @Autowired private StructureBudgetaireRepository structures;
    @Autowired private LigneBudgetaireRepository lignes;
    @Autowired private NatureBudgetaireRepository natures;
    @Autowired private SourceFinancementRepository sources;
    @Autowired private ElementProgrammatiqueRepository elements;

    @Autowired private TestEntityManager em;
    @Autowired private UserRepository comptes;
    @Autowired private EmployeRepository employes;
    @Autowired private UniteOrganisationnelleRepository unites;
    @Autowired private PosteRepository postes;
    @Autowired private AffectationPosteRepository affectations;
    @Autowired private DelegationPouvoirRepository delegations;
    @Autowired private DerogationPermissionRepository derogations;
    @Autowired private ProfilFonctionnelRepository profils;
    @Autowired private ProfilPosteRepository profilsDesPostes;
    @Autowired private RegleSodRepository reglesSod;

    private static final Instant MAINTENANT = Instant.parse("2026-11-30T09:00:00Z");

    @Test
    @DisplayName("sodepa_cle normalise comme CleMetier : casse, accents, espaces, apostrophe typographique")
    void memeNormalisation() {
        for (String texte : List.of("  MBARGA   Jéan ", "ÉCOLE Œuvre Ça", "l’Atelier Nord", "Société Générale\tCameroun")) {
            String enBase = jdbc.queryForObject("select sodepa_cle(?)", String.class, texte);
            assertThat(enBase).as(texte).isEqualTo(CleMetier.normaliser(texte));
        }
        assertThat(CleMetier.normaliser("  MBARGA   Jéan ")).isEqualTo("mbarga jean");
    }

    @Test
    @DisplayName("une clé composée avec une date se calcule en base comme en Java")
    void cleComposee() {
        String enBase = jdbc.queryForObject(
                "select sodepa_cle(?) || '|' || to_char(cast(? as date), 'YYYY-MM-DD')", String.class,
                "Camion ISUZU", "2020-03-15");
        assertThat(enBase).isEqualTo(CleMetier.de("Camion ISUZU", LocalDate.of(2020, 3, 15)));
    }

    @Test
    @DisplayName("une banque se retrouve par son nom, aux accents et à la casse près")
    void banqueParNom() {
        banques.saveAndFlush(BanqueEntity.builder().id(UUID.randomUUID()).code("BQ-2026-0001")
                .nom("Société Générale Cameroun").compteComptableCode("521100").logo("").status(true).build());

        assertThat(banques.memeNom(CleMetier.de("SOCIETE  generale cameroun"))).hasSize(1);
        assertThat(banques.memeNom(CleMetier.de("Société Générale"))).isEmpty();
    }

    @Test
    @DisplayName("seules les demandes de création en attente, du bon type, portent la clé")
    void demandesEnAttente() {
        demande("BANQUE", "PENDING", "CREATE", "bank of africa");
        demande("BANQUE", "REJECTED", "CREATE", "sgc");
        demande("BANQUE", "PENDING", "UPDATE", "uba");
        demande("CAISSE", "PENDING", "CREATE", "eco");

        assertThat(demandes.creationsEnAttenteAvecCle("BANQUE", "bank of africa")).hasSize(1);
        assertThat(demandes.creationsEnAttenteAvecCle("BANQUE", "sgc")).as("rejetée").isEmpty();
        assertThat(demandes.creationsEnAttenteAvecCle("BANQUE", "uba")).as("modification").isEmpty();
        assertThat(demandes.creationsEnAttenteAvecCle("BANQUE", "eco")).as("autre type").isEmpty();
    }

    @Test
    @DisplayName("les saisies de circuit en attente portent la clé, sauf celle qu'on contrôle")
    void saisiesEnAttente() {
        // L'instance de circuit n'est pas l'objet du test : la clé étrangère est suspendue.
        jdbc.execute("SET session_replication_role = replica");
        UUID moi = operation("BANQUE", "CREATION", "EN_ATTENTE", "bank of africa");
        operation("BANQUE", "CREATION", "ABANDONNEE", "sgc");
        operation("BANQUE", "MODIFICATION", "EN_ATTENTE", "uba");

        assertThat(saisies.creationsEnAttenteAvecCle("BANQUE", "bank of africa", new UUID(0, 0))).hasSize(1);
        assertThat(saisies.creationsEnAttenteAvecCle("BANQUE", "bank of africa", moi)).as("elle-même").isEmpty();
        assertThat(saisies.creationsEnAttenteAvecCle("BANQUE", "sgc", new UUID(0, 0))).as("abandonnée").isEmpty();
        assertThat(saisies.creationsEnAttenteAvecCle("BANQUE", "uba", new UUID(0, 0))).as("modification").isEmpty();
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("budget : exercice par année, structure par unité, ligne par combinaison, clés calculées comme en Java")
    void budgetCles() {
        // Les unités, postes et comptes référencés ne sont pas l'objet du test : clés étrangères suspendues.
        jdbc.execute("SET session_replication_role = replica");
        exercices.saveAndFlush(ExerciceBudgetaireEntity.builder().id(UUID.randomUUID()).annee(2027)
                .etat(EtatExercice.EN_PREPARATION).dateDebut(LocalDate.of(2027, 1, 1))
                .dateFin(LocalDate.of(2027, 12, 31)).creePar("maker").creeLe(MAINTENANT).validePar("checker")
                .valideLe(MAINTENANT).build());
        assertThat(exercices.memeAnnee(CleMetier.de(2027))).hasSize(1);
        assertThat(exercices.memeAnnee(CleMetier.de(2028))).isEmpty();

        UUID unite = UUID.randomUUID();
        structures.saveAndFlush(StructureBudgetaireEntity.builder().id(UUID.randomUUID()).uniteId(unite)
                .ordonnateurPosteId(UUID.randomUUID()).serviceEngagementUniteId(UUID.randomUUID()).actif(true)
                .creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build());
        List<Object[]> memeUnite = structures.memeUnite(CleMetier.de(unite));
        assertThat(memeUnite).hasSize(1);
        assertThat(memeUnite.getFirst()[1]).as("libellé sans unité connue").isEqualTo(unite.toString());
        assertThat(structures.memeUnite(CleMetier.de(UUID.randomUUID()))).isEmpty();

        UUID exercice = UUID.randomUUID();
        UUID structure = UUID.randomUUID();
        UUID element = UUID.randomUUID();
        UUID nature = UUID.randomUUID();
        lignes.saveAndFlush(LigneBudgetaireEntity.builder().id(UUID.randomUUID()).exerciceId(exercice)
                .structureId(structure).elementId(element).natureId(nature).creditInitial(1L)
                .creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build());
        assertThat(lignes.memeCombinaison(CleMetier.de(exercice, structure, element, nature))).hasSize(1);
        assertThat(lignes.memeCombinaison(CleMetier.de(exercice, structure, element, UUID.randomUUID()))).isEmpty();
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("budget : nature, source et élément se retrouvent par leur libellé, l'élément sous son parent")
    void budgetLibelles() {
        jdbc.execute("SET session_replication_role = replica");
        natures.saveAndFlush(NatureBudgetaireEntity.builder().id(UUID.randomUUID()).code("NAT-2026-0001")
                .libelle("Produits vétérinaires").section(SectionBudgetaire.FONCTIONNEMENT).sens(SensBudgetaire.DEPENSE)
                .compteId(UUID.randomUUID()).actif(true).creePar("maker").creeLe(MAINTENANT).validePar("checker")
                .valideLe(MAINTENANT).build());
        assertThat(natures.memeLibelle(CleMetier.de("  PRODUITS veterinaires "))).hasSize(1);
        assertThat(natures.memeLibelle(CleMetier.de("Produits"))).isEmpty();

        sources.saveAndFlush(SourceFinancementEntity.builder().id(UUID.randomUUID()).code("SF-2026-0001")
                .libelle("Ressources propres").type(TypeSourceFinancement.RESSOURCES_PROPRES).actif(true)
                .creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build());
        assertThat(sources.memeLibelle(CleMetier.de("ressources  PROPRES"))).hasSize(1);

        UUID programme = UUID.randomUUID();
        elements.saveAndFlush(element(programme, "2026-01", "Production animale", NiveauProgrammatique.PROGRAMME, null));
        elements.saveAndFlush(element(UUID.randomUUID(), "2026-0101", "Santé du cheptel",
                NiveauProgrammatique.ACTION, programme));
        assertThat(elements.memeLibelleSousLeMemeParent(CleMetier.de("racine", "production ANIMALE"))).hasSize(1);
        assertThat(elements.memeLibelleSousLeMemeParent(CleMetier.de(programme, "Sante du cheptel"))).hasSize(1);
        assertThat(elements.memeLibelleSousLeMemeParent(CleMetier.de("racine", "Santé du cheptel")))
                .as("autre parent").isEmpty();
        assertThat(elements.countByParentId(programme)).isEqualTo(1);
        assertThat(elements.countByParentIdIsNullAndCodeStartingWith("2026-")).isPositive();
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("budget : les séquences des codes de nature et de source existent")
    void sequencesBudget() {
        assertThat(jdbc.queryForObject("select nextval('seq_code_nature_budget')", Long.class)).isPositive();
        assertThat(jdbc.queryForObject("select nextval('seq_code_source_financement')", Long.class)).isPositive();
    }

    // ─── Lot 3 : RH, organigramme, comptes et habilitations ─────────────────
    // La clé est calculée par la règle de création elle-même, puis cherchée en
    // base par la requête de la règle : Java et SQL normalisent à l'identique.

    @Test
    @DisplayName("lot 3 : compte par e-mail (certain), employé par identité (et CNPS saisi)")
    void comptesEtEmployes() {
        jdbc.execute("SET session_replication_role = replica");
        UtilisateurEntity compte = compte("ndongo.essai", "Ndongo", "Jean-Éric", "JE.Ndongo@Sodepa-Essai.cm");
        RegleCreationUser regleCompte = new RegleCreationUser(null, comptes);
        assertThat(existants(regleCompte, new CreateUserInput("X", "Y", " je.ndongo@sodepa-essai.CM ", Set.of(), null, null)))
                .hasSize(1);
        assertThat(existants(regleCompte, new CreateUserInput("X", "Y", "autre@sodepa-essai.cm", Set.of(), null, null)))
                .isEmpty();
        assertThat(comptes.existsByUsernameIgnoreCase("NDONGO.Essai")).isTrue();

        em.persistAndFlush(EmployeEntity.builder().id(UUID.randomUUID()).matricule("SDP-ESSAI-0001").nom("NDONGO")
                .prenom("Jean-Éric").sexe(Sexe.values()[0]).dateNaissance(LocalDate.of(1988, 2, 14))
                .numeroCnps("CNPS-778").dateEmbauche(LocalDate.of(2020, 1, 1)).utilisateur(compte).build());
        RegleCreationEmploye regleEmploye = new RegleCreationEmploye(null, employes);
        assertThat(existants(regleEmploye, employe("ndongo ", "JEAN-ERIC", LocalDate.of(1988, 2, 14), null)))
                .as("sans CNPS saisi").hasSize(1);
        assertThat(existants(regleEmploye, employe("Ndongo", "Jean-Éric", LocalDate.of(1988, 2, 14), "cnps-778")))
                .as("même CNPS").hasSize(1);
        assertThat(existants(regleEmploye, employe("Ndongo", "Jean-Éric", LocalDate.of(1988, 2, 14), "CNPS-999")))
                .as("autre CNPS").isEmpty();
        assertThat(existants(regleEmploye, employe("Ndongo", "Jean-Éric", LocalDate.of(1990, 2, 14), null)))
                .as("autre date de naissance").isEmpty();
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("lot 3 : unité par intitulé sous son parent, poste par intitulé dans son unité, affectation et délégation en cours")
    void organigramme() {
        jdbc.execute("SET session_replication_role = replica");
        UniteOrganisationnelleEntity racine = unite("UO-ESSAI-1", "Direction Essai Études", null);
        UniteOrganisationnelleEntity fille = unite("UO-ESSAI-2", "Service Prévisions", racine);
        RegleCreationUnite regleUnite = new RegleCreationUnite(null, unites);
        assertThat(existants(regleUnite, CreerUniteInput.builder().intitule("DIRECTION essai  etudes").build())).hasSize(1);
        assertThat(existants(regleUnite, CreerUniteInput.builder().intitule("service previsions").parentId(racine.getId()).build()))
                .hasSize(1);
        assertThat(existants(regleUnite, CreerUniteInput.builder().intitule("Service Prévisions").build()))
                .as("autre parent").isEmpty();

        PosteEntity poste = em.persistAndFlush(PosteEntity.builder().id(UUID.randomUUID()).codePoste("PST-ESSAI-1")
                .intitule("Chef de bureau Prévisions").uniteOrganisationnelle(fille)
                .categorieConvention(CategorieConvention.values()[0]).build());
        RegleCreationPoste reglePoste = new RegleCreationPoste(null, postes);
        assertThat(existants(reglePoste, CreerPosteInput.builder().intitule("chef de BUREAU previsions")
                .uniteOrganisationnelleId(fille.getId()).build())).hasSize(1);
        assertThat(existants(reglePoste, CreerPosteInput.builder().intitule("Chef de bureau Prévisions")
                .uniteOrganisationnelleId(racine.getId()).build())).as("autre unité").isEmpty();

        UtilisateurEntity compte = compte("awa.essai", "Bello", "Awa", "awa.bello@sodepa-essai.cm");
        UtilisateurEntity autre = compte("paul.essai", "Mbarga", "Paul", "paul.mbarga@sodepa-essai.cm");
        EmployeEntity employe = em.persistAndFlush(EmployeEntity.builder().id(UUID.randomUUID()).matricule("SDP-ESSAI-0002")
                .nom("Bello").prenom("Awa").sexe(Sexe.values()[0]).dateNaissance(LocalDate.of(1991, 6, 1))
                .dateEmbauche(LocalDate.of(2021, 1, 1)).utilisateur(compte).build());
        AffectationPosteEntity affectation = em.persistAndFlush(AffectationPosteEntity.builder().id(UUID.randomUUID())
                .employe(employe).poste(poste).typeAffectation(TypeAffectation.TITULAIRE)
                .dateDebut(LocalDate.of(2026, 1, 5)).statut(StatutAffectation.ACTIF).build());
        RegleCreationAffectation regleAffectation = new RegleCreationAffectation(null, affectations);
        AffecterCollaborateurInput memeAffectation = AffecterCollaborateurInput.builder().employeId(employe.getId())
                .posteId(poste.getId()).typeAffectation(TypeAffectation.INTERIMAIRE).build();
        assertThat(existants(regleAffectation, memeAffectation)).hasSize(1);
        affectation.setStatut(StatutAffectation.CLOTURE);
        em.flush();
        assertThat(existants(regleAffectation, memeAffectation)).as("affectation close").isEmpty();

        Instant maintenant = Instant.now();
        em.persistAndFlush(DelegationPouvoirEntity.builder().id(UUID.randomUUID()).delegant(compte).delegataire(autre)
                .typeDelegation(TypeDelegation.TOTALE).dateDebut(maintenant.minus(1, ChronoUnit.DAYS))
                .dateFin(maintenant.plus(10, ChronoUnit.DAYS)).statut(StatutDelegation.ACTIVE).build());
        RegleCreationDelegation regleDelegation = new RegleCreationDelegation(null, delegations);
        assertThat(existants(regleDelegation, CreerDelegationInput.builder().delegantId(compte.getId())
                .delegataireId(autre.getId()).build())).hasSize(1);
        assertThat(existants(regleDelegation, CreerDelegationInput.builder().delegantId(autre.getId())
                .delegataireId(compte.getId()).build())).as("sens inverse").isEmpty();
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("lot 3 : dérogation en cours, profil par libellé, rattachement (certain), règle SoD dans un ordre ou l'autre")
    void habilitations() {
        jdbc.execute("SET session_replication_role = replica");
        UtilisateurEntity compte = compte("derog.essai", "Essai", "Dérogation", "derog@sodepa-essai.cm");
        Instant maintenant = Instant.now();
        em.persistAndFlush(DerogationPermissionEntity.builder().id(UUID.randomUUID()).utilisateur(compte)
                .permission(Permissions.VIEW_ECRITURE).dateDebut(maintenant.minus(1, ChronoUnit.DAYS))
                .dateFin(maintenant.plus(5, ChronoUnit.DAYS)).statut(StatutDerogation.ACTIVE).motif("Intérim").build());
        RegleCreationDerogation regleDerogation = new RegleCreationDerogation(null, derogations);
        assertThat(existants(regleDerogation, AccorderDerogationRequest.builder().utilisateurId(compte.getId())
                .permission(Permissions.VIEW_ECRITURE).build())).hasSize(1);
        assertThat(existants(regleDerogation, AccorderDerogationRequest.builder().utilisateurId(compte.getId())
                .permission(Permissions.INIT_CREATE_ECRITURE).build())).as("autre permission").isEmpty();

        ProfilFonctionnelEntity profil = em.persistAndFlush(ProfilFonctionnelEntity.builder().code("PF-ESSAI-0001")
                .libelle("Contrôle de gestion Essai").build());
        RegleCreationProfilFonctionnel regleProfil = new RegleCreationProfilFonctionnel(null, profils);
        assertThat(existants(regleProfil, new DemandeProfilFonctionnelRequest(null, " controle de GESTION  essai", null,
                null, false, Set.of(), null))).hasSize(1);
        assertThat(profils.existsByCodeIgnoreCase("pf-essai-0001")).isTrue();

        UUID posteId = UUID.randomUUID();
        em.persistAndFlush(ProfilPosteEntity.builder().posteId(posteId).profil(profil).dateRattachement(maintenant).build());
        RegleCreationProfilPoste regleRattachement = new RegleCreationProfilPoste(null, profilsDesPostes);
        assertThat(regleRattachement.cle(new RattachementProfilInput(posteId, "x")).orElseThrow().bloquante()).isTrue();
        assertThat(existants(regleRattachement, new RattachementProfilInput(posteId, " pf-essai-0001 "))).hasSize(1);
        assertThat(existants(regleRattachement, new RattachementProfilInput(UUID.randomUUID(), "PF-ESSAI-0001")))
                .as("autre poste").isEmpty();

        em.persistAndFlush(RegleSodEntity.builder().codeRegle("RS-ESSAI-0001").libelle("Essai")
                .typeIncompatibilite("PERMISSION_VS_PERMISSION").elementA("VALIDATE_OR_REJECT_TIERS")
                .elementB("INIT_CREATE_TIERS").regleGestionRef("RG-ESSAI").build());
        RegleCreationRegleSod regleSod = new RegleCreationRegleSod(null, reglesSod);
        assertThat(existants(regleSod, new DemandeRegleSodRequest(null, "Autre", null, "init_create_tiers",
                "validate_or_reject_tiers", null, null, true, null))).as("ordre inversé, type par défaut").hasSize(1);
        assertThat(existants(regleSod, new DemandeRegleSodRequest(null, "Autre", "PROFIL_VS_PROFIL", "INIT_CREATE_TIERS",
                "VALIDATE_OR_REJECT_TIERS", null, null, true, null))).as("autre type").isEmpty();
        assertThat(reglesSod.existsByCodeRegleIgnoreCase("rs-essai-0001")).isTrue();
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("lot 3 : les séquences des codes d'unité, de poste, de profil, de règle SoD, de matricule et de contrat existent")
    void sequencesLot3() {
        for (String sequence : List.of("seq_code_unite", "seq_code_poste", "seq_code_profil_fonctionnel",
                "seq_code_regle_sod", "seq_code_employe", "seq_code_contrat_travail")) {
            assertThat(jdbc.queryForObject("select nextval('" + sequence + "')", Long.class)).as(sequence).isPositive();
        }
    }

    @Autowired private com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository fournisseurs;
    @Autowired private com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository besoins;
    @Autowired private com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository dossiers;
    @Autowired private com.sodepa.erp.achats.infrastructure.repo.MarcheReceptionPvRepository receptions;
    @Autowired private com.sodepa.erp.paie.infrastructure.repo.VariablePaieRepository variablesPaie;
    @Autowired private com.sodepa.erp.pastoral.infrastructure.repo.PastoralBovinRepository bovins;
    @Autowired private com.sodepa.erp.pastoral.infrastructure.repo.PastoralHerdCompositionRepository inventaires;
    @Autowired private com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieApprovisionnementRepository approvisionnements;
    @Autowired private com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieDepenseRepository depensesRegie;

    @Test
    @DisplayName("lot 4 : fournisseur par raison sociale ou NIU, dépense de régie par bénéficiaire, montant et jour ; requêtes valides en base")
    void achatsPaieCheptelRegies() {
        jdbc.execute("SET session_replication_role = replica");
        em.persistAndFlush(com.sodepa.erp.achats.infrastructure.entities.FournisseurEntity.builder().id(UUID.randomUUID())
                .code("FRN-ESSAI-0001").raisonSociale("Provende S.A. Essai").numeroContribuable("M0123ESSAI").build());
        assertThat(fournisseurs.memeFournisseur(CleMetier.normaliser("provende  s.a. ESSAI"), "")).hasSize(1);
        assertThat(fournisseurs.memeFournisseur("autre", CleMetier.normaliser("m0123essai"))).as("par NIU").hasSize(1);
        assertThat(fournisseurs.memeFournisseur("autre", "")).as("NIU vide ignoré").isEmpty();

        com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieEntity regie = em.persistAndFlush(
                com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieEntity.builder().id(UUID.randomUUID())
                        .code("REGIE_ESSAI").nom("Régie Essai")
                        .typeUnite(com.sodepa.erp.tresorerie.regies.infrastructure.entities.TypeUniteRegie.RANCH).build());
        LocalDate jour = LocalDate.of(2026, 12, 1);
        em.persistAndFlush(com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieDepenseEntity.builder()
                .id(UUID.randomUUID()).numeroPiece("DEP-ESSAI-2026-00001").regie(regie).dateDepense(jour)
                .beneficiaire("Garage Central").motif("Carburant").montantDepenseFcfa(new java.math.BigDecimal("30000.00")).build());
        String regieId = regie.getId().toString();
        assertThat(depensesRegie.memeDepense(regieId, "garage central", "30000", jour.toString())).hasSize(1);
        assertThat(depensesRegie.memeDepense(regieId, "garage central", "30000.5", jour.toString())).as("autre montant").isEmpty();
        assertThat(depensesRegie.memeDepense(regieId, "garage central", "30000", jour.plusDays(1).toString())).as("autre jour").isEmpty();

        // Les autres requêtes s'exécutent en base (colonnes, conversions) : rien à retrouver ici.
        String inconnu = UUID.randomUUID().toString();
        assertThat(besoins.memeBesoin(inconnu, List.of("tourteau de coton"))).isEmpty();
        assertThat(dossiers.memeDossier(inconnu, "", "tourteau")).isEmpty();
        assertThat(dossiers.memeDossier(inconnu, inconnu, "")).isEmpty();
        assertThat(receptions.memeDossier(inconnu)).isEmpty();
        assertThat(variablesPaie.memeRubrique(inconnu, inconnu, "prime_risque")).isEmpty();
        assertThat(bovins.memeNaissance(inconnu, "sdp-ndk-2024-0007", "2026-12-01")).isEmpty();
        assertThat(inventaires.memeInventaire(inconnu, "2026")).isEmpty();
        assertThat(approvisionnements.enAttenteMemeRegie(regieId)).isEmpty();
        jdbc.execute("SET session_replication_role = origin");
    }

    private static <F> List<?> existants(RegleDeCreation<F> regle, F formulaire) {
        CleDoublon cle = regle.cle(formulaire).orElseThrow();
        return regle.existants(cle);
    }

    private UtilisateurEntity compte(String identifiant, String nom, String prenom, String email) {
        return em.persistAndFlush(UtilisateurEntity.builder().id(UUID.randomUUID()).username(identifiant).nom(nom)
                .prenom(prenom).email(email).iam(UUID.randomUUID()).natureCompte(NatureCompte.EMPLOYE).build());
    }

    private static CreerEmployeRequest employe(String nom, String prenom, LocalDate naissance, String cnps) {
        return CreerEmployeRequest.builder().nom(nom).prenom(prenom).dateNaissance(naissance).numeroCnps(cnps).build();
    }

    private UniteOrganisationnelleEntity unite(String code, String intitule, UniteOrganisationnelleEntity parent) {
        String chemin = (parent != null ? parent.getMaterializedPath() : "/") + code + "/";
        return em.persistAndFlush(UniteOrganisationnelleEntity.builder().id(UUID.randomUUID()).code(code)
                .intitule(intitule).typeUnite(TypeUniteOrganisationnelle.values()[0]).parent(parent)
                .materializedPath(chemin).dateCreation(LocalDate.of(2026, 1, 1)).build());
    }

    private static ElementProgrammatiqueEntity element(UUID id, String code, String libelle,
                                                       NiveauProgrammatique niveau, UUID parentId) {
        return ElementProgrammatiqueEntity.builder().id(id).code(code).libelle(libelle).niveau(niveau)
                .parentId(parentId).responsableId(parentId == null ? UUID.randomUUID() : null).actif(true)
                .creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build();
    }

    // =========================================================================
    // Lot 5 : créations mises sous circuit
    // =========================================================================

    @Autowired private WorkflowDefinitionRepository circuits;

    @Test
    @DisplayName("une opération sous circuit qui crée une entité compte parmi les demandes en attente de son type")
    void operationsDeCreationEnAttente() {
        jdbc.update("""
                insert into maker_checker_requests (id, entity_name, entity_pk, maker_id, status, applied_patch,
                    created_at, expiration_date, checker_operation_type, cle_doublon)
                values (?, 'OPERATION', ?, 'maker', 'PENDING', '{"operation":"REF_CREATION_LOCALITE","creation":"LOCALITE"}'::jsonb,
                    now(), now() + interval '30 days', 'UPDATE', 'ndokayo|arrondissement|')""",
                UUID.randomUUID(), "REF_CREATION_LOCALITE:" + UUID.randomUUID());
        assertThat(demandes.creationsEnAttenteAvecCle("LOCALITE", "ndokayo|arrondissement|")).hasSize(1);
        assertThat(demandes.creationsEnAttenteAvecCle("SITE_EXPLOITATION", "ndokayo|arrondissement|")).as("autre type").isEmpty();
    }

    @Test
    @DisplayName("les séquences des codes attribués aux créations sous circuit existent")
    void sequencesDesCodes() {
        for (String seq : List.of("seq_code_localite", "seq_code_site_exploitation", "seq_code_race", "seq_code_produit_animal",
                "seq_code_element_sanitaire", "seq_code_norme_abattage", "seq_code_axe_analytique",
                "seq_code_section_analytique", "seq_code_cle_repartition", "seq_code_schema_ecriture",
                "seq_code_famille_referentiel")) {
            assertThat(jdbc.queryForObject("select nextval(?)", Long.class, seq)).as(seq).isPositive();
        }
    }

    @Test
    @DisplayName("référentiel technique : localité par nom, niveau et parent ; parent inconnu refusé")
    void localiteEnBase() {
        jdbc.update("insert into ref_geo_localites (id, code, nom, niveau_administratif, parent_code, actif) values (?, ?, ?, ?, ?, true)",
                UUID.randomUUID(), "LG-2026-0001", "Ndokayo", "ARRONDISSEMENT", "LG-EST");
        RegleSimple<LocaliteGeographiqueEntity> regle = new ReglesCreationReferentielTechnique(jdbc).regleCreationLocalite();

        LocaliteGeographiqueEntity meme = LocaliteGeographiqueEntity.builder().nom("  NDOKAYO ")
                .niveauAdministratif("arrondissement").parentCode("lg-est").build();
        CleDoublon cle = regle.cle(meme).orElseThrow();
        assertThat(cle.bloquante()).isFalse();
        assertThat(regle.existants(cle)).hasSize(1);

        Constats constats = new Constats();
        regle.controler(meme, constats);
        assertThat(constats.liste()).extracting(c -> c.champ()).containsExactly("parentCode");
    }

    @Test
    @DisplayName("référentiel technique : désignation de produit unique (certain), unité de mesure vérifiée")
    void produitEnBase() {
        jdbc.update("insert into ref_unites_mesure (id, code, libelle, symbole, dimension_physique, decimales_autorisees, actif)"
                + " values (?, 'KG', 'Kilogramme', 'kg', 'MASSE_POIDS', 2, true)", UUID.randomUUID());
        jdbc.update("insert into ref_catalogue_produits (id, code, designation, categorie_produit, code_unite_mesure,"
                + " mode_conservation, statut_commercial, actif) values (?, 'CPA-2026-0001', 'Viande bovine désossée',"
                + " 'VIANDE', 'KG', 'FROID', 'COMMERCIALISABLE', true)", UUID.randomUUID());
        RegleSimple<CatalogueProduitAnimalEntity> regle = new ReglesCreationReferentielTechnique(jdbc).regleCreationProduit();

        CatalogueProduitAnimalEntity meme = CatalogueProduitAnimalEntity.builder().designation("VIANDE BOVINE DESOSSEE")
                .categorieProduit("VIANDE").modeConservation("FROID").codeUniteMesure("kg").build();
        CleDoublon cle = regle.cle(meme).orElseThrow();
        assertThat(cle.bloquante()).isTrue();
        assertThat(regle.existants(cle)).hasSize(1);
        Constats constats = new Constats();
        regle.controler(meme, constats);
        assertThat(constats.liste()).as("unité connue, champs remplis").isEmpty();

        meme.setCodeUniteMesure("TONNEAU");
        regle.controler(meme, constats);
        assertThat(constats.liste()).extracting(c -> c.code()).containsExactly("UNITE_INTROUVABLE");
    }

    @Test
    @DisplayName("référentiel technique : code d'unité saisi, unique (certain) ; conversion entre dimensions incompatibles refusée")
    void uniteEtConversionEnBase() {
        jdbc.update("insert into ref_unites_mesure (id, code, libelle, symbole, dimension_physique, decimales_autorisees, actif)"
                + " values (?, 'KG', 'Kilogramme', 'kg', 'MASSE_POIDS', 2, true), (?, 'L', 'Litre', 'l', 'VOLUME', 2, true)",
                UUID.randomUUID(), UUID.randomUUID());
        ReglesCreationReferentielTechnique regles = new ReglesCreationReferentielTechnique(jdbc);
        RegleSimple<UniteMesureEntity> unite = regles.regleCreationUniteMesure();
        CleDoublon cle = unite.cle(UniteMesureEntity.builder().code(" kg ").build()).orElseThrow();
        assertThat(cle.bloquante()).isTrue();
        assertThat(unite.existants(cle)).hasSize(1);

        Constats constats = new Constats();
        regles.regleCreationConversion().controler(RegleConversionUniteEntity.builder().codeUniteSource("KG")
                .codeUniteCible("L").facteurMultiplication(java.math.BigDecimal.ONE).build(), constats);
        assertThat(constats.liste()).extracting(c -> c.code()).containsExactly("CONVERSION_INCOHERENTE");
    }

    @Test
    @DisplayName("analytique : une section se retrouve par son intitulé dans le même axe seulement")
    void sectionEnBase() {
        UUID axe = UUID.randomUUID();
        UUID autre = UUID.randomUUID();
        jdbc.update("insert into axes_analytiques (id, code, intitule, actif) values (?, 'AA-2026-0001', 'Projets', true),"
                + " (?, 'AA-2026-0002', 'Centres de coût', true)", axe, autre);
        jdbc.update("insert into sections_analytiques (id, axe_id, code, intitule, actif) values (?, ?, 'SA-2026-0001', 'Ranch de Ndokayo', true)",
                UUID.randomUUID(), axe);
        RegleSimple<AnalytiqueUseCase.SectionRequest> regle = new ReglesCreationAnalytique(jdbc).regleCreationSectionAnalytique();

        AnalytiqueUseCase.SectionRequest meme = new AnalytiqueUseCase.SectionRequest();
        meme.setAxeId(axe);
        meme.setIntitule("ranch de NDOKAYO");
        assertThat(regle.existants(regle.cle(meme).orElseThrow())).hasSize(1);
        meme.setAxeId(autre);
        assertThat(regle.existants(regle.cle(meme).orElseThrow())).as("autre axe").isEmpty();
        meme.setAxeId(UUID.randomUUID());
        Constats constats = new Constats();
        regle.controler(meme, constats);
        assertThat(constats.liste()).extracting(c -> c.code()).containsExactly("AXE_INTROUVABLE");
    }

    @Test
    @DisplayName("codes saisis uniques : régime fiscal, version d'organigramme, plan de formation par exercice")
    void codesSaisisEnBase() {
        jdbc.update("insert into ref_fiscalite_regimes (id, code, libelle, taux_air_applicable, assujetti_tva, actif)"
                + " values (?, 'REEL', 'Régime du réel', 2.2, true, true)", UUID.randomUUID());
        RegleSimple<RegimeFiscalEntity> regime = new ReglesCreationFiscalite(jdbc).regleCreationRegimeFiscal();
        assertThat(regime.existants(regime.cle(RegimeFiscalEntity.builder().code("reel").build()).orElseThrow())).hasSize(1);

        jdbc.update("insert into organigramme_versions (id, numero_version, libelle, date_effet, statut)"
                + " values (?, 'V2027', 'Réorganisation 2027', date '2027-01-01', 'BROUILLON')", UUID.randomUUID());
        RegleSimple<CreerVersionOrganigrammeInput> version = new ReglesCreationStructuresOrganigramme(jdbc).regleCreationVersionOrganigramme();
        CleDoublon cleVersion = version.cle(new CreerVersionOrganigrammeInput("v2027", "x", null, LocalDate.of(2027, 1, 1))).orElseThrow();
        assertThat(cleVersion.bloquante()).isTrue();
        assertThat(version.existants(cleVersion)).hasSize(1);

        RegleSimple<CreerPlanFormationRequest> plan = new ReglesCreationFormation(jdbc).regleCreationPlanFormation();
        assertThat(plan.existants(plan.cle(CreerPlanFormationRequest.builder().anneeExercice(2031).intitule("x").build())
                .orElseThrow())).isEmpty();
        assertThat(new ReglesCreationMdm(jdbc).regleCreationModeleDocument().existants(
                CleDoublon.certaine("codeModele", "code", "doc_inexistant"))).isEmpty();
    }

    @Test
    @DisplayName("circuits : même cible et même intitulé, aux accents près ; une archive ne compte pas")
    void circuitEnBase() {
        jdbc.update("""
                insert into workflows_definitions (id, code, intitule, domaine, entite, operation, entite_figee, version, actif, date_creation)
                values (?, 'WFD-0001', 'Création d''un tiers', 'GOUVERNANCE', 'TIERS', null, false, 1, true, now()),
                       (?, 'WFD-0002#1', 'Validation banque', 'GOUVERNANCE', 'BANQUE', null, false, 1, false, now())""",
                UUID.randomUUID(), UUID.randomUUID());
        assertThat(circuits.memeCircuit(com.sodepa.erp.share.doublons.CleMetier.de("tiers", null, "CREATION D'UN TIERS"))).hasSize(1);
        assertThat(circuits.memeCircuit(com.sodepa.erp.share.doublons.CleMetier.de("BANQUE", null, "Création d'un tiers"))).as("autre cible").isEmpty();
        assertThat(circuits.memeCircuit(com.sodepa.erp.share.doublons.CleMetier.de("BANQUE", null, "Validation banque"))).as("archive").isEmpty();
    }

    private void demande(String type, String statut, String nature, String cle) {
        jdbc.update("""
                insert into maker_checker_requests (id, entity_name, entity_pk, maker_id, status, applied_patch,
                    created_at, expiration_date, checker_operation_type, cle_doublon)
                values (?, ?, ?, 'maker', ?, '{}'::jsonb, now(), now() + interval '30 days', ?, ?)""",
                UUID.randomUUID(), type, UUID.randomUUID().toString(), statut, nature, cle);
    }

    private UUID operation(String type, String nature, String statut, String cle) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into workflows_operations_en_attente (id, workflow_instance_id, ordre_etape, nature,
                    type_entite, donnees_json, date_saisie, statut, cle_doublon)
                values (?, ?, 1, ?, ?, '{}'::jsonb, now(), ?, ?)""",
                id, UUID.randomUUID(), nature, type, statut, cle);
        return id;
    }
}
