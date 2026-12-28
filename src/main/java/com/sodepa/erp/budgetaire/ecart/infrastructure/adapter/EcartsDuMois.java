package com.sodepa.erp.budgetaire.ecart.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.Taux;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartOutput;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartOutput.PieceEcartOutput;
import com.sodepa.erp.budgetaire.ecart.infrastructure.entities.ExplicationEcartEntity;
import com.sodepa.erp.budgetaire.ecart.infrastructure.entities.NatureEcart;
import com.sodepa.erp.budgetaire.ecart.infrastructure.entities.PieceEcartEntity;
import com.sodepa.erp.budgetaire.ecart.infrastructure.repo.ExplicationEcartRepository;
import com.sodepa.erp.budgetaire.ecart.infrastructure.repo.PieceEcartRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour.Periode;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.Compteur;
import com.sodepa.erp.budgetaire.ligne.application.LigneSuivie;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Calcule les écarts d'un mois et leur joint les explications données
 * (US-BUD-403, F-BUD-020).
 *
 * <p>
 * Un dépassement est un liquidé supérieur au crédit. Une économie se juge au
 * prorata du temps : à fin mars, une ligne devrait avoir engagé un quart de
 * son crédit ; elle est à expliquer si elle en est à moins de la part
 * paramétrée. Comparer au crédit de l'année signalerait toutes les lignes en
 * janvier et aucune en décembre.
 * </p>
 *
 * <p>
 * Aucune habilitation n'est contrôlée ici : l'écran, le rapport et le rappel
 * ont chacun la leur.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EcartsDuMois {

    private static final int MOIS_PAR_AN = 12;
    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private final LigneBudgetaireRepository ligneRepository;
    private final ExplicationEcartRepository explicationRepository;
    private final PieceEcartRepository pieceRepository;
    private final CompteursAuJour compteurs;
    private final ParametresEnVigueur parametres;
    private final CircuitReferentielBudgetaire circuit;

    public BigDecimal seuilEconomie(YearMonth mois) {
        return parametres.valeur(CodeParametre.ECART_SEUIL_ECONOMIE, mois.atEndOfMonth());
    }

    /** Écarts des lignes de dépense du périmètre, les dépassements d'abord, puis par montant. */
    public List<EcartOutput> lire(UUID exerciceId, YearMonth mois, UUID structureId, Perimetre visible) {
        return lire(mois, ligneRepository.suivies(exerciceId, structureId, SensBudgetaire.DEPENSE, visible.toutes(),
                visible.pourRequete()), compteurs.lire(exerciceId, mois.atDay(1), mois.atEndOfMonth()));
    }

    /** Même calcul sur des lignes et des compteurs déjà lus : le rapport consolidé les lit une fois. */
    public List<EcartOutput> lire(YearMonth mois, List<LigneSuivie> lignes, Map<UUID, Periode> periodes) {
        BigDecimal seuil = seuilEconomie(mois);
        List<EcartOutput> ecarts = lignes.stream().filter(l -> l.sens() == SensBudgetaire.DEPENSE)
                .map(l -> ecart(l, periodes.getOrDefault(l.id(), Periode.VIDE), mois.getMonthValue(), seuil))
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(EcartOutput::nature).thenComparing(EcartOutput::montant, Comparator.reverseOrder()))
                .toList();
        return ecarts.isEmpty() ? ecarts : expliques(ecarts, mois.getMonthValue());
    }

    private static Optional<EcartOutput> ecart(LigneSuivie l, Periode p, int mois, BigDecimal seuil) {
        long credit = p.solde(Compteur.CREDIT_OUVERT);
        long liquide = p.solde(Compteur.LIQUIDE);
        if (liquide > credit) {
            return Optional.of(sortie(l, NatureEcart.DEPASSEMENT, credit, credit, liquide));
        }
        long attendu = credit * mois / MOIS_PAR_AN;
        long engage = p.solde(Compteur.ENGAGE);
        boolean economie = attendu > 0 && BigDecimal.valueOf(engage).multiply(CENT)
                .compareTo(BigDecimal.valueOf(attendu).multiply(seuil)) < 0;
        return economie ? Optional.of(sortie(l, NatureEcart.ECONOMIE, credit, attendu, engage)) : Optional.empty();
    }

    private static EcartOutput sortie(LigneSuivie l, NatureEcart nature, long credit, long attendu, long consomme) {
        return new EcartOutput(l.id(), l.reference(), l.libelle(), l.structureId(), l.structure(), nature,
                nature.libelle(), credit, attendu, consomme, Math.abs(consomme - attendu), Taux.precis(consomme, attendu),
                null, null, null, List.of());
    }

    private List<EcartOutput> expliques(List<EcartOutput> ecarts, int mois) {
        Map<UUID, ExplicationEcartEntity> parLigne = explicationRepository.findByMoisAndLigneIdIn(mois,
                        ecarts.stream().map(EcartOutput::ligneId).toList()).stream()
                .collect(Collectors.toMap(ExplicationEcartEntity::getLigneId, Function.identity()));
        if (parLigne.isEmpty()) {
            return ecarts;
        }
        Map<UUID, List<PieceEcartOutput>> pieces = pieceRepository.findByExplicationIdInOrderByDeposeLe(
                        parLigne.values().stream().map(ExplicationEcartEntity::getId).toList()).stream()
                .collect(Collectors.groupingBy(PieceEcartEntity::getExplicationId,
                        Collectors.mapping(p -> new PieceEcartOutput(p.getId(), p.getNom()), Collectors.toList())));
        NomsActeurs noms = circuit.noms(parLigne.values().stream().map(ExplicationEcartEntity::getSaisiePar));
        return ecarts.stream().map(e -> {
            ExplicationEcartEntity x = parLigne.get(e.ligneId());
            return x == null || x.getNature() != e.nature() ? e : new EcartOutput(e.ligneId(), e.reference(), e.libelle(),
                    e.structureId(), e.structure(), e.nature(), e.natureLibelle(), e.credit(), e.attendu(), e.consomme(),
                    e.montant(), e.taux(), x.getCause(), noms.de(x.getSaisiePar()), x.getSaisieLe(),
                    pieces.getOrDefault(x.getId(), List.of()));
        }).toList();
    }

    public static int sansExplication(List<EcartOutput> ecarts) {
        return (int) ecarts.stream().filter(e -> e.cause() == null).count();
    }
}
