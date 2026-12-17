package com.sodepa.erp.workflow;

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

    private static ElementProgrammatiqueEntity element(UUID id, String code, String libelle,
                                                       NiveauProgrammatique niveau, UUID parentId) {
        return ElementProgrammatiqueEntity.builder().id(id).code(code).libelle(libelle).niveau(niveau)
                .parentId(parentId).responsableId(parentId == null ? UUID.randomUUID() : null).actif(true)
                .creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build();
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
