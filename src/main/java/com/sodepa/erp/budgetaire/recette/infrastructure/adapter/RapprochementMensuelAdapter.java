package com.sodepa.erp.budgetaire.recette.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.Periodes;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.MouvementBudgetaireRepository;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.LiquidationEntity;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.repo.LiquidationRepository;
import com.sodepa.erp.budgetaire.recette.application.inputs.RapprochementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.RapprochementOutput;
import com.sodepa.erp.budgetaire.recette.application.outputs.RapprochementOutput.Ecart;
import com.sodepa.erp.budgetaire.recette.application.outputs.RapprochementOutput.TypeEcart;
import com.sodepa.erp.budgetaire.recette.application.outputs.RapprochementOutput.Volet;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EncaissementEntity;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import com.sodepa.erp.budgetaire.recette.infrastructure.repo.EncaissementRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.EcritureEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.LigneEcritureEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.EcritureRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.StatutEcriture;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * État de rapprochement du mois (US-BUD-402) : ce que disent le budget, la
 * Trésorerie et la Comptabilité des mêmes recettes et des mêmes dépenses.
 *
 * <p>
 * Chaque différence est ramenée à ses pièces. Une écriture constate un
 * encaissement si elle a sa référence pour numéro, ou la cite dans son
 * libellé ; pour les dépenses, le lien est celui posé à la validation de
 * l'écriture (US-BUD-243). Les charges et produits calculés (dotations,
 * reprises, transferts : comptes 68, 69, 78 et 79) ne passent ni par la caisse
 * ni par le budget : ils sont écartés.
 * </p>
 *
 * <p>
 * Les écritures n'ont pas de structure : l'état ne se lit qu'avec la vue globale.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RapprochementMensuelAdapter {

    private static final Set<String> CALCULES = Set.of("68", "69", "78", "79");
    private static final List<Colonne<Rangee>> COLONNES = List.of(
            Colonne.texte("Volet", 12, Rangee::volet),
            Colonne.texte("Écart", 30, Rangee::type),
            Colonne.texte("Pièce", 24, Rangee::piece),
            Colonne.texte("Objet", 34, Rangee::libelle),
            Colonne.jour("Date", Rangee::date),
            Colonne.montant("Budget", Rangee::budget),
            Colonne.montant("Trésorerie", Rangee::tresorerie),
            Colonne.montant("Comptabilité", Rangee::comptabilite));

    private final MouvementBudgetaireRepository mouvementRepository;
    private final EncaissementRepository encaissementRepository;
    private final LiquidationRepository liquidationRepository;
    private final EcritureRepository ecritureRepository;
    private final PerimetreBudgetaire perimetre;
    private final ExportListe export;
    private final UtilsService utilsService;

    private record Rangee(String volet, String type, String piece, String libelle, LocalDate date, Long budget,
                          Long tresorerie, Long comptabilite) {
    }

    /** Écriture du mois et son montant, dans le sens du volet ; zéro si elle ne le concerne pas. */
    private record Comptabilisee(EcritureEntity ecriture, long montant) {

        String texte() {
            return (ecriture.getNumeroPiece() + " " + ecriture.getLibelle()).toLowerCase(Locale.ROOT);
        }
    }

    public RapprochementOutput consulterRapprochement(RapprochementInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPROCHEMENT);

        if (!perimetre.courant().toutes()) {
            throw new AccesRefuseException("Le rapprochement porte sur toutes les structures : il est réservé au"
                    + " Service du Budget et à la Direction Générale.");
        }
        YearMonth mois = Periodes.mois(input.annee(), input.mois());
        List<EcritureEntity> ecritures = ecritureRepository.findByStatutAndDateComptableBetweenWithDetails(
                StatutEcriture.VALIDE, mois.atDay(1), mois.atEndOfMonth());
        return new RapprochementOutput(input.annee(), input.mois(), Periodes.libelle(mois), recettes(mois, ecritures),
                depenses(mois, ecritures));
    }

    // ─── Recettes ───────────────────────────────────────────────────────────

    private Volet recettes(YearMonth mois, List<EcritureEntity> ecritures) {
        List<EncaissementEntity> encaissements = encaissementRepository
                .findByEtatInAndDateEncaissementBetweenOrderByDateEncaissement(
                        EnumSet.of(EtatEncaissement.A_IMPUTER, EtatEncaissement.IMPUTE), mois.atDay(1), mois.atEndOfMonth());
        List<Comptabilisee> produits = concernees(ecritures, "7", l -> l.getCredit().subtract(l.getDebit()));

        List<Ecart> ecarts = new ArrayList<>();
        encaissements.stream().filter(e -> e.getEtat() == EtatEncaissement.A_IMPUTER).forEach(e -> ecarts.add(
                ecart(TypeEcart.ENCAISSEMENT_A_IMPUTER, e.getReference(), e.getMotifAttente(), e.getDateEncaissement(),
                        0L, e.getMontant(), null)));

        // Une écriture peut constater plusieurs encaissements (la recette d'une journée), rarement l'inverse.
        Map<Comptabilisee, List<EncaissementEntity>> constates = new LinkedHashMap<>();
        for (EncaissementEntity e : encaissements) {
            Optional<Comptabilisee> ecriture = produits.stream().filter(c -> cite(c.texte(), e.getReference())).findFirst();
            if (ecriture.isPresent()) {
                constates.computeIfAbsent(ecriture.get(), c -> new ArrayList<>()).add(e);
            } else {
                ecarts.add(ecart(TypeEcart.ENCAISSEMENT_NON_COMPTABILISE, e.getReference(), e.getPayeur(),
                        e.getDateEncaissement(), null, e.getMontant(), 0L));
            }
        }
        for (Comptabilisee c : produits) {
            long encaisse = constates.getOrDefault(c, List.of()).stream().mapToLong(EncaissementEntity::getMontant).sum();
            if (encaisse != c.montant()) {
                ecarts.add(ecart(encaisse == 0 ? TypeEcart.PRODUIT_SANS_ENCAISSEMENT : TypeEcart.MONTANTS_DIFFERENTS,
                        c.ecriture().getNumeroPiece(), c.ecriture().getLibelle(), c.ecriture().getDateComptable(), null,
                        encaisse, c.montant()));
            }
        }
        return new Volet(mouvementRepository.totalDuMois(TypeMouvement.RECETTE, mois.atDay(1), mois.atEndOfMonth()),
                encaissements.stream().mapToLong(EncaissementEntity::getMontant).sum(), total(produits), ecarts);
    }

    /** « Q-12 » ne se lit pas dans « Q-123 ». */
    private static boolean cite(String texte, String reference) {
        return Pattern.compile("(?<![\\p{Alnum}])" + Pattern.quote(reference.toLowerCase(Locale.ROOT))
                + "(?![\\p{Alnum}])").matcher(texte).find();
    }

    // ─── Dépenses ───────────────────────────────────────────────────────────

    private Volet depenses(YearMonth mois, List<EcritureEntity> ecritures) {
        LocalDate debut = mois.atDay(1);
        LocalDate fin = mois.atEndOfMonth();
        List<Comptabilisee> charges = concernees(ecritures, "62", l -> l.getDebit().subtract(l.getCredit()));

        List<Ecart> ecarts = new ArrayList<>();
        for (Object[] r : mouvementRepository.liquideEtPayeParEngagement(debut, fin)) {
            long liquide = (Long) r[1];
            long paye = (Long) r[2];
            if (liquide != paye) {
                ecarts.add(ecart(TypeEcart.LIQUIDATION_ET_PAIEMENT, (String) r[0], liquide > paye
                        ? "Reste à payer sur les liquidations du mois" : "Paiement d'une liquidation antérieure", null,
                        liquide, paye, null));
            }
        }

        Map<UUID, Comptabilisee> parId = charges.stream()
                .collect(Collectors.toMap(c -> c.ecriture().getId(), Function.identity()));
        Map<UUID, Long> liquideParEcriture = new HashMap<>();
        for (Object[] r : mouvementRepository.liquidationsDuMois(debut, fin)) {
            String numero = (String) r[0];
            long montant = (Long) r[1];
            UUID ecritureId = liquidationRepository.findByNumero(numero).map(LiquidationEntity::getEcritureId).orElse(null);
            if (ecritureId != null && parId.containsKey(ecritureId)) {
                liquideParEcriture.merge(ecritureId, montant, Long::sum);
            } else {
                ecarts.add(ecart(TypeEcart.LIQUIDATION_NON_COMPTABILISEE, numero, ecritureId == null
                        ? "Aucune écriture ne la constate" : "Comptabilisée un autre mois", (LocalDate) r[2], montant, null, 0L));
            }
        }
        for (Comptabilisee c : charges) {
            long liquide = liquideParEcriture.getOrDefault(c.ecriture().getId(), 0L);
            if (liquide != c.montant()) {
                ecarts.add(ecart(liquide == 0 ? TypeEcart.CHARGE_SANS_LIQUIDATION : TypeEcart.MONTANTS_DIFFERENTS,
                        c.ecriture().getNumeroPiece(), c.ecriture().getLibelle(), c.ecriture().getDateComptable(), liquide,
                        null, c.montant()));
            }
        }
        return new Volet(mouvementRepository.totalDuMois(TypeMouvement.LIQUIDATION, debut, fin),
                mouvementRepository.totalDuMois(TypeMouvement.PAIEMENT, debut, fin), total(charges), ecarts);
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    /** Écritures qui touchent ces classes de comptes, hors charges et produits calculés. */
    private static List<Comptabilisee> concernees(List<EcritureEntity> ecritures, String classes,
                                                  Function<LigneEcritureEntity, BigDecimal> montant) {
        return ecritures.stream().map(e -> new Comptabilisee(e, e.getLignes().stream()
                        .filter(l -> l.getCompteCode() != null && l.getCompteCode().length() >= 2
                                && classes.indexOf(l.getCompteCode().charAt(0)) >= 0
                                && !CALCULES.contains(l.getCompteCode().substring(0, 2)))
                        .map(montant).reduce(BigDecimal.ZERO, BigDecimal::add)
                        .setScale(0, RoundingMode.HALF_UP).longValue()))
                .filter(c -> c.montant() != 0).toList();
    }

    private static long total(List<Comptabilisee> ecritures) {
        return ecritures.stream().mapToLong(Comptabilisee::montant).sum();
    }

    private static Ecart ecart(TypeEcart type, String piece, String libelle, LocalDate date, Long budget,
                               Long tresorerie, Long comptabilite) {
        return new Ecart(type, type.libelle(), piece, libelle, date, budget, tresorerie, comptabilite);
    }

    // ─── Export ─────────────────────────────────────────────────────────────

    public FichierExport exporterRapprochement(ExporterListeInput<RapprochementInput> input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPROCHEMENT);

        RapprochementOutput r = consulterRapprochement(input.filtres());
        List<Rangee> rangees = new ArrayList<>();
        ajouter(rangees, "Recettes", r.recettes());
        ajouter(rangees, "Dépenses", r.depenses());
        return export.exporter("rapprochement-" + YearMonth.of(r.annee(), r.mois()),
                "Rapprochement budget, trésorerie et comptabilité — " + r.periode(), input.format(), COLONNES,
                List.of("Mois : " + r.periode()), rangees);
    }

    private static void ajouter(List<Rangee> rangees, String nom, Volet volet) {
        rangees.add(new Rangee(nom, "TOTAL DU MOIS", null, null, null, volet.budget(), volet.tresorerie(),
                volet.comptabilite()));
        volet.ecarts().forEach(e -> rangees.add(new Rangee(nom, e.typeLibelle(), e.piece(), e.libelle(), e.date(),
                e.budget(), e.tresorerie(), e.comptabilite())));
    }
}
