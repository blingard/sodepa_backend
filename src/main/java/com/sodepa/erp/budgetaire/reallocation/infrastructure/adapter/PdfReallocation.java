package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import com.sodepa.erp.budgetaire.commun.export.PiecePdf;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.DecisionReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/**
 * Décision interne de réallocation, en quatre articles ([PB] III 3 f).
 *
 * <p>
 * Modèle provisoire de l'équipe, en attendant celui de la SODEPA (H-02) : le
 * remplacer ne touche que cette classe.
 * </p>
 */
@Component
public class PdfReallocation {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .withZone(BudgetaireConfiguration.FUSEAU_SODEPA);
    private static final DateTimeFormatter JOUR_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy à HH:mm")
            .withZone(BudgetaireConfiguration.FUSEAU_SODEPA);

    public byte[] decision(ReallocationDetailOutput d) {
        ReallocationOutput r = d.reallocation();
        DecisionReallocationOutput decision = d.decision();
        return PiecePdf.produire("DÉCISION INTERNE DE RÉALLOCATION BUDGÉTAIRE N° " + decision.numero(), null, document -> {
            document.add(PiecePdf.sousTitre("Le Directeur Général de la SODEPA,"));
            visas(d).forEach(v -> document.add(PiecePdf.paragraphe(v)));
            document.add(PiecePdf.sousTitre("DÉCIDE :"));
            document.add(PiecePdf.paragraphe("ARTICLE 1 : Est autorisée, au titre de l'exercice budgétaire " + r.annee()
                    + ", la réallocation d'un montant de " + fcfa(r.montant()) + " de la ligne budgétaire "
                    + ligne(r.source()) + " vers la ligne budgétaire " + ligne(r.cible()) + "."));
            document.add(PiecePdf.paragraphe("ARTICLE 2 : Cette réallocation vise à couvrir les besoins relatifs à : "
                    + r.objet() + "."));
            document.add(PiecePdf.paragraphe("ARTICLE 3 : La Direction Administrative et Financière est chargée de "
                    + "procéder aux ajustements nécessaires dans les documents budgétaires, comptables et de suivi de "
                    + "l'exécution."));
            document.add(PiecePdf.paragraphe("ARTICLE 4 : La présente décision sera enregistrée, communiquée et exécutée "
                    + "partout où besoin sera."));
            if (r.niveau() == NiveauReallocation.NIVEAU_3.numero()) {
                document.add(PiecePdf.paragraphe(r.mesureConservatoire()
                        ? "Mesure conservatoire, soumise à la régularisation du Conseil d'Administration."
                        : "La présente décision prend effet après la résolution du Conseil d'Administration."));
            }
            document.add(PiecePdf.mention("Signature électronique nominative"
                    + (decision.decideeParNom() == null ? "" : " de " + decision.decideeParNom()) + ", le "
                    + JOUR_HEURE.format(decision.decideeLe()) + "."));
        });
    }

    /** Ce sur quoi le DG s'appuie, dans l'ordre du dossier. */
    private static List<String> visas(ReallocationDetailOutput d) {
        ReallocationOutput r = d.reallocation();
        List<String> visas = new ArrayList<>();
        visas.add("Vu la procédure budgétaire de la SODEPA ;");
        visas.add("Vu la demande n° " + r.numero() + " du " + JOUR.format(r.demandeLe()) + " ;");
        if (d.note() != null) {
            visas.add("Vu la note technique et financière du " + JOUR.format(d.note().analyseeLe()) + " ;");
        }
        if (d.avis() != null) {
            visas.add("Vu l'avis " + d.avis().sensLibelle().toLowerCase(Locale.ROOT) + " du comité de réallocation du "
                    + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(d.avis().seanceLe()) + " ;");
        }
        if (r.mesureConservatoire()) {
            visas.add("Vu l'urgence (" + r.urgenceLibelle().toLowerCase(Locale.ROOT) + ") : "
                    + d.decision().justification() + " ;");
        }
        return visas;
    }

    private static String ligne(LigneReallocationOutput l) {
        return l.reference() + " (" + l.element() + " / " + l.nature() + ", " + l.structure() + ")";
    }
}
