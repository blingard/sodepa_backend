package com.sodepa.erp.budgetaire.campagne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import com.sodepa.erp.budgetaire.campagne.application.outputs.MembreOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.CampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.EtapeCampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.GroupeTravailEntity;
import com.sodepa.erp.budgetaire.commun.export.PiecePdf;
import org.openpdf.text.Document;
import org.openpdf.text.pdf.PdfPTable;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Lettre-circulaire et décision du groupe de travail, en PDF.
 *
 * <p>
 * Modèles provisoires de l'équipe, en attendant ceux de la SODEPA (H-02) : les
 * remplacer ne touche que cette classe.
 * </p>
 */
@Component
public class ActesCampagne {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter JOUR_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy à HH:mm")
            .withZone(BudgetaireConfiguration.FUSEAU_SODEPA);

    /** Texte proposé à la DPD, qui le complète. */
    static String modeleLettre(int annee, String circulaire, LocalDate recueLe) {
        return "Mesdames et Messieurs les responsables de programme et chefs d'unité,\n\n"
                + "La circulaire " + circulaire + ", reçue le " + JOUR.format(recueLe)
                + ", fixe les orientations générales de la préparation des budgets de l'exercice " + annee + ".\n\n"
                + "En application de ces orientations, je vous demande de préparer vos propositions pour l'exercice "
                + annee + " : révision des cadres de dépenses à moyen terme, projets de performance, avant-projets de "
                + "budget en charges de fonctionnement, produits, activités et investissements.\n\n"
                + "Vos travaux respecteront le chronogramme joint. J'attache du prix au strict respect de ces délais.";
    }

    byte[] lettre(int annee, CampagneEntity c, List<EtapeCampagneEntity> etapes, String signataire) {
        return PiecePdf.produire("LETTRE-CIRCULAIRE — PRÉPARATION DU BUDGET " + annee,
                c.getSigneeLe() == null ? "PROJET" : null, document -> {
            paragraphes(c.getLettre()).forEach(p -> document.add(PiecePdf.paragraphe(p)));
            if (c.getOrientations() != null) {
                document.add(PiecePdf.sousTitre("Orientations du Directeur Général"));
                paragraphes(c.getOrientations()).forEach(p -> document.add(PiecePdf.paragraphe(p)));
            }
            document.add(PiecePdf.sousTitre("Chronogramme"));
            PdfPTable tableau = PiecePdf.tableau(new float[]{0.5f, 4, 3, 1.3f}, "N°", "Étape", "Responsables",
                    "Échéance");
            etapes.forEach(e -> PiecePdf.ligne(tableau, String.valueOf(e.getNumero()), e.etape().libelle(),
                    e.etape().responsables(), JOUR.format(e.getEcheance())));
            document.add(tableau);
            signature(document, signataire, c.getSigneeLe());
        });
    }

    /** @param membres nom et rôle de chacun */
    byte[] decisionGroupe(int annee, GroupeTravailEntity g, List<MembreOutput> membres, String signataire) {
        return PiecePdf.produire("DÉCISION" + (g.getDecisionReference() == null ? "" : " N° " + g.getDecisionReference())
                + " PORTANT CRÉATION DU GROUPE DE TRAVAIL SUR LE BUDGET " + annee, g.getSigneLe() == null ? "PROJET" : null,
                document -> {
            document.add(PiecePdf.sousTitre("Le Directeur Général de la SODEPA, DÉCIDE :"));
            document.add(PiecePdf.paragraphe("ARTICLE 1 : Il est créé un groupe de travail chargé de la préparation du "
                    + "budget-programme de l'exercice " + annee + "."));
            document.add(PiecePdf.paragraphe("ARTICLE 2 : Le groupe de travail examine le rapport d'évaluation, valide "
                    + "les cadres de dépenses à moyen terme et le projet de performance, consolide les avant-projets et "
                    + "conduit les débats budgétaires."));
            document.add(PiecePdf.paragraphe("ARTICLE 3 : Le groupe de travail est composé ainsi qu'il suit :"));
            PdfPTable tableau = PiecePdf.tableau(new float[]{3, 1.5f}, "Membre", "Qualité");
            membres.forEach(m -> PiecePdf.ligne(tableau, m.nom(), m.roleLibelle()));
            document.add(tableau);
            document.add(PiecePdf.paragraphe("ARTICLE 4 : La présente décision sera enregistrée et communiquée partout "
                    + "où besoin sera."));
            signature(document, signataire, g.getSigneLe());
        });
    }

    private static void signature(Document document, String signataire, Instant le) {
        if (le != null) {
            document.add(PiecePdf.mention("Signature électronique nominative"
                    + (signataire == null ? "" : " de " + signataire) + ", le " + JOUR_HEURE.format(le) + "."));
        }
    }

    private static List<String> paragraphes(String texte) {
        return texte.lines().filter(l -> !l.isBlank()).toList();
    }
}
