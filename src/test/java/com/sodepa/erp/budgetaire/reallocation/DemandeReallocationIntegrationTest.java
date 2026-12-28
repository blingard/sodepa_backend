package com.sodepa.erp.budgetaire.reallocation;

import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.parametre.application.inputs.ProgrammerValeurInput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.CritereClassement;
import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.LigneReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.PointAnalyse;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.AnalyserReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ClasserReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DemanderReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ClassementOutput.CritereOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtapeReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneReallouableOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.NoteTechniqueOutput.PointAnalyseOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.RecevabiliteOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.SituationReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ClassementReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReponseAnalyse;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.ReallocationRepository;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Demande, classement et analyse d'une réallocation (US-BUD-301 à 303)")
class DemandeReallocationIntegrationTest extends AvecReallocations {

    @Autowired private ParametreBudgetaireAdapter parametres;
    @Autowired private ReallocationRepository reallocations;
    @Autowired private ClassementReallocation classement;

    @Nested
    @DisplayName("US-BUD-301 — demander")
    class Demander {

        @Test
        @DisplayName("Une fiche complète est soumise, numérotée, et attend le Service du Budget")
        void ficheComplete() {
            jeu.habiliter(jeu.ajouterPoste("IT_POSTE_SB", jeu.serviceEngagement), Permissions.ANALYSER_BUDGET_REALLOCATION);
            UUID posteSb = jeu.ajouterPoste("IT_POSTE_SB2", jeu.serviceEngagement);
            jeu.habiliter(posteSb, Permissions.ANALYSER_BUDGET_REALLOCATION);
            String agent = jeu.titulaire(posteSb, "Paul", "Analyste");

            ReallocationDetailOutput d = demandee(DEMANDE);

            ReallocationOutput r = d.reallocation();
            assertThat(r.etat()).isEqualTo(EtatReallocation.SOUMISE);
            assertThat(r.numero()).startsWith("REA-2027-");
            assertThat(r.source().nature()).isEqualTo("Carburant");
            assertThat(r.cible().nature()).isEqualTo("Produits vétérinaires");
            assertThat(r.montant()).isEqualTo(DEMANDE);
            assertThat(d.pieces()).singleElement().satisfies(p -> {
                assertThat(p.type()).isEqualTo("JUSTIFICATIF");
                assertThat(p.nomFichier()).isEqualTo("rapport-technique.pdf");
            });
            assertThat(d.historique()).extracting(EtapeReallocationOutput::action)
                    .containsExactly(ActionReallocation.DEMANDE);
            assertThat(messagesPour(agent)).singleElement()
                    .satisfies(m -> assertThat(m.titre()).isEqualTo("Réallocation à analyser"));
            connecte(AGENT_SB);
            assertThat(boite()).containsExactly(r.id());
            connecte(DAF);
            assertThat(boite()).as("la DAF n'a pas encore à intervenir").isEmpty();
            connecteEnUnite(directeur);
            assertThat(boite()).as("le demandeur n'a rien à faire").isEmpty();
        }

        @Test
        @DisplayName("Toutes les rubriques absentes sont signalées à la fois")
        void rubriquesManquantes() {
            connecteEnUnite(directeur);
            assertThatThrownBy(() -> demandes.demander(new DemanderReallocationInput(carburant, vaccins, DEMANDE,
                    "Vaccins", " ", null, "Impact", null, List.of())))
                    .satisfies(refus("DEMANDE_INCOMPLETE"))
                    .hasMessageContainingAll("la justification technique", "le degré d'urgence", "les risques",
                            "pièce justificative")
                    .extracting(e -> ((ApiException) e).getDetails())
                    .isEqualTo(Map.of("champsManquants", List.of("justification", "urgence", "risques", "pieces")));
            assertThat(reallocations.count()).isZero();
        }

        @Test
        @DisplayName("Une même ligne, une recette, un montant nul ou un budget non exécutoire sont refusés")
        void lignesInvalides() {
            UUID recette = jeu.ligne(jeu.achatVaccins, jeu.ventesBovins, 0L);
            connecteEnUnite(directeur);
            assertThatThrownBy(() -> demandes.demander(fiche(vaccins, vaccins, DEMANDE, DegreUrgence.NORMALE)))
                    .satisfies(refus("LIGNES_IDENTIQUES"));
            assertThatThrownBy(() -> demandes.demander(fiche(recette, vaccins, DEMANDE, DegreUrgence.NORMALE)))
                    .satisfies(refus("LIGNE_DE_RECETTE"));
            assertThatThrownBy(() -> demandes.demander(fiche(carburant, vaccins, 0, DegreUrgence.NORMALE)))
                    .satisfies(refus("MONTANT_INVALIDE"));
            assertThatThrownBy(() -> demandes.demander(fiche(carburant, UUID.randomUUID(), DEMANDE, DegreUrgence.NORMALE)))
                    .satisfies(refus("LIGNE_INTROUVABLE"));

            jeu.exerciceA(EtatExercice.CLOS);
            assertThatThrownBy(() -> demandes.demander(fiche(carburant, vaccins, DEMANDE, DegreUrgence.NORMALE)))
                    .satisfies(refus("BUDGET_NON_EXECUTOIRE"));
        }

        @Test
        @DisplayName("Une des deux lignes au moins est dans le périmètre du demandeur")
        void perimetre() {
            UUID suiviFaro = jeu.ligne(structureFaro, jeu.suiviSanitaire, jeu.produitsVeterinaires, 1_000_000L);
            connecteEnUnite(directeur);
            assertThatThrownBy(() -> demandes.demander(fiche(vaccinsFaro, suiviFaro, 100_000, DegreUrgence.NORMALE)))
                    .isInstanceOf(AccesRefuseException.class);

            ReallocationDetailOutput d = demandes.demander(fiche(vaccinsFaro, vaccins, 100_000, DegreUrgence.NORMALE));

            assertThat(d.recevabilite().source()).as("ce qui reste à une autre structure ne se montre pas").isNull();
            assertThat(d.recevabilite().suffisant()).isNull();
            assertThat(d.recevabilite().cible().disponible()).isEqualTo(10_000_000L);
        }

        @Test
        @DisplayName("La recherche propose les lignes de toutes les structures, sans le disponible des autres")
        void recherche() {
            connecteEnUnite(directeur);
            assertThat(demandes.chercherLignes("carbur")).singleElement().satisfies(l -> {
                assertThat(l.id()).isEqualTo(carburant);
                assertThat(l.disponible()).isEqualTo(40_000_000L);
            });
            assertThat(demandes.chercherLignes("Ranch de Faro")).singleElement().satisfies(l -> {
                assertThat(l.id()).isEqualTo(vaccinsFaro);
                assertThat(l.disponible()).isNull();
            });
            assertThat(demandes.chercherLignes("ventes de bovins")).isEmpty();
            assertThat(demandes.chercherLignes(null)).extracting(LigneReallouableOutput::id)
                    .contains(vaccins, suivi, carburant, vaccinsFaro);
        }

        @Test
        @DisplayName("Le demandeur retire sa demande, avec un motif ; personne d'autre ne le peut")
        void abandon() {
            UUID id = demandee(DEMANDE).reallocation().id();
            connecte(AGENT_SB);
            assertThatThrownBy(() -> demandes.abandonner(new TexteReallocationInput(id, "Erreur")))
                    .satisfies(refus("DEMANDE_D_UN_AUTRE"));
            connecteEnUnite(directeur);
            assertThatThrownBy(() -> demandes.abandonner(new TexteReallocationInput(id, " ")))
                    .satisfies(refus("MOTIF_OBLIGATOIRE"));

            ReallocationDetailOutput d = demandes.abandonner(new TexteReallocationInput(id, "Don de vaccins reçu."));

            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.ABANDONNEE);
            assertThat(d.motifCloture()).isEqualTo("Don de vaccins reçu.");
            assertThat(d.gestes()).isEmpty();
            assertThatThrownBy(() -> analysee(id)).satisfies(refus("ETAT_REALLOCATION"));
        }
    }

    @Nested
    @DisplayName("US-BUD-302 — analyser")
    class Analyser {

        @Test
        @DisplayName("8 000 000 dont 5 000 000 engagés : 3 000 000 disponibles suffisent pour 1 500 000")
        void suffisant() {
            UUID source = sourceEngagee();
            UUID id = demandee(source, vaccins, DEMANDE, DegreUrgence.NORMALE).reallocation().id();

            connecte(AGENT_SB);
            RecevabiliteOutput avant = consultation.consulter(id).recevabilite();
            assertThat(avant.source()).isEqualTo(new SituationReallocationOutput(8_000_000L, 8_000_000L, 0, 5_000_000L,
                    3_000_000L));
            assertThat(avant.suffisant()).isTrue();

            ReallocationDetailOutput d = analysee(id);

            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.ANALYSEE);
            assertThat(d.note().synthese()).startsWith("Le crédit de carburant");
            assertThat(d.note().points()).hasSize(PointAnalyse.values().length)
                    .allMatch(PointAnalyseOutput::satisfait);
            assertThat(d.pieces()).extracting(PieceOutput::type).containsExactlyInAnyOrder("JUSTIFICATIF", "NOTE_TECHNIQUE");
        }

        @Test
        @DisplayName("3 500 000 demandés sur 3 000 000 : non recevable, le montant transférable est donné")
        void nonRecevable() {
            UUID id = demandee(sourceEngagee(), vaccins, 3_500_000L, DegreUrgence.NORMALE).reallocation().id();

            assertThatThrownBy(() -> analysee(id)).satisfies(refus("DEMANDE_NON_RECEVABLE"))
                    .extracting(e -> ((ApiException) e).getDetails())
                    .isEqualTo(Map.of("transferable", 3_000_000L, "montantDemande", 3_500_000L));

            assertThat(consultation.consulter(id).recevabilite().transferable()).isEqualTo(3_000_000L);
            assertThat(consultation.consulter(id).reallocation().etat()).isEqualTo(EtatReallocation.SOUMISE);
            ReallocationDetailOutput classee = analyses.classerSansSuite(new TexteReallocationInput(id, "Crédit insuffisant."));
            assertThat(classee.reallocation().etat()).isEqualTo(EtatReallocation.REJETEE);
            assertThat(messagesPour(directeur)).singleElement()
                    .satisfies(m -> assertThat(m.message()).contains("Crédit insuffisant."));
        }

        private UUID sourceEngagee() {
            UUID source = jeu.ligne(jeu.suiviSanitaire, jeu.ajouterNature("6054", "Entretien"), 8_000_000L);
            ouvrir(source, 8_000_000L);
            engager(source, 5_000_000L);
            return source;
        }

        @Test
        @DisplayName("Chaque point a sa réponse, un point non satisfait s'explique, la note est jointe")
        void noteIncomplete() {
            UUID id = demandee(DEMANDE).reallocation().id();
            connecte(AGENT_SB);
            assertThatThrownBy(() -> analysee(id, List.of(new ReponseAnalyse(PointAnalyse.OBJET_SOCIAL, true, null))))
                    .satisfies(refus("ANALYSE_INCOMPLETE"));
            assertThatThrownBy(() -> analysee(id, avec(PointAnalyse.TRESORERIE, " ")))
                    .satisfies(refus("OBSERVATION_OBLIGATOIRE"));
            assertThatThrownBy(() -> analyses.analyser(new AnalyserReallocationInput(id, " ", toutSatisfait(), pdf("note"))))
                    .satisfies(refus("SYNTHESE_OBLIGATOIRE"));
            assertThatThrownBy(() -> analyses.analyser(new AnalyserReallocationInput(id, "Synthèse", toutSatisfait(), null)))
                    .isInstanceOf(ApiException.class);
        }

        @Test
        @DisplayName("Une incidence sur la performance relève le niveau de la demande")
        void niveauReleve() {
            UUID id = demandee(DEMANDE).reallocation().id();

            ReallocationDetailOutput d = analysee(id, avec(PointAnalyse.PERFORMANCE, "La cible P01-3 n'est plus tenable."));

            assertThat(d.reallocation().niveau()).isEqualTo(3);
            assertThat(d.classement().criteres()).extracting(CritereOutput::critere)
                    .containsExactly(PointAnalyse.PERFORMANCE.critere());
        }

        @Test
        @DisplayName("La DAF renvoie la note à l'analyse ; l'agent peut la reprendre, la DAF proposer ensuite")
        void renvoi() {
            UUID id = demandee(DEMANDE).reallocation().id();
            analysee(id);
            connecte(DAF);
            ReallocationDetailOutput renvoyee = analyses.renvoyer(new TexteReallocationInput(id, "Précisez la trésorerie."));
            assertThat(renvoyee.reallocation().etat()).isEqualTo(EtatReallocation.SOUMISE);
            assertThat(renvoyee.motifRetour()).isEqualTo("Précisez la trésorerie.");

            assertThat(analysee(id).motifRetour()).isNull();
            assertThat(proposee(id).reallocation().etat()).isEqualTo(EtatReallocation.A_DECIDER);
        }
    }

    @Nested
    @DisplayName("US-BUD-303 — classer")
    class Classer {

        @Test
        @DisplayName("Le tableau du guide : seuil, structures, investissement")
        void tableauDuGuide() {
            UUID investissement = jeu.ligne(jeu.achatVaccins,
                    jeu.ajouterNature("2441", "Matériel", SectionBudgetaire.INVESTISSEMENT), 30_000_000L);
            UUID subventionnee = jeu.ligneFinancee(jeu.suiviSanitaire, jeu.ajouterNature("6055", "Médicaments"),
                    jeu.ajouterSource("IT-ETAT", TypeSourceFinancement.SUBVENTION), 30_000_000L);

            assertThat(niveau(vaccins, suivi, 400_000)).isEqualTo(1);
            assertThat(niveau(vaccins, suivi, 500_000)).as("5 % exactement").isEqualTo(1);
            assertThat(niveau(vaccins, suivi, 500_001)).as("un franc de plus").isEqualTo(2);
            assertThat(niveau(vaccins, suivi, 800_000)).isEqualTo(2);
            assertThat(niveau(vaccins, vaccinsFaro, 300_000)).as("entre structures").isEqualTo(2);
            assertThat(niveau(investissement, vaccins, 1_000_000)).isEqualTo(3);
            assertThat(niveau(vaccins, investissement, 100_000)).isEqualTo(3);
            assertThat(niveau(subventionnee, vaccins, 100_000)).as("subvention").isEqualTo(3);
        }

        @Test
        @DisplayName("Deux demandes de 3 % sur la même ligne font 6 % : la seconde est de niveau 2")
        void cumul() {
            assertThat(demandee(vaccins, suivi, 300_000, DegreUrgence.NORMALE).reallocation().niveau()).isEqualTo(1);

            ReallocationDetailOutput seconde = demandee(vaccins, suivi, 300_000, DegreUrgence.NORMALE);

            assertThat(seconde.reallocation().niveau()).isEqualTo(2);
            assertThat(seconde.classement().dejaRealloue()).isEqualTo(300_000L);
            assertThat(seconde.classement().taux()).isEqualByComparingTo("6");
            assertThat(seconde.classement().criteres()).extracting(CritereOutput::critere)
                    .containsExactly(CritereClassement.DEPASSEMENT);
        }

        @Test
        @DisplayName("Une demande abandonnée ne compte plus dans le cumul")
        void cumulSansLesAbandons() {
            UUID id = demandee(vaccins, suivi, 300_000, DegreUrgence.NORMALE).reallocation().id();
            demandes.abandonner(new TexteReallocationInput(id, "Doublon."));

            assertThat(niveau(vaccins, suivi, 300_000)).isEqualTo(1);
        }

        @Test
        @DisplayName("Un seuil porté à 10 % vaut à sa date d'effet ; une demande déjà soumise garde son niveau")
        void seuilDate() {
            LocalDate effet = LocalDate.of(2027, 3, 1);
            connecte(CHEF_BUDGET);
            UUID demande = parametres.initProgrammer(new ProgrammerValeurInput(
                    CodeParametre.REALLOCATION_SEUIL_SIMPLE.name(), BigDecimal.TEN, effet, "Note n° 012/DG")).requestId();
            connecte(VALIDATEUR);
            parametres.decider(new DeciderDemandeInput(demande, MakerCheckerStatus.ACCEPTED, null));
            em.flush();
            em.clear();
            List<LigneReallocation> lignes = reallocations.lignes(List.of(vaccins, suivi));
            LigneReallocation source = lignes.stream().filter(l -> l.id().equals(vaccins)).findFirst().orElseThrow();
            LigneReallocation cible = lignes.stream().filter(l -> l.id().equals(suivi)).findFirst().orElseThrow();

            assertThat(classement.classer(source, cible, 800_000, effet.minusDays(1)).niveau())
                    .isEqualTo(NiveauReallocation.NIVEAU_2);
            assertThat(classement.classer(source, cible, 800_000, effet).niveau())
                    .isEqualTo(NiveauReallocation.NIVEAU_1);

            UUID soumise = demandee(vaccins, suivi, 800_000, DegreUrgence.NORMALE).reallocation().id();
            assertThat(analysee(soumise).classement().seuil()).as("la table du jour de la demande")
                    .isEqualByComparingTo("5");
            assertThat(consultation.consulter(soumise).reallocation().niveau()).isEqualTo(2);
        }

        private int niveau(UUID source, UUID cible, long montant) {
            connecteEnUnite(directeur);
            return demandes.classer(new ClasserReallocationInput(source, cible, montant)).niveau();
        }
    }
}
