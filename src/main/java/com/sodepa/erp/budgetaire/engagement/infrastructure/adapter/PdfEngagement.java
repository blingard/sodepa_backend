package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import com.sodepa.erp.budgetaire.commun.export.ExportTableaux;
import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.SignatureOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.DecisionSignature;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import static com.sodepa.erp.budgetaire.commun.export.ExportTableaux.montant;
import static com.sodepa.erp.budgetaire.commun.export.ExportTableaux.pdfTexte;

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
    private static final Color GRIS = new Color(0xE8, 0xEC, 0xF1);
    private static final Font TITRE = new Font(Font.HELVETICA, 15, Font.BOLD);
    private static final Font GRAS = new Font(Font.HELVETICA, 9, Font.BOLD);
    private static final Font NORMAL = new Font(Font.HELVETICA, 9, Font.NORMAL);
    private static final Font PETIT = new Font(Font.HELVETICA, 8, Font.NORMAL, Color.DARK_GRAY);

    /** Bon d'engagement ; un bon non signé porte la mention « PROJET » en travers de chaque page. */
    public byte[] bonEngagement(EngagementDetailOutput d, boolean projet) {
        EngagementOutput e = d.engagement();
        return produire("BON D'ENGAGEMENT N° " + e.numero(), projet, document -> {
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
                PdfPCell vide = cellule("Aucun visa.", NORMAL);
                vide.setColspan(4);
                visas.addCell(vide);
            }
            document.add(visas);
            if (!projet) {
                document.add(new Paragraph(pdfTexte("Signature électronique nominative"
                        + nom(" de ", d.signeParNom()) + ", le " + JOUR_HEURE.format(e.signeLe()) + "."), PETIT));
            }
        });
    }

    /** Bon de commande, remis au Service des Marchés et au fournisseur. */
    public byte[] bonCommande(EngagementDetailOutput d) {
        EngagementOutput e = d.engagement();
        BonCommandeOutput c = d.bonCommande();
        return produire("BON DE COMMANDE N° " + c.numero(), false, document -> {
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
            document.add(new Paragraph(pdfTexte("Passé ce délai, le fournisseur est mis en demeure, puis la commande "
                    + "est annulée. La facture rappelle les numéros du bon de commande et du bon d'engagement."), PETIT));
            document.add(new Paragraph(pdfTexte("Signature électronique nominative" + nom(" de ", d.signeParNom())
                    + ", le " + JOUR_HEURE.format(e.signeLe()) + "."), PETIT));
        });
    }

    private byte[] produire(String titre, boolean projet, Consumer<Document> contenu) {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 40, 40, 40, 40);
        PdfWriter ecrivain = PdfWriter.getInstance(document, sortie);
        ecrivain.setPageEvent(new ExportTableaux.NumeroDePage() {
            @Override
            public void onEndPage(PdfWriter w, Document d) {
                super.onEndPage(w, d);
                if (projet) {
                    ColumnText.showTextAligned(w.getDirectContentUnder(), Element.ALIGN_CENTER,
                            new Phrase("PROJET", new Font(Font.HELVETICA, 110, Font.BOLD, new Color(0xE3, 0xE3, 0xE3))),
                            297, 421, 45);
                }
            }
        });
        document.addTitle(pdfTexte(titre));
        document.addCreator("ERP SODEPA");
        document.open();
        document.add(new Paragraph(pdfTexte("SODEPA — Société de Développement et d'Exploitation des Productions Animales"),
                PETIT));
        Paragraph entete = new Paragraph(pdfTexte(titre + (projet ? " (projet)" : "")), TITRE);
        entete.setSpacingBefore(10);
        entete.setSpacingAfter(10);
        document.add(entete);
        contenu.accept(document);
        document.close();
        return sortie.toByteArray();
    }

    private static PdfPTable fiche(Map<String, String> valeurs) {
        PdfPTable table = new PdfPTable(new float[]{1, 3});
        table.setWidthPercentage(100);
        valeurs.forEach((libelle, valeur) -> {
            PdfPCell cle = cellule(libelle, GRAS);
            cle.setBackgroundColor(GRIS);
            table.addCell(cle);
            table.addCell(cellule(valeur, NORMAL));
        });
        return table;
    }

    private static PdfPTable tableau(float[] largeurs, String... entetes) {
        PdfPTable table = new PdfPTable(largeurs);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        for (String entete : entetes) {
            PdfPCell cellule = cellule(entete, GRAS);
            cellule.setBackgroundColor(GRIS);
            table.addCell(cellule);
        }
        return table;
    }

    private static void ligne(PdfPTable table, String... valeurs) {
        for (String valeur : valeurs) {
            table.addCell(cellule(valeur, NORMAL));
        }
    }

    private static PdfPCell cellule(String valeur, Font police) {
        PdfPCell cellule = new PdfPCell(new Phrase(pdfTexte(valeur), police));
        cellule.setPadding(4);
        return cellule;
    }

    private static Paragraph sousTitre(String texte) {
        Paragraph p = new Paragraph(pdfTexte(texte), GRAS);
        p.setSpacingBefore(12);
        p.setSpacingAfter(4);
        return p;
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
