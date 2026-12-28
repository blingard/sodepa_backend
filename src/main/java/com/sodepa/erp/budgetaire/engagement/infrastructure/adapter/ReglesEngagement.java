package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.CircuitSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.SupportCommande;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Tranche, support de commande, circuit de signature et pièces exigées d'une
 * dépense (US-BUD-205, F-BUD-012) : ils découlent du montant, de la structure
 * et du type de dépense, et ne se choisissent pas.
 *
 * <p>
 * Une lettre commande ou un marché suit le circuit de la Direction Générale
 * quelle que soit la structure (H-14). Les seuils se lisent dans les
 * paramètres, à la date du bon (RG-BUD-034).
 * </p>
 */
@Component
@RequiredArgsConstructor
public class ReglesEngagement {

    private final ParametresEnVigueur parametres;
    private final PosteRepository posteRepository;

    /** Ce que la procédure impose à une dépense. */
    public record Regle(TrancheAchat tranche, SupportCommande support, CircuitSignature circuit,
                        List<PieceExigee> pieces) {
    }

    /** Pièce à joindre, et combien. */
    public record PieceExigee(TypePiece type, int nombre) {
    }

    /** @param montant montant TTC ; pour un marché pluriannuel, celui du contrat entier */
    public Regle pour(TypeDepense type, StructureBudgetaireEntity structure, long montant, LocalDate date) {
        TrancheAchat tranche = tranche(montant, date);
        CircuitSignature circuit = circuit(type, structure, tranche);
        return new Regle(type.supportSelonMontant() ? tranche : null, support(type, tranche), circuit,
                pieces(type, tranche, circuit));
    }

    public TrancheAchat tranche(long montant, LocalDate date) {
        return parametres.trancheAchat(BigDecimal.valueOf(montant), date);
    }

    /**
     * Pièces d'un bon établi. Celui qui en complète un autre ne demande que la
     * facture qui dépasse le premier : tout le reste est déjà au dossier.
     */
    public static List<PieceExigee> piecesDe(EngagementEntity engagement) {
        return engagement.getEngagementInitialId() != null ? List.of(une(TypePiece.FACTURE))
                : pieces(engagement.getTypeDepense(), engagement.getTranche(), engagement.getCircuit());
    }

    private CircuitSignature circuit(TypeDepense type, StructureBudgetaireEntity structure, TrancheAchat tranche) {
        if (type == TypeDepense.PAIE) {
            return CircuitSignature.SIGNATURE_DG;
        }
        boolean pouvoirDuDg = tranche == TrancheAchat.LETTRE_COMMANDE || tranche == TrancheAchat.MARCHE
                || type == TypeDepense.MARCHE;
        return pouvoirDuDg || ordonnateurDg(structure) ? CircuitSignature.DIRECTION_GENERALE : CircuitSignature.UNITE;
    }

    /** Une structure est de la Direction Générale quand le DG en est l'ordonnateur. */
    private boolean ordonnateurDg(StructureBudgetaireEntity structure) {
        return posteRepository.findByCodePoste(DestinatairesBudget.POSTE_DG)
                .filter(p -> p.getId().equals(structure.getOrdonnateurPosteId())).isPresent();
    }

    private static SupportCommande support(TypeDepense type, TrancheAchat tranche) {
        if (!type.supportSelonMontant()) {
            return SupportCommande.BON_ENGAGEMENT;
        }
        return switch (tranche) {
            case SANS_COMMANDE -> SupportCommande.AUCUN;
            case TROIS_PRO_FORMA -> SupportCommande.BON_ENGAGEMENT;
            case BON_COMMANDE -> SupportCommande.BON_COMMANDE;
            case LETTRE_COMMANDE -> SupportCommande.LETTRE_COMMANDE;
            case MARCHE -> SupportCommande.MARCHE;
        };
    }

    private static List<PieceExigee> pieces(TypeDepense type, TrancheAchat tranche, CircuitSignature circuit) {
        return switch (type) {
            case ACQUISITION -> acquisition(tranche, circuit);
            case MARCHE -> List.of(une(TypePiece.CONTRAT), une(TypePiece.DOSSIER_FISCAL), une(TypePiece.ATTESTATION_ARMP));
            case MISSION -> List.of(une(TypePiece.TDR), une(TypePiece.ORDRE_MISSION));
            case REPARATION_VEHICULE -> List.of(une(TypePiece.FICHE_ENTRETIEN), une(TypePiece.DIAGNOSTIC),
                    une(TypePiece.PRO_FORMA));
            case ETUDE, FORMATION, FOIRE -> List.of(une(TypePiece.TDR));
            case OBSEQUES -> List.of(une(TypePiece.DECISION), une(TypePiece.ETAT_RECAPITULATIF));
            case CONTRAT -> List.of(une(TypePiece.CONTRAT));
            case PAIE -> List.of(une(TypePiece.ETAT_PAIE));
            case CAISSE_B -> List.of(une(TypePiece.DEMANDE_REAPPROVISIONNEMENT));
        };
    }

    private static List<PieceExigee> acquisition(TrancheAchat tranche, CircuitSignature circuit) {
        PieceExigee troisProForma = new PieceExigee(TypePiece.PRO_FORMA, 3);
        return switch (tranche) {
            case SANS_COMMANDE -> List.of(une(TypePiece.DEMANDE_ACQUISITION));
            case TROIS_PRO_FORMA -> List.of(une(TypePiece.EXPRESSION_BESOIN), une(TypePiece.ATTESTATION_CARENCE),
                    une(TypePiece.DEMANDE_ACQUISITION), troisProForma, une(TypePiece.NOTE_SELECTION));
            // Le comité de sélection siège à la Direction Générale ; une unité rédige une note de sélection.
            case BON_COMMANDE -> List.of(une(TypePiece.EXPRESSION_BESOIN), une(TypePiece.ATTESTATION_CARENCE),
                    une(TypePiece.DEMANDE_ACQUISITION), troisProForma,
                    une(circuit == CircuitSignature.DIRECTION_GENERALE ? TypePiece.RAPPORT_COMITE_SELECTION
                            : TypePiece.NOTE_SELECTION), une(TypePiece.DOSSIER_FISCAL));
            case LETTRE_COMMANDE, MARCHE -> List.of(une(TypePiece.EXPRESSION_BESOIN), une(TypePiece.ATTESTATION_CARENCE),
                    une(TypePiece.DEMANDE_ACQUISITION), une(TypePiece.CONTRAT), une(TypePiece.DOSSIER_FISCAL),
                    une(TypePiece.ATTESTATION_ARMP));
        };
    }

    private static PieceExigee une(TypePiece type) {
        return new PieceExigee(type, 1);
    }
}
