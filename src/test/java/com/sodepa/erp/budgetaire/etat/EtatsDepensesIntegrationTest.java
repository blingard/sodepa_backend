package com.sodepa.erp.budgetaire.etat;

import com.sodepa.erp.budgetaire.anomalie.application.inputs.ListerAnomaliesInput;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.EtatAnomalie;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.TypeAnomalie;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.engagement.AvecEngagements;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerBonsCommandeInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerEngagementsInput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.infrastructure.adapter.EtatsDepensesAdapter;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.LiquiderInput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ListerLiquidationsInput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.visa.application.inputs.ListerVisasInput;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Listes des dépenses en Excel et en PDF (CT-BUD-08)")
class EtatsDepensesIntegrationTest extends AvecEngagements {

    @Autowired private EtatsDepensesAdapter etats;
    @Autowired private LiquidationAdapter liquidations;
    @Autowired private AnomalieAdapter anomalies;

    @Test
    @DisplayName("Le fichier des bons porte les filtres de l'écran, écrits en clair")
    void filtresDeLEcran() throws Exception {
        UUID signe = bonSigne(vaccins, 1_200_000L);
        connecteEnUnite(csafc);
        String enCours = direct(TypeDepense.CONTRAT, sur(suivi, 700_000L)).engagement().numero();
        String numero = engagements.consulter(signe).engagement().numero();

        FichierExport tous = engagements(new ListerEngagementsInput(jeu.exercice2027, null, null, null, null, null));
        FichierExport signes = engagements(new ListerEngagementsInput(jeu.exercice2027, jeu.structureNdokayo, null,
                EtatEngagement.SIGNE, " contrat ", null));

        assertThat(tous.nomFichier()).isEqualTo("bons-engagement-2026-11-30.xlsx");
        assertThat(texte(tous)).contains(numero, enCours, "Filtres : exercice 2027", "2 ligne(s) · Édité le 30/11/2026");
        assertThat(texte(signes)).contains(numero, "structure Ranch de Ndokayo", "état Signé", "recherche « contrat »")
                .doesNotContain(enCours);
    }

    @Test
    @DisplayName("Un export ne montre que le périmètre de son auteur, et le dit")
    void perimetre() throws Exception {
        String visa = visee(TypeDepense.MISSION, vaccins, 400_000L).numero();

        connecteEnUnite(directeur);
        assertThat(texte(visas(null))).contains(visa, "Crédit mis de côté", "Limité aux structures du périmètre");
        connecteEnUnite(jeu.titulaire(jeu.ajouterPoste("IT_POSTE_AILLEURS", jeu.ajouterUnite("IT-AILLEURS", "Abattoir de Yaoundé", "IT-AILLEURS")), "Ali", "Ailleurs"));
        assertThat(texte(visas(null))).contains("0 ligne(s)").doesNotContain(visa);
        connecte(DAF);
        assertThat(texte(visas(EtatVisa.VISE))).contains(visa, "état Crédit mis de côté")
                .doesNotContain("Limité aux structures");
    }

    @Test
    @DisplayName("Bons de commande, factures et anomalies s'exportent aussi, en Excel comme en PDF")
    void autresListes() throws Exception {
        UUID bon = depuisVisa(visee(TypeDepense.ACQUISITION, vaccins, 1_000_000L).id(), vaccins, 1_000_000L)
                .engagement().id();
        signerEnUnite(bon);
        liquidations.liquider(new LiquiderInput(bon, null, "FA-77", LocalDate.of(2026, 11, 28), 600_000L, false, null,
                Map.of(TypePiece.FACTURE, pdf("facture"), TypePiece.SERVICE_FAIT, pdf("service"),
                        TypePiece.PV_RECEPTION, pdf("pv"))));
        anomalies.signaler(TypeAnomalie.PAIEMENT_REFUSE, "VIR-9", "Paiement supérieur au reste à payer");

        assertThat(texte(etats.exporterBonsCommande(new ExporterListeInput<>(new ListerBonsCommandeInput(null, null),
                FormatExport.XLSX)))).contains("Etablissements Vetcam", "Aucun filtre");
        assertThat(texte(etats.exporterLiquidations(new ExporterListeInput<>(new ListerLiquidationsInput(null, null, true, false,
                null, null), FormatExport.XLSX)))).contains("FA-77", "à payer", "Liquidée");
        assertThat(texte(etats.exporterAnomalies(new ExporterListeInput<>(new ListerAnomaliesInput(EtatAnomalie.OUVERTE, null),
                FormatExport.XLSX)))).contains("VIR-9", "Anomalies ouvertes");
        FichierExport pdf = etats.exporterLiquidations(new ExporterListeInput<>(new ListerLiquidationsInput(null, null, false,
                false, null, null), FormatExport.PDF));
        assertThat(new String(pdf.contenu(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.nomFichier()).endsWith(".pdf");
    }

    @Test
    @DisplayName("Sans format, rien ne s'exporte")
    void formatObligatoire() {
        assertThatThrownBy(() -> etats.exporterVisas(new ExporterListeInput<>(
                new ListerVisasInput(null, null, null, null, null, null, null), null)))
                .satisfies(refus("FORMAT_OBLIGATOIRE"));
    }

    private FichierExport engagements(ListerEngagementsInput filtres) {
        return etats.exporterEngagements(new ExporterListeInput<>(filtres, FormatExport.XLSX));
    }

    private FichierExport visas(EtatVisa etat) {
        return etats.exporterVisas(new ExporterListeInput<>(new ListerVisasInput(null, null, null, etat, null, null, null),
                FormatExport.XLSX));
    }

    private static String texte(FichierExport fichier) throws Exception {
        try (var classeur = WorkbookFactory.create(new ByteArrayInputStream(fichier.contenu()))) {
            StringBuilder texte = new StringBuilder();
            classeur.getSheetAt(0).forEach(r -> r.forEach(c -> texte.append(c).append(' ')));
            return texte.toString();
        }
    }
}
