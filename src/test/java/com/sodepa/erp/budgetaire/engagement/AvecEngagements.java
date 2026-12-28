package com.sodepa.erp.budgetaire.engagement;

import com.sodepa.erp.budgetaire.depense.DepenseIntegrationTest;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ControlerEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.EtablirEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.JoindrePieceInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.ControleOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.PieceExigeeOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.SignatureEngagementAdapter;
import com.sodepa.erp.budgetaire.visa.application.inputs.DemanderVisaInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.UsageVehicule;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.mockito.Mockito.when;

/** Outils des tests qui partent d'un bon d'engagement : le viser, l'établir, compléter son dossier, le signer. */
public abstract class AvecEngagements extends DepenseIntegrationTest {

    @Autowired protected VisaBudgetaireAdapter visas;
    @Autowired protected EngagementAdapter engagements;
    @Autowired protected SignatureEngagementAdapter signatures;

    /** Chacun a le pouvoir de sa fonction, et lui seul. */
    @BeforeEach
    void donnerLesPouvoirs() {
        pouvoir(Permissions.VISER_BUDGET_ENGAGEMENT_SDFBM, () -> SDFBM);
        pouvoir(Permissions.VISER_BUDGET_ENGAGEMENT_DAF, () -> DAF);
        pouvoir(Permissions.SIGNER_BUDGET_ENGAGEMENT_DG, () -> DG);
        pouvoir(Permissions.SIGNER_BUDGET_ENGAGEMENT_UNITE, () -> directeur);
    }

    protected void pouvoir(Permissions permission, Supplier<String> titulaire) {
        when(utilsService.detientUnePermission(permission)).thenAnswer(i -> connecte().equals(titulaire.get()));
    }

    /** Demande du directeur, visée par le CSAFC. */
    protected VisaOutput visee(TypeDepense type, UUID ligne, long montant) {
        connecteEnUnite(directeur);
        VisaOutput demande = visas.demander(new DemanderVisaInput(type, "REF-2027-0042", "Achat de vaccins",
                type == TypeDepense.REPARATION_VEHICULE ? UsageVehicule.SERVICE : null, sur(ligne, montant), pdf("piece")));
        connecteEnUnite(csafc);
        return visas.viser(demande.id());
    }

    protected EngagementDetailOutput depuisVisa(UUID visaId, UUID ligne, long montant) {
        return engagements.etablir(new EtablirEngagementInput(visaId, null, null, null, "Etablissements Vetcam", null,
                sur(ligne, montant), null, null, null, null, null));
    }

    protected EngagementDetailOutput direct(TypeDepense type, List<ImputationLigne> imputations) {
        return engagements.etablir(new EtablirEngagementInput(null, type, "PIECE-7", "Dépense " + type.libelle(),
                "Bénéficiaire " + type.libelle(), null, imputations, null, null, null, null,
                pdf("origine")));
    }

    /** Joint tout ce qui manque et coche tout : le bon est prêt pour la signature. */
    protected EngagementDetailOutput completer(UUID engagementId) {
        EngagementDetailOutput d = engagements.consulter(engagementId);
        for (PieceExigeeOutput p : d.piecesExigees()) {
            for (int i = p.jointes(); i < p.nombre(); i++) {
                engagements.joindrePiece(new JoindrePieceInput(engagementId, p.type(), pdf(p.type() + "-" + i)));
            }
        }
        return engagements.controler(new ControlerEngagementInput(engagementId,
                d.controles().stream().map(ControleOutput::id).collect(Collectors.toSet())));
    }

    /** Complète, transmet par le CSAFC et fait signer par le directeur de l'unité. */
    protected EngagementDetailOutput signerEnUnite(UUID engagementId) {
        connecteEnUnite(csafc);
        completer(engagementId);
        engagements.transmettre(engagementId);
        connecteEnUnite(directeur);
        return signatures.signer(engagementId);
    }

    /** Fait franchir au bon transmis tout le circuit de la Direction Générale. */
    protected EngagementDetailOutput signerALaDirection(UUID engagementId) {
        connecte(SDFBM);
        signatures.signer(engagementId);
        connecte(DAF);
        signatures.signer(engagementId);
        connecte(DG);
        return signatures.signer(engagementId);
    }

    /** Bon signé en unité, établi sans visa sur un contrat. */
    protected UUID bonSigne(UUID ligne, long montant) {
        connecteEnUnite(csafc);
        UUID id = direct(TypeDepense.CONTRAT, sur(ligne, montant)).engagement().id();
        signerEnUnite(id);
        return id;
    }
}
