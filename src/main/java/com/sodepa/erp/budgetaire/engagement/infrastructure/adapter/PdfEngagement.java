package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.SignatureOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.DecisionSignature;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.sodepa.erp.budgetaire.commun.export.ExportTableaux.montant;
import static com.sodepa.erp.budgetaire.commun.export.PiecePdf.cellule;
import static com.sodepa.erp.budgetaire.commun.export.PiecePdf.fiche;
import static com.sodepa.erp.budgetaire.commun.export.PiecePdf.ligne;
import static com.sodepa.erp.budgetaire.commun.export.PiecePdf.mention;
import static com.sodepa.erp.budgetaire.commun.export.PiecePdf.produire;
import static com.sodepa.erp.budgetaire.commun.export.PiecePdf.sousTitre;
import static com.sodepa.erp.budgetaire.commun.export.PiecePdf.tableau;

/**
 * Mise en page du bon d'engagement et du bon de commande (US-BUD-210).
 *
 * <p>
 * Modèle provisoire de l'équipe, en attendant celui de la SODEPA (H-02) : le
 * remplacer ne touche que cette classe.
 * </p>
 */
@Component
public class PdfEngagement {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .withZone(BudgetaireConfiguration.FUSEAU_SODEPA);
    private static final DateTimeFormatter JOUR_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy à HH:mm")
            .withZone(BudgetaireConfiguration.FUSEAU_SODEPA);

    /** Bon d'engagement ; un bon non signé porte la mention « PROJET » en travers de chaque page. */
    public byte[] bonEngagement(EngagementDetailOutput d, boolean projet) {
        EngagementOutput e = d.engagement();
        return produire("BON D'ENGAGEMENT N° " + e.numero(), projet ? "PROJET" : null, document -> {
            Map<String, String> entete = new LinkedHashMap<>();
            entete.put("Exercice", String.valueOf(e.annee()));
            entete.put("Structure", e.structure());
            entete.put("Type de dépense", e.typeDepenseLibelle());
            entete.put("Support de la commande", e.supportLibelle());
            entete.put("Pièce d'origine", e.referencePiece());
            entete.put("Objet", e.objet());
            entete.put("Bénéficiaire", e.beneficiaire());
            entete.put("Montant engagé", montant(e.montant()) + " FCFA");
            if (e.montantNet() != e.montant()) {
                entete.put("Montant après réduction", montant(e.montantNet()) + " FCFA");
            }
            if (d.montantContrat() != null) {
                entete.put("Montant du contrat", montant(d.montantContrat()) + " FCFA");
            }
            entete.put("Établi le", JOUR.format(e.etabliLe()) + nom(" par ", e.etabliParNom()));
            document.add(fiche(entete));

            document.add(sousTitre("Imputation budgétaire"));
            PdfPTable lignes = tableau(new float[]{3, 4, 4, 2}, "Ligne", "Tâche ou activité", "Nature", "Montant (FCFA)");
            d.imputations().forEach(i -> ligne(lignes, i.reference(), i.element(), i.nature(), montant(i.montant())));
            document.add(lignes);

            document.add(sousTitre("Visas et signature"));
            PdfPTable visas = tableau(new float[]{4, 2, 4, 3}, "Étape", "Décision", "Nom", "Date et heure");
            int cycle = d.signatures().stream().mapToInt(SignatureOutput::cycle).max().orElse(0);
            d.signatures().stream().filter(s -> s.cycle() == cycle).forEach(s -> ligne(visas, s.etapeLibelle(),
                    decision(s.decision()), nom("", s.acteurNom()), JOUR_HEURE.format(s.le())));
            if (cycle == 0) {
                PdfPCell vide = cellule("Aucun visa.");
                vide.setColspan(4);
                visas.addCell(vide);
            }
            document.add(visas);
            if (!projet) {
                document.add(mention("Signature électronique nominative"
                        + nom(" de ", d.signeParNom()) + ", le " + JOUR_HEURE.format(e.signeLe()) + "."));
            }
        });
    }

    /** Bon de commande, remis au Service des Marchés et au fournisseur. */
    public byte[] bonCommande(EngagementDetailOutput d) {
        EngagementOutput e = d.engagement();
        BonCommandeOutput c = d.bonCommande();
        return produire("BON DE COMMANDE N° " + c.numero(), null, document -> {
            Map<String, String> entete = new LinkedHashMap<>();
            entete.put("Bon d'engagement", e.numero());
            entete.put("Exercice", String.valueOf(e.annee()));
            entete.put("Structure", e.structure());
            entete.put("Fournisseur", e.beneficiaire());
            entete.put("Objet de la commande", e.objet());
            entete.put("Pièce d'origine", e.referencePiece());
            entete.put("Montant TTC", montant(e.montant()) + " FCFA");
            entete.put("Signé le", DateTimeFormatter.ofPattern("dd/MM/yyyy").format(c.signeLe()));
            entete.put("À exécuter avant le", DateTimeFormatter.ofPattern("dd/MM/yyyy").format(c.echeance()));
            document.add(fiche(entete));
            document.add(mention("Passé ce délai, le fournisseur est mis en demeure, puis la commande "
                    + "est annulée. La facture rappelle les numéros du bon de commande et du bon d'engagement."));
            document.add(mention("Signature électronique nominative" + nom(" de ", d.signeParNom())
                    + ", le " + JOUR_HEURE.format(e.signeLe()) + "."));
        });
    }

    private static String decision(DecisionSignature decision) {
        return switch (decision) {
            case TRANSMIS -> "Transmis";
            case VISE -> "Visé";
            case SIGNE -> "Signé";
            case REFUSE -> "Refusé";
        };
    }

    private static String nom(String avant, String nom) {
        return nom == null ? "" : avant + nom;
    }
}
