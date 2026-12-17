package com.sodepa.erp.workflow;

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
