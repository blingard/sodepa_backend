package com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles;

import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieDepenseRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.tresorerie.regies.presentation.requests.EnregistrerDepenseRegieRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Dépense de régie : régie existante et active, date non future, montant sous
 * le plafond d'une menue dépense et couvert par le solde de la caisse (refus
 * sous leur champ). Une dépense de même montant, au même bénéficiaire, le même
 * jour, sur la même régie est un doublon probable : le même bon payé deux fois.
 * L'imputation budgétaire, facultative, reste un texte mais doit désigner une
 * ligne d'un exercice non clos, et une seule ({@link LignesImputables}) ; la
 * ligne choisie par son identifiant ({@code ligneBudgetaireId}) fait foi et
 * donne le texte. Le numéro de pièce
 * ({@code DEP-<régie>-AAAA-NNNNN}) est attribué à la création réelle.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationDepenseRegie implements RegleDeCreation<EnregistrerDepenseRegieRequest> {

    public static final String TYPE = "REGIE_DEPENSE";

    private final TresorerieRegieDepenseRepository repository;
    private final TresorerieRegieRepository regies;
    private final ParametreConfigurationService parametres;
    private final LignesImputables lignes;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(EnregistrerDepenseRegieRequest f, Constats constats) {
        if (f.getDateDepense() != null && f.getDateDepense().isAfter(LocalDate.now())) {
            constats.refuser("dateDepense", "DATE_DEPENSE_FUTURE", "La date de la dépense ne peut pas être future.");
        }
        com.sodepa.erp.budgetaire.ligne.application.ImputationSaisie.controler(lignes, constats, f.getLigneBudgetaireId(),
                f.getImputationBudgetaire(), "imputationBudgetaire", "L'imputation", f::setImputationBudgetaire);
        BigDecimal montant = f.getMontantDepenseFcfa();
        if (montant != null) {
            BigDecimal plafond = parametres.getDecimal("tresorerie.regie_plafond_menue_depense", BigDecimal.valueOf(100_000));
            if (plafond != null && montant.compareTo(plafond) > 0) {
                constats.refuser("montantDepenseFcfa", "PLAFOND_DEPENSE_DEPASSE", String.format(
                        "La dépense de %s FCFA excède le plafond légal autorisé pour les menues dépenses de régie (%s FCFA)",
                        montant, plafond));
            }
        }
        if (f.getRegieId() == null) {
            return;
        }
        regies.findById(f.getRegieId()).ifPresentOrElse(regie -> {
            if (!regie.isActif()) {
                constats.refuser("regieId", "REGIE_INACTIVE", "La régie " + regie.getCode() + " est inactive.");
            } else if (montant != null && !constats.refuse("montantDepenseFcfa")
                    && regie.getSoldeActuelFcfa() != null && regie.getSoldeActuelFcfa().compareTo(montant) < 0) {
                constats.refuser("montantDepenseFcfa", "SOLDE_REGIE_INSUFFISANT", String.format(
                        "Solde insuffisant en caisse de régie (%s FCFA disponibles pour une dépense de %s FCFA)",
                        regie.getSoldeActuelFcfa(), montant));
            }
        }, () -> constats.refuser("regieId", "REGIE_INTROUVABLE", "La régie désignée n'existe pas."));
    }

    /**
     * Imputation seule, hors création : modification, engagement, création au
     * terme d'un circuit. Même contrôle qu'à la création ; la ligne choisie
     * réécrit le texte ({@code fixerTexte}).
     *
     * @param champTexte nom du champ texte dans les refus
     */
    public void exigerImputation(java.util.UUID ligneId, String texte, String champTexte,
                                 java.util.function.Consumer<String> fixerTexte) {
        com.sodepa.erp.budgetaire.ligne.application.ImputationSaisie.exiger(lignes, ligneId, texte, champTexte,
                "L'imputation", fixerTexte);
    }

    /** Champs modifiés par une étape de circuit sur l'entité : ligne choisie et texte ({@code imputationBudgetaire}). */
    public void exigerImputationModifiee(java.util.Map<String, Object> champs) {
        com.sodepa.erp.budgetaire.ligne.application.ImputationSaisie.exigerDansChamps(lignes, champs,
                "imputationBudgetaire", "L'imputation");
    }

    /** Régie, bénéficiaire, montant sans zéros superflus, date (du jour sans date saisie). */
    @Override
    public Optional<CleDoublon> cle(EnregistrerDepenseRegieRequest f) {
        if (f.getRegieId() == null || f.getMontantDepenseFcfa() == null
                || CleMetier.normaliser(f.getBeneficiaire()).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("montantDepenseFcfa",
                "dépense de même montant au même bénéficiaire le même jour",
                CleMetier.de(f.getRegieId(), f.getBeneficiaire(),
                        f.getMontantDepenseFcfa().stripTrailingZeros().toPlainString(),
                        f.getDateDepense() != null ? f.getDateDepense() : LocalDate.now())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        String[] parties = cle.valeur().split("\\" + CleMetier.SEPARATEUR, -1);
        int n = parties.length;
        // Le bénéficiaire peut contenir le séparateur : régie en tête, montant et date en queue.
        String beneficiaire = String.join(CleMetier.SEPARATEUR, java.util.Arrays.copyOfRange(parties, 1, n - 2));
        return RegleDeCreation.existants(TYPE,
                repository.memeDepense(parties[0], beneficiaire, parties[n - 2], parties[n - 1]));
    }
}
