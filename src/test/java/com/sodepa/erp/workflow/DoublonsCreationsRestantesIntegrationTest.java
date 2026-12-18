package com.sodepa.erp.workflow;

import com.sodepa.erp.comptabilite.generale.application.inputs.LigneReleveInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ReleveManuelInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.SyncInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.ReglesCreationReleveBancaire;
import com.sodepa.erp.dashboard.application.ImportFichesMdm;
import com.sodepa.erp.dashboard.infrastructure.adapter.regles.ReglesCreationMdm;
import com.sodepa.erp.dashboard.infrastructure.entities.FamilleReferentielEntity;
import com.sodepa.erp.dashboard.infrastructure.entities.FicheReferentielVersionEntity;
import com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation;
import com.sodepa.erp.formation.infrastructure.entities.TypeStage;
import com.sodepa.erp.formation.presentation.requests.CreerActionFormationRequest;
import com.sodepa.erp.formation.presentation.requests.EnregistrerStagiaireRequest;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedReglesCreation;
import com.sodepa.erp.ged.core.application.GedDossierService.CreateDossierCommand;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CreateCorrespondantRequest;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.notification.application.template.SafeHtmlTemplateEngine;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.notification.infrastructure.entities.NotificationRuleEntity;
import com.sodepa.erp.notification.infrastructure.regles.ReglesCreationNotification;
import com.sodepa.erp.notification.presentation.dto.UpsertNotificationRuleRequest;
import com.sodepa.erp.organigramme.application.inputs.CreerObjectifInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.ReglesCreationStructuresOrganigramme;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleSimple;
import com.sodepa.erp.support.PostgresIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Les créations mises sous circuit en dernier (formation, objectifs,
 * notifications, relevés, fiches MDM, GED) retrouvent leurs doublons en
 * base : clés calculées en SQL comme en Java.
 */
class DoublonsCreationsRestantesIntegrationTest extends PostgresIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private TestEntityManager em;

    @Test
    @DisplayName("formation : action par plan et thème, stagiaire par nom et date de début ; plan inconnu refusé")
    void formationEnBase() {
        jdbc.execute("SET session_replication_role = replica");
        UUID plan = UUID.randomUUID();
        jdbc.update("insert into rh_formation_actions (id, plan_id, code, theme, domaine, donne_droit_reclassement)"
                + " values (?, ?, 'ACT-FORM-2031-001', 'Sécurité des abattoirs', 'HYGIENE', false)", UUID.randomUUID(), plan);
        jdbc.update("insert into rh_stages (id, code_dossier, nom_prenom_stagiaire, type_stage, structure_accueil, date_debut,"
                + " date_fin, statut, rallonge_accordee) values (?, 'STG-2031-0001', 'Mballa Éric', 'ACADEMIQUE', 'DAF',"
                + " date '2031-03-01', date '2031-06-01', 'EN_COURS', false)", UUID.randomUUID());
        ReglesCreationActivitesFormation regles = new ReglesCreationActivitesFormation(jdbc,
                new com.sodepa.erp.formation.application.EligibiliteReclassement(new org.springframework.beans.factory.support.StaticListableBeanFactory()
                        .getBeanProvider(com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService.class)));

        RegleSimple<CreerActionFormationRequest> action = regles.regleCreationActionFormation();
        CreerActionFormationRequest meme = CreerActionFormationRequest.builder().planId(plan)
                .theme("  securite des ABATTOIRS ").domaine("HYGIENE").build();
        CleDoublon cle = action.cle(meme).orElseThrow();
        assertThat(cle.bloquante()).isFalse();
        assertThat(action.existants(cle)).hasSize(1);
        Constats constats = new Constats();
        action.controler(meme, constats);
        assertThat(constats.liste()).extracting(Constat::code).containsExactly("PLAN_INTROUVABLE");

        RegleSimple<EnregistrerStagiaireRequest> stagiaire = regles.regleCreationStagiaire();
        EnregistrerStagiaireRequest stage = EnregistrerStagiaireRequest.builder().nomPrenomStagiaire("MBALLA eric")
                .typeStage(TypeStage.ACADEMIQUE).structureAccueil("DAF")
                .dateDebut(LocalDate.of(2031, 3, 1)).dateFin(LocalDate.of(2031, 2, 1)).build();
        assertThat(stagiaire.existants(stagiaire.cle(stage).orElseThrow())).hasSize(1);
        Constats periode = new Constats();
        stagiaire.controler(stage, periode);
        assertThat(periode.liste()).extracting(Constat::code).containsExactly("PERIODE_INVALIDE");
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("objectif d'unité : même intitulé, même unité, même exercice ; unité inconnue refusée")
    void objectifEnBase() {
        jdbc.execute("SET session_replication_role = replica");
        UUID unite = UUID.randomUUID();
        jdbc.update("insert into objectifs_unites (id, unite_id, intitule, unite_mesure, valeur_cible, valeur_realisee,"
                + " taux_atteinte, annee_exercice, statut) values (?, ?, 'Têtes vendues', 'TETES', 500, 0, 0, 2031, 'NON_DEMARRE')",
                UUID.randomUUID(), unite);
        RegleSimple<CreerObjectifInput> regle = new ReglesCreationStructuresOrganigramme(jdbc).regleCreationObjectifUnite();
        CreerObjectifInput meme = CreerObjectifInput.builder().uniteId(unite).intitule("TETES VENDUES")
                .valeurCible(BigDecimal.TEN).anneeExercice(2031).build();
        assertThat(regle.existants(regle.cle(meme).orElseThrow())).hasSize(1);
        CreerObjectifInput autreAnnee = CreerObjectifInput.builder().uniteId(unite).intitule("Têtes vendues")
                .valeurCible(BigDecimal.TEN).anneeExercice(2032).build();
        assertThat(regle.existants(regle.cle(autreAnnee).orElseThrow())).isEmpty();
        Constats constats = new Constats();
        regle.controler(meme, constats);
        assertThat(constats.liste()).extracting(Constat::code).containsExactly("UNITE_INTROUVABLE");
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("règle de notification : une règle existante se modifie (pas de clé) ; une nouvelle porte une clé certaine")
    void regleDeNotificationEnBase() {
        em.persistAndFlush(NotificationRuleEntity.builder().typeEvenement("PAIE_CLOTUREE").canal(CanalNotification.EMAIL).build());
        RegleSimple<UpsertNotificationRuleRequest> regle =
                new ReglesCreationNotification(jdbc, new SafeHtmlTemplateEngine()).regleCreationRegleNotification();

        UpsertNotificationRuleRequest modification = new UpsertNotificationRuleRequest(" paie_cloturee ", CanalNotification.EMAIL,
                true, false, 10, null, null);
        assertThat(regle.cle(modification)).isEmpty();

        UpsertNotificationRuleRequest creation = new UpsertNotificationRuleRequest("PAIE_CLOTUREE", CanalNotification.SMS,
                true, false, 10, CanalNotification.SMS, null);
        CleDoublon cle = regle.cle(creation).orElseThrow();
        assertThat(cle.bloquante()).isTrue();
        assertThat(regle.existants(cle)).isEmpty();
        Constats constats = new Constats();
        regle.controler(creation, constats);
        assertThat(constats.liste()).extracting(Constat::code).containsExactly("CANAL_DE_SECOURS_IDENTIQUE");
    }

    @Test
    @DisplayName("relevé bancaire : même banque, même date — probable en saisie, certain en synchronisation ; soldes contrôlés")
    void releveEnBase() {
        jdbc.execute("SET session_replication_role = replica");
        UUID banque = UUID.randomUUID();
        jdbc.update("insert into releves_bancaires (id, banque_id, date_releve, solde_initial, solde_final, valide)"
                + " values (?, ?, date '2026-10-31', 100, 150, false)", UUID.randomUUID(), banque);
        ReglesCreationReleveBancaire regles = new ReglesCreationReleveBancaire(jdbc);

        ReleveManuelInput saisie = new ReleveManuelInput(banque, LocalDate.of(2026, 10, 31), new BigDecimal("100"),
                new BigDecimal("140"), List.of(new LigneReleveInput(LocalDate.of(2026, 10, 30), "Virement", new BigDecimal("50"))), null);
        CleDoublon probable = regles.regleCreationReleveManuel().cle(saisie).orElseThrow();
        assertThat(probable.bloquante()).isFalse();
        assertThat(regles.regleCreationReleveManuel().existants(probable)).hasSize(1);
        Constats constats = new Constats();
        regles.regleCreationReleveManuel().controler(saisie, constats);
        assertThat(constats.liste()).extracting(Constat::code).containsExactly("BANQUE_INTROUVABLE", "SOLDES_INCOHERENTS");

        CleDoublon certaine = regles.regleCreationReleveSynchronise()
                .cle(new SyncInput(banque, LocalDate.of(2026, 10, 31), BigDecimal.ZERO)).orElseThrow();
        assertThat(certaine.bloquante()).isTrue();
        assertThat(certaine.valeur()).isEqualTo(probable.valeur());
        assertThat(regles.regleCreationReleveSynchronise().existants(certaine)).hasSize(1);
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("fiche MDM : libellé dans la famille (une ligne par fiche) ; nouvelle version sans clé ; masque du code ; import")
    void ficheMdmEnBase() {
        em.persistAndFlush(FamilleReferentielEntity.builder().code("SITE").libelle("Sites").sousDomaine("PASTORAL")
                .proprietaireMetier("DPA").regexValidationCode("^STE-[0-9]{4}$").build());
        for (int version = 1; version <= 2; version++) {
            em.persistAndFlush(FicheReferentielVersionEntity.builder().codeFamille("SITE").codeFiche("STE-0001")
                    .libelle("Ranch de Ndokayo").numeroVersion(version).build());
        }
        ReglesCreationMdm regles = new ReglesCreationMdm(jdbc);
        RegleSimple<FicheReferentielVersionEntity> fiche = regles.regleCreationFicheMdm();

        FicheReferentielVersionEntity nouvelle = FicheReferentielVersionEntity.builder().codeFamille("site")
                .libelle("RANCH DE NDOKAYO").build();
        assertThat(fiche.existants(fiche.cle(nouvelle).orElseThrow())).as("une seule fiche, deux versions").hasSize(1);
        FicheReferentielVersionEntity version = FicheReferentielVersionEntity.builder().codeFamille("SITE")
                .codeFiche("ste-0001").libelle("Ranch de Ndokayo").build();
        assertThat(fiche.cle(version)).as("nouvelle version").isEmpty();

        Constats constats = new Constats();
        fiche.controler(FicheReferentielVersionEntity.builder().codeFamille("SITE").codeFiche("X-1").libelle("y").build(), constats);
        assertThat(constats.liste()).extracting(Constat::code).containsExactly("CODE_NON_CONFORME");

        Constats lot = new Constats();
        regles.regleImportFichesMdm().controler(new ImportFichesMdm("INCONNUE", List.of(Map.of("libelle", "x")), null, null), lot);
        assertThat(lot.liste()).extracting(Constat::code).containsExactly("FAMILLE_INTROUVABLE");
    }

    @Test
    @DisplayName("GED : code de dossier et raison sociale par tenant (certains) ; document à éliminer inconnu refusé")
    void gedEnBase() {
        jdbc.update("insert into ged_dossier (id, tenant_id, code, nom, materialized_path, confidentialite_defaut, herite_acl, cree_le)"
                + " values (?, 'default', 'DAF-ESSAI', 'Direction financière', '/DAF-ESSAI/', 'RESTREINT_UNITE', true, now())",
                UUID.randomUUID());
        jdbc.update("insert into gec_correspondant (id, tenant_id, type_correspondant, raison_sociale, actif, cree_le)"
                + " values (?, 'default', 'ADMINISTRATION', 'MINEPIA — Direction Générale', true, now())", UUID.randomUUID());
        GedIdentityPort identite = mock(GedIdentityPort.class);
        when(identite.getCurrentActor()).thenReturn(Optional.empty());
        SodepaGedReglesCreation regles = new SodepaGedReglesCreation(jdbc, identite, new GedProperties(), null);

        RegleSimple<CreateDossierCommand> dossier = regles.regleCreationDossierGed();
        CleDoublon cle = dossier.cle(new CreateDossierCommand(null, "daf-essai", "Autre nom", null, null, null)).orElseThrow();
        assertThat(cle.bloquante()).isTrue();
        assertThat(dossier.existants(cle)).hasSize(1);
        Constats constats = new Constats();
        dossier.controler(new CreateDossierCommand(UUID.randomUUID(), "A", "", null, null, null), constats);
        assertThat(constats.liste()).extracting(Constat::code)
                .containsExactly("CODE_INVALIDE", "CHAMP_OBLIGATOIRE", "DOSSIER_INTROUVABLE");

        RegleSimple<CreateCorrespondantRequest> correspondant = regles.regleCreationCorrespondantGec();
        assertThat(correspondant.existants(correspondant.cle(new CreateCorrespondantRequest("ADMINISTRATION",
                "minepia - direction generale", null, null, null, null)).orElse(null))).isEmpty();
        assertThat(correspondant.existants(correspondant.cle(new CreateCorrespondantRequest("ADMINISTRATION",
                "MINEPIA — direction générale", null, null, null, null)).orElseThrow())).hasSize(1);

        Constats elimination = new Constats();
        regles.regleCreationEliminationGed().controler(List.of(UUID.randomUUID()), elimination);
        assertThat(elimination.liste()).extracting(Constat::code).containsExactly("DOCUMENT_INTROUVABLE");
    }
}
