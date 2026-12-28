package com.sodepa.erp.budgetaire.caisse.infrastructure.adapter;

import com.sodepa.erp.budgetaire.caisse.application.inputs.JustifierInput;
import com.sodepa.erp.budgetaire.caisse.application.inputs.ReapprovisionnerInput;
import com.sodepa.erp.budgetaire.caisse.application.outputs.CaisseOutput;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.DossierEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EtablissementEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PieceEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.PieceEngagementRepository;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.PrononceLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.LiquidationEntity;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.TypeLiquidation;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Caisse B (US-BUD-222, F-BUD-032) : chaque réapprovisionnement engage la ligne
 * de caisse ; ses dépenses, de moins de 100 000 chacune, s'imputent sur leurs
 * vraies lignes à la justification (RG-BUD-030).
 *
 * <p>
 * Le bon d'un réapprovisionnement suit le circuit ordinaire de sa structure.
 * Les fonds qui reviennent sans avoir servi se rendent en réduisant le bon.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class CaisseBAdapter {

    private final EngagementRepository engagementRepository;
    private final PieceEngagementRepository pieceRepository;
    private final EtablissementEngagement etablissement;
    private final DossierEngagement dossiers;
    private final PrononceLiquidation prononce;
    private final LiquidationAdapter liquidations;
    private final LignesDepense lignes;
    private final ParametresEnVigueur parametres;
    private final PerimetreBudgetaire perimetre;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional
    public EngagementDetailOutput reapprovisionner(ReapprovisionnerInput input) {
        utilsService.hasPermission(Permissions.GERER_BUDGET_CAISSE_B);

        if (input.document() == null || input.document().isEmpty()) {
            throw new RequeteInvalideException("PIECE_OBLIGATOIRE", "Joignez la demande de réapprovisionnement.");
        }
        UUID structureId = lignes.controler(input.imputations()).structure().getId();
        String structure = lignes.structures(List.of(structureId)).get(structureId);
        EngagementEntity be = etablissement.etablir(EtablissementEngagement.Nouveau.builder().type(TypeDepense.CAISSE_B)
                .reference(input.reference()).objet("Réapprovisionnement de la caisse B — " + structure)
                .beneficiaire(input.beneficiaire()).imputations(input.imputations()).build());

        // Après l'établissement : son numéro fait passer un par un les bons de la structure.
        long encours = encours(ouverts().filter(b -> b.getStructureId().equals(structureId)).toList());
        long plafond = plafond();
        if (encours > plafond) {
            throw new ConflitMetierException("PLAFOND_CAISSE_B", "Ce réapprovisionnement porterait la caisse à "
                    + fcfa(encours) + ", au-delà du plafond de " + fcfa(plafond) + " : justifiez d'abord les précédents.",
                    Map.of("plafond", plafond, "encours", encours - be.getMontant()));
        }
        etablissement.joindre(be, TypePiece.DEMANDE_REAPPROVISIONNEMENT, input.document());
        return dossiers.detail(be);
    }

    /** Impute les dépenses réelles sur leurs lignes ; le bon est soldé d'autant. */
    @Transactional
    public LiquidationOutput justifier(JustifierInput input) {
        utilsService.hasPermission(Permissions.GERER_BUDGET_CAISSE_B);

        String reference = texte(input.reference(), 100, "REFERENCE_OBLIGATOIRE",
                "Indiquez la référence de l'état de justification.");
        if (input.document() == null || input.document().isEmpty()) {
            throw new RequeteInvalideException("PIECE_OBLIGATOIRE", "Joignez les pièces justificatives des dépenses.");
        }
        EngagementEntity be = dossiers.aModifier(input.engagementId());
        if (be.getTypeDepense() != TypeDepense.CAISSE_B || !be.getEtat().liquidable()) {
            throw new ConflitMetierException("RIEN_A_JUSTIFIER",
                    "Le bon " + be.getNumero() + " n'est pas un réapprovisionnement signé qui reste à justifier.");
        }
        LignesDepense.Dossier dossier = lignes.controler(input.depenses());
        Set<UUID> caisse = be.getImputations().stream().map(ImputationLigne::ligneId).collect(Collectors.toSet());
        if (!dossier.structure().getId().equals(be.getStructureId())
                || !dossier.exercice().getId().equals(be.getExerciceId())
                || input.depenses().stream().anyMatch(d -> caisse.contains(d.ligneId()))) {
            throw new RequeteInvalideException("LIGNES_DE_JUSTIFICATION",
                    "Imputez les dépenses sur les lignes de la même structure et du même exercice, hors ligne de caisse.");
        }
        LiquidationEntity justification = prononce.justifier(LiquidationEntity.builder().id(UUID.randomUUID())
                .engagementId(be.getId()).type(TypeLiquidation.JUSTIFICATION).referenceFacture(reference)
                .montantFacture(ImputationLigne.total(input.depenses())).montant(0L).montantEnAttente(0L).build(),
                be, input.depenses());
        PieceEngagementEntity piece = etablissement.joindre(be, TypePiece.JUSTIFICATIFS, input.document());
        piece.setLiquidationId(justification.getId());
        pieceRepository.saveAndFlush(piece);
        return liquidations.sortie(justification);
    }

    @Transactional(readOnly = true)
    public List<CaisseOutput> lister() {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        Perimetre portee = perimetre.courant();
        Map<UUID, List<EngagementEntity>> parStructure = ouverts().filter(b -> portee.couvre(b.getStructureId()))
                .collect(Collectors.groupingBy(EngagementEntity::getStructureId));
        Map<UUID, String> structures = lignes.structures(parStructure.keySet());
        long plafond = plafond();
        return parStructure.entrySet().stream().map(e -> {
            long encours = encours(e.getValue());
            return new CaisseOutput(e.getKey(), structures.get(e.getKey()), plafond, encours,
                    Math.max(0, plafond - encours), dossiers.fiches(e.getValue().stream()
                    .sorted(Comparator.comparing(EngagementEntity::getEtabliLe)).toList()));
        }).sorted(Comparator.comparing(CaisseOutput::structure)).toList();
    }

    /** Réapprovisionnements non soldés, signés ou non : un bon en signature compte déjà sous le plafond. */
    private Stream<EngagementEntity> ouverts() {
        return engagementRepository.findByTypeDepenseAndEtatNot(TypeDepense.CAISSE_B, EtatEngagement.ANNULE).stream()
                .filter(b -> b.resteALiquider() > 0);
    }

    private static long encours(List<EngagementEntity> bons) {
        return bons.stream().mapToLong(EngagementEntity::resteALiquider).sum();
    }

    private long plafond() {
        return parametres.valeur(CodeParametre.CAISSE_B_PLAFOND_APPROVISIONNEMENT, LocalDate.now(horloge)).longValue();
    }
}
