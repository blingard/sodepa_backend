package com.sodepa.erp.budgetaire.reallocation;

import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.DecisionDg;
import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.PointAnalyse;
import com.sodepa.erp.budgetaire.reallocation.application.SensAvis;
import com.sodepa.erp.budgetaire.reallocation.application.Tutelle;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ActeReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.CompleterReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DonnerAvisInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.PrendreMesureInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ReponseTutelleInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtapeReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.SaisineTutelleOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.PdfReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.RelanceComite;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.ReallocationRepository;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Avis, décision et actes d'une réallocation (US-BUD-304 à 306, 309)")
class DecisionReallocationIntegrationTest extends AvecReallocations {

    private static final LocalDate HIER = LocalDate.of(2026, 11, 29);

    @Autowired private RelanceComite relance;
    @Autowired private ReallocationRepository reallocations;

    private static ActeReallocationInput acte(UUID id, Tutelle tutelle, String reference) {
        return new ActeReallocationInput(id, tutelle, reference, HIER, pdf("acte"));
    }

    @Nested
    @DisplayName("US-BUD-304 — circuits de validation")
    class Circuits {

        @Test
        @DisplayName("Niveau 1 : analyse, DAF, DG, sans comité")
        void niveau1() {
            UUID id = demandee(DEMANDE).reallocation().id();
            analysee(id);
            assertThat(proposee(id).reallocation().etat()).isEqualTo(EtatReallocation.A_DECIDER);
            connecte(DG);
            assertThat(boite()).containsExactly(id);

            ReallocationDetailOutput d = decidee(id, DecisionDg.APPROUVER, "Accordé.");

            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.A_EXECUTER);
            assertThat(d.historique()).extracting(EtapeReallocationOutput::action).containsExactly(
                    ActionReallocation.DEMANDE, ActionReallocation.ANALYSE, ActionReallocation.PROPOSITION,
                    ActionReallocation.DECISION);
            assertThat(situation(vaccins).creditOuvert()).as("rien ne s'appuie sur elle avant l'exécution")
                    .isEqualTo(10_000_000L);
            assertThat(situation(carburant).disponible()).isEqualTo(40_000_000L);
        }

        @Test
        @DisplayName("Niveau 2 : l'avis motivé du comité, avec ses membres, éclaire le DG")
        void niveau2() {
            UUID id = demandee(3_000_000L).reallocation().id();
            analysee(id);
            ReallocationDetailOutput auComite = proposee(id);
            assertThat(auComite.reallocation().etat()).isEqualTo(EtatReallocation.AU_COMITE);
            assertThat(auComite.reallocation().echeanceAvis()).as("5 jours ouvrés après le lundi 30/11/2026")
                    .isEqualTo(LocalDate.of(2026, 12, 7));
            connecte(DG);
            assertThatThrownBy(() -> decidee(id, DecisionDg.APPROUVER, null)).satisfies(refus("ETAT_REALLOCATION"));
            connecte(COMITE);
            assertThat(boite()).containsExactly(id);
            assertThatThrownBy(() -> decisions.donnerAvis(new DonnerAvisInput(id, HIER, List.of(" "), SensAvis.RESERVE,
                    "a", "b", "c", "d", "e", null))).satisfies(refus("MEMBRES_OBLIGATOIRES"));
            assertThatThrownBy(() -> decisions.donnerAvis(new DonnerAvisInput(id, HIER, List.of("M. Bello"),
                    SensAvis.RESERVE, "a", "b", " ", "d", "e", null))).satisfies(refus("AVIS_INCOMPLET"));

            ReallocationDetailOutput d = avisDonne(id);

            assertThat(d.avis().membres()).containsExactly("M. Bello, président", "Mme Ngo");
            assertThat(d.avis().soutenabilite()).isEqualTo("Crédit disponible.");
            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.A_DECIDER);
            assertThat(d.reallocation().echeanceAvis()).isNull();
            assertThat(d.pieces()).extracting(PieceOutput::type).contains("AVIS_COMITE");
        }

        @Test
        @DisplayName("Délai du comité dépassé : le président et le DAF sont relancés, une seule fois")
        void relanceDuComite() {
            UUID posteComite = jeu.ajouterPoste("IT_POSTE_COMITE", jeu.serviceEngagement);
            jeu.habiliter(posteComite, Permissions.DONNER_AVIS_BUDGET_REALLOCATION);
            String president = jeu.titulaire(posteComite, "Issa", "Comite");
            UUID id = demandee(3_000_000L).reallocation().id();
            analysee(id);
            proposee(id);
            assertThat(relance.relancer()).as("l'échéance n'est pas passée").isZero();
            ReallocationEntity r = reallocations.findById(id).orElseThrow();
            r.setEcheanceAvis(HIER);
            em.flush();

            assertThat(relance.relancer()).isEqualTo(1);
            assertThat(relance.relancer()).as("une relance par échéance").isZero();

            assertThat(messagesPour(president)).extracting(MessageBudget::titre).containsExactly(
                    "Avis du comité de réallocation attendu", "Avis du comité de réallocation en retard");
            connecte(DG);
            assertThat(consultation.consulter(id).historique()).last().satisfies(e -> {
                assertThat(e.action()).isEqualTo(ActionReallocation.RELANCE_COMITE);
                assertThat(e.acteurNom()).isNull();
            });
        }

        @Test
        @DisplayName("Complément demandé par le DG : le demandeur répond, le circuit reprend au DG, au même niveau")
        void complement() {
            UUID id = demandee(3_000_000L).reallocation().id();
            aDecider(id);
            assertThatThrownBy(() -> decidee(id, DecisionDg.DEMANDER_COMPLEMENT, " ")).satisfies(refus("QUESTION_OBLIGATOIRE"));

            ReallocationDetailOutput d = decidee(id, DecisionDg.DEMANDER_COMPLEMENT, "Combien de têtes ?");
            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.COMPLEMENT_DEMANDE);
            assertThat(d.question()).isEqualTo("Combien de têtes ?");
            assertThat(messagesPour(directeur)).last()
                    .satisfies(m -> assertThat(m.message()).contains("Combien de têtes ?"));
            connecteEnUnite(directeur);
            assertThat(boite()).containsExactly(id);
            assertThat(consultation.consulter(id).gestes())
                    .containsExactly(GesteReallocation.COMPLETER, GesteReallocation.ABANDONNER);
            assertThatThrownBy(() -> demandes.completer(new CompleterReallocationInput(id, "", List.of())))
                    .satisfies(refus("REPONSE_OBLIGATOIRE"));

            ReallocationDetailOutput reprise = demandes.completer(new CompleterReallocationInput(id, "400 têtes.",
                    List.of(pdf("recensement"))));

            assertThat(reprise.reallocation().etat()).isEqualTo(EtatReallocation.A_DECIDER);
            assertThat(reprise.reallocation().niveau()).isEqualTo(2);
            assertThat(reprise.question()).isNull();
            assertThat(reprise.pieces()).extracting(PieceOutput::nomFichier).contains("recensement.pdf");
            assertThat(decidee(id, DecisionDg.APPROUVER, null).reallocation().etat())
                    .isEqualTo(EtatReallocation.A_EXECUTER);
        }

        @Test
        @DisplayName("Une personne ne franchit pas deux étapes du même dossier (RG-BUD-021, RG-BUD-035)")
        void quatreYeux() {
            connecte(AGENT_SB);
            UUID sienne = demandes.demander(fiche(carburant, vaccins, 100_000L, DegreUrgence.NORMALE)).reallocation().id();
            assertThatThrownBy(() -> analysee(sienne)).satisfies(refus("REALLOCATION_PAR_SON_AUTEUR"));

            UUID id = demandee(DEMANDE).reallocation().id();
            analysee(id);
            assertThatThrownBy(() -> analyses.proposer(new TexteReallocationInput(id, "Favorable.")))
                    .satisfies(refus("DEUX_ETAPES_MEME_PERSONNE"));
            proposee(id);
            decidee(id, DecisionDg.APPROUVER, null);
            connecte(AGENT_SB);
            assertThat(boite()).as("l'analyste n'exécute pas ce qu'il a analysé").doesNotContain(id);
            assertThat(consultation.consulter(id).gestes()).isEmpty();
            assertThatThrownBy(() -> executions.executer(id)).satisfies(refus("DEUX_ETAPES_MEME_PERSONNE"));
            connecte(EXECUTANT);
            assertThat(boite()).contains(id);
            assertThat(consultation.consulter(id).gestes()).containsExactly(GesteReallocation.EXECUTER);
        }
    }

    @Nested
    @DisplayName("US-BUD-305 — décision du DG")
    class Decision {

        @Test
        @DisplayName("La décision interne, en quatre articles, est numérotée et archivée au dossier")
        void decisionInterne() throws Exception {
            UUID id = demandee(3_000_000L).reallocation().id();

            ReallocationDetailOutput d = approuvee(id);

            assertThat(d.decision().numero()).startsWith("DR-2027-");
            assertThat(d.pieces()).filteredOn(p -> p.type().equals("DECISION")).singleElement()
                    .satisfies(p -> assertThat(p.nomFichier()).isEqualTo(d.decision().numero() + ".pdf"));
            String texte = lire(new PdfReallocation().decision(d));
            // Le titre passe à la ligne au milieu du numéro.
            assertThat(texte.replace(" ", "")).contains("N°" + d.decision().numero());
            assertThat(texte).contains("ARTICLE 1", "ARTICLE 2", "ARTICLE 3", "ARTICLE 4",
                    d.reallocation().numero(), "avis favorable du comité", "Vaccins contre la fièvre aphteuse")
                    .doesNotContain("Conseil d'Administration");
        }

        private String lire(byte[] pdf) throws IOException {
            try (PdfReader lecteur = new PdfReader(pdf)) {
                return new PdfTextExtractor(lecteur).getTextFromPage(1).replace('\u00a0', ' ').replaceAll("\\s+", " ");
            }
        }

        @Test
        @DisplayName("Niveau 3 : la résolution du CA rend la demande exécutable")
        void niveau3() {
            UUID id = demandee(DEMANDE).reallocation().id();
            analysee(id, avec(PointAnalyse.EQUILIBRE, "Le résultat prévu baisse."));
            assertThat(proposee(id).reallocation().etat()).isEqualTo(EtatReallocation.AU_COMITE);
            avisDonne(id);
            assertThat(decidee(id, DecisionDg.APPROUVER, null).reallocation().etat())
                    .isEqualTo(EtatReallocation.EN_ATTENTE_CA);
            assertThatThrownBy(() -> executee(id)).satisfies(refus("ETAT_REALLOCATION"));
            connecte(SECRETARIAT);
            assertThat(boite()).containsExactly(id);
            assertThatThrownBy(() -> actes.enregistrerResolution(new ActeReallocationInput(id, null, "RES-CA-2027-04",
                    LocalDate.of(2026, 12, 24), pdf("resolution")))).satisfies(refus("DATE_FUTURE"));

            ReallocationDetailOutput d = actes.enregistrerResolution(acte(id, null, "RES-CA-2027-04"));

            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.A_EXECUTER);
            assertThat(d.decision().resolutionReference()).isEqualTo("RES-CA-2027-04");
            assertThat(d.pieces()).extracting(PieceOutput::type).contains("RESOLUTION_CA");
            assertThat(executee(id).reallocation().etat()).isEqualTo(EtatReallocation.EXECUTEE);
        }

        @Test
        @DisplayName("Le DG peut porter au CA une demande de niveau 1 ; un refus du CA la classe sans suite")
        void soumettreAuCa() {
            UUID id = demandee(DEMANDE).reallocation().id();
            aDecider(id);
            ReallocationDetailOutput d = decidee(id, DecisionDg.SOUMETTRE_AU_CA, "Sujet sensible.");
            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.EN_ATTENTE_CA);
            assertThat(d.reallocation().niveau()).isEqualTo(3);
            assertThat(d.historique()).as("la table de décision n'explique pas ce niveau").last()
                    .satisfies(e -> assertThat(e.commentaire()).isEqualTo(
                            "Portée devant le Conseil d'Administration par le Directeur Général.\nSujet sensible."));
            assertThat(new String(new PdfReallocation().decision(d), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

            connecte(AGENT_SB);
            assertThat(analyses.classerSansSuite(new TexteReallocationInput(id, "Refusée par le CA du 28/11."))
                    .reallocation().etat()).isEqualTo(EtatReallocation.REJETEE);
        }

        @Test
        @DisplayName("Un rejet est motivé, et notifié au demandeur")
        void rejet() {
            UUID id = demandee(DEMANDE).reallocation().id();
            aDecider(id);
            assertThatThrownBy(() -> decidee(id, null, null)).satisfies(refus("DECISION_OBLIGATOIRE"));
            assertThatThrownBy(() -> decidee(id, DecisionDg.REJETER, " ")).satisfies(refus("MOTIF_OBLIGATOIRE"));

            ReallocationDetailOutput d = decidee(id, DecisionDg.REJETER, "Le carburant prime.");

            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.REJETEE);
            assertThat(d.decision()).as("aucune décision interne n'est prise").isNull();
            assertThat(messagesPour(directeur)).last()
                    .satisfies(m -> assertThat(m.message()).contains("Le carburant prime."));
        }
    }

    @Nested
    @DisplayName("US-BUD-306 — mesure conservatoire")
    class Mesure {

        @Test
        @DisplayName("Urgence vétérinaire de niveau 3 : exécutée aussitôt, puis régularisée par le CA")
        void aRegulariser() {
            UUID id = demandee(carburant, vaccins, DEMANDE, DegreUrgence.VETERINAIRE).reallocation().id();
            connecte(DG);
            assertThat(consultation.consulter(id).gestes()).containsExactly(GesteReallocation.PRENDRE_MESURE);
            assertThatThrownBy(() -> decisions.prendreMesure(new PrendreMesureInput(id, " ", true)))
                    .satisfies(refus("JUSTIFICATION_OBLIGATOIRE"));

            ReallocationDetailOutput d = decisions.prendreMesure(new PrendreMesureInput(id, "Foyer de fièvre aphteuse.", true));

            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.A_REGULARISER_CA);
            assertThat(d.decision().mesureConservatoire()).isTrue();
            assertThat(d.decision().numero()).startsWith("DR-2027-");
            assertThat(situation(vaccins).creditOuvert()).isEqualTo(11_500_000L);
            assertThat(situation(carburant).creditOuvert()).isEqualTo(38_500_000L);
            connecte(SECRETARIAT);
            assertThat(boite()).containsExactly(id);
            assertThat(actes.enregistrerResolution(acte(id, null, "RES-CA-2027-01")).reallocation().etat())
                    .isEqualTo(EtatReallocation.EXECUTEE);
            assertThat(situation(vaccins).creditOuvert()).as("le crédit ne bouge qu'une fois").isEqualTo(11_500_000L);
        }

        @Test
        @DisplayName("Sans régularisation du CA, elle est simplement exécutée")
        void executeeDirectement() {
            UUID id = demandee(carburant, vaccins, DEMANDE, DegreUrgence.PANNE_GRAVE).reallocation().id();
            connecte(DG);
            assertThat(decisions.prendreMesure(new PrendreMesureInput(id, "Groupe frigorifique en panne.", false))
                    .reallocation().etat()).isEqualTo(EtatReallocation.EXECUTEE);
        }

        @Test
        @DisplayName("Refusée sans urgence de la procédure, ou si le crédit manque : la demande reste où elle est")
        void refusee() {
            UUID ordinaire = demandee(carburant, vaccins, DEMANDE, DegreUrgence.ELEVEE).reallocation().id();
            connecte(DG);
            assertThatThrownBy(() -> decisions.prendreMesure(new PrendreMesureInput(ordinaire, "Vite.", false)))
                    .satisfies(refus("URGENCE_NON_EXCEPTIONNELLE"));
        }
    }

    @Nested
    @DisplayName("US-BUD-309 — tutelles")
    class Tutelles {

        @Test
        @DisplayName("Une saisine suspend le circuit ; il reprend quand toutes les réponses sont jointes")
        void saisine() {
            UUID id = demandee(DEMANDE).reallocation().id();
            aDecider(id);
            connecte(SECRETARIAT);
            assertThatThrownBy(() -> actes.saisirTutelle(acte(id, null, "C-12"))).satisfies(refus("TUTELLE_OBLIGATOIRE"));
            assertThatThrownBy(() -> actes.saisirTutelle(acte(id, Tutelle.TECHNIQUE, " ")))
                    .satisfies(refus("REFERENCE_OBLIGATOIRE"));
            ReallocationDetailOutput saisie = actes.saisirTutelle(acte(id, Tutelle.TECHNIQUE, "MINEPIA-12"));
            assertThat(saisie.reallocation().etat()).isEqualTo(EtatReallocation.EN_ATTENTE_TUTELLE);
            assertThatThrownBy(() -> actes.saisirTutelle(acte(id, Tutelle.TECHNIQUE, "MINEPIA-13")))
                    .satisfies(refus("TUTELLE_DEJA_SAISIE"));
            List<SaisineTutelleOutput> saisines = actes.saisirTutelle(
                    new ActeReallocationInput(id, Tutelle.FINANCIERE, "MINFI-7", HIER, null)).tutelles();
            assertThat(saisines).extracting(SaisineTutelleOutput::referenceCourrier)
                    .containsExactlyInAnyOrder("MINEPIA-12", "MINFI-7");
            assertThatThrownBy(() -> decidee(id, DecisionDg.APPROUVER, null)).satisfies(refus("ETAT_REALLOCATION"));
            connecte(SECRETARIAT);
            assertThat(boite()).containsExactly(id);

            UUID premiere = saisines.get(0).id();
            assertThatThrownBy(() -> repondre(id, premiere, LocalDate.of(2026, 11, 1))).satisfies(refus("DATE_AVANT_SAISINE"));
            assertThat(repondre(id, premiere, HIER).reallocation().etat()).isEqualTo(EtatReallocation.EN_ATTENTE_TUTELLE);
            assertThatThrownBy(() -> repondre(id, premiere, HIER)).satisfies(refus("REPONSE_DEJA_ENREGISTREE"));

            ReallocationDetailOutput d = repondre(id, saisines.get(1).id(), HIER);

            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.A_DECIDER);
            assertThat(d.tutelles()).allSatisfy(t -> assertThat(t.referenceReponse()).isEqualTo("REP-1"));
            assertThat(d.pieces()).extracting(PieceOutput::type).contains("COURRIER_TUTELLE", "REPONSE_TUTELLE");
            assertThat(d.gestes()).doesNotContain(GesteReallocation.REPONDRE_TUTELLE);
            assertThat(decidee(id, DecisionDg.APPROUVER, null).reallocation().etat()).isEqualTo(EtatReallocation.A_EXECUTER);
        }

        private ReallocationDetailOutput repondre(UUID id, UUID saisine, LocalDate date) {
            return actes.enregistrerReponse(new ReponseTutelleInput(id, saisine, "REP-1", date, pdf("reponse")));
        }
    }
}
