package com.sodepa.erp.budgetaire.ecart.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.Periodes;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.PiecesDepense;
import com.sodepa.erp.budgetaire.ecart.application.inputs.ExpliquerEcartInput;
import com.sodepa.erp.budgetaire.ecart.application.inputs.ListerEcartsInput;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartOutput;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartsDuMoisOutput;
import com.sodepa.erp.budgetaire.ecart.infrastructure.entities.ExplicationEcartEntity;
import com.sodepa.erp.budgetaire.ecart.infrastructure.entities.PieceEcartEntity;
import com.sodepa.erp.budgetaire.ecart.infrastructure.repo.ExplicationEcartRepository;
import com.sodepa.erp.budgetaire.ecart.infrastructure.repo.PieceEcartRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.EtatRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.repo.RapportRepository;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Écarts du mois et leurs explications (US-BUD-403).
 *
 * <p>
 * Une explication se corrige jusqu'à la remise du rapport du mois : après, le
 * rapport est figé et l'explication aussi.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class EcartAdapter {

    private static final String TYPE_GED = "BUDGET_ECART";

    private final EcartsDuMois ecarts;
    private final ExplicationEcartRepository explicationRepository;
    private final PieceEcartRepository pieceRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final RapportRepository rapportRepository;
    private final PiecesDepense pieces;
    private final PerimetreBudgetaire perimetre;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional(readOnly = true)
    public EcartsDuMoisOutput listerEcarts(ListerEcartsInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPORT_INFO);

        YearMonth mois = Periodes.mois(input.annee(), input.mois());
        List<EcartOutput> trouves = ecarts.lire(exercice(input.annee()).getId(), mois, input.structureId(),
                perimetre.courant());
        return new EcartsDuMoisOutput(input.annee(), input.mois(), Periodes.libelle(mois), ecarts.seuilEconomie(mois),
                EcartsDuMois.sansExplication(trouves), trouves);
    }

    /** Donne ou corrige la cause d'un écart, et lui ajoute des justificatifs. */
    @Transactional
    public EcartOutput expliquer(ExpliquerEcartInput input) {
        utilsService.hasPermission(Permissions.EXPLIQUER_BUDGET_ECART);

        String cause = texte(input.cause(), 2000, "CAUSE_OBLIGATOIRE", "Indiquez la cause de l'écart.");
        YearMonth mois = Periodes.mois(input.annee(), input.mois());
        ExerciceBudgetaireEntity exercice = exercice(input.annee());
        LigneBudgetaireEntity ligne = Optional.ofNullable(input.ligneId()).flatMap(ligneRepository::findById)
                .filter(l -> l.getExerciceId().equals(exercice.getId()))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette ligne n'est pas du budget " + input.annee() + "."));
        perimetre.exigerAcces(ligne.getStructureId(), "Cette ligne budgétaire");
        refuserSiRemis(exercice.getId(), mois, ligne.getStructureId());

        EcartOutput ecart = ecart(exercice.getId(), mois, ligne);
        ExplicationEcartEntity explication = explicationRepository.findByLigneIdAndMois(ligne.getId(), input.mois())
                .orElseGet(() -> ExplicationEcartEntity.builder().id(UUID.randomUUID()).ligneId(ligne.getId())
                        .mois(input.mois()).build());
        explication.setNature(ecart.nature());
        explication.setCause(cause);
        explication.setSaisiePar(utilsService.getCurrentUserData().userId());
        explication.setSaisieLe(horloge.instant());
        explicationRepository.saveAndFlush(explication);
        for (MultipartFile fichier : input.pieces() == null ? List.<MultipartFile>of() : input.pieces()) {
            DocumentGedEntity document = pieces.archiver(fichier, TYPE_GED, explication.getId(), "JUSTIFICATIF_ECART",
                    ecart.natureLibelle() + " de la ligne " + ecart.reference() + ", " + Periodes.libelle(mois));
            pieceRepository.saveAndFlush(PieceEcartEntity.builder().id(UUID.randomUUID())
                    .explicationId(explication.getId()).documentId(document.getId()).nom(document.getNomFichier())
                    .deposePar(explication.getSaisiePar()).deposeLe(horloge.instant()).build());
        }
        return ecart(exercice.getId(), mois, ligne);
    }

    private EcartOutput ecart(UUID exerciceId, YearMonth mois, LigneBudgetaireEntity ligne) {
        return ecarts.lire(exerciceId, mois, ligne.getStructureId(), Perimetre.GLOBAL).stream()
                .filter(e -> e.ligneId().equals(ligne.getId())).findFirst()
                .orElseThrow(() -> new ConflitMetierException("SANS_ECART",
                        "Cette ligne n'a pas d'écart à expliquer en " + Periodes.libelle(mois) + "."));
    }

    private void refuserSiRemis(UUID exerciceId, YearMonth mois, UUID structureId) {
        rapportRepository.trouver(TypeRapport.MENSUEL_UNITE, exerciceId, mois.getMonthValue(), structureId)
                .filter(r -> r.getEtat() == EtatRapport.REMIS).ifPresent(r -> {
                    throw new ConflitMetierException("RAPPORT_REMIS", "Le rapport de " + Periodes.libelle(mois)
                            + " est remis : ses explications ne changent plus.");
                });
    }

    @Transactional(readOnly = true)
    public FichierExport piece(UUID pieceId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPORT_INFO);

        PieceEcartEntity piece = pieceRepository.findById(pieceId)
                .orElseThrow(() -> new RessourceIntrouvableException("Cette pièce n'existe pas."));
        UUID ligneId = explicationRepository.findById(piece.getExplicationId()).orElseThrow().getLigneId();
        perimetre.exigerAcces(ligneRepository.findById(ligneId).orElseThrow().getStructureId(), "Cette pièce");
        return pieces.lire(piece.getDocumentId());
    }

    private ExerciceBudgetaireEntity exercice(Integer annee) {
        return exerciceRepository.findByAnnee(annee)
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice " + annee + " n'existe pas."));
    }
}
