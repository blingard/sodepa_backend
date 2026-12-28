package com.sodepa.erp.achats.infrastructure.adapter.regles;

import com.sodepa.erp.achats.infrastructure.entities.EtatVisaBesoin;
import com.sodepa.erp.achats.infrastructure.entities.StatutExpressionBesoin;
import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.achats.presentation.requests.CreerMarcheDossierRequest;
import com.sodepa.erp.budgetaire.ligne.application.ImputationSaisie;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Dossier de commande : fournisseur existant et actif, expression de besoin
 * existante, non rejetée et visée par le service du budget (US-BUD-241), ligne
 * budgétaire d'un exercice ouvert à la dépense (refus sous leur champ). Un dossier non annulé du
 * même fournisseur pour la même expression de besoin — ou, sans expression,
 * de même objet — est un doublon probable. Le numéro (préfixe de la procédure,
 * {@code BC-AAAA-NNNN}…) est attribué à la création réelle.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationMarcheDossier implements RegleDeCreation<CreerMarcheDossierRequest> {

    public static final String TYPE = "MARCHE_DOSSIER";

    private final MarcheDossierRepository repository;
    private final FournisseurRepository fournisseurs;
    private final ExpressionBesoinRepository expressions;
    private final LignesImputables lignes;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerMarcheDossierRequest f, Constats constats) {
        if (f.getFournisseurId() != null) {
            fournisseurs.findById(f.getFournisseurId()).ifPresentOrElse(frn -> {
                if (!frn.isActif()) {
                    constats.refuser("fournisseurId", "FOURNISSEUR_INACTIF",
                            "Le fournisseur " + frn.getRaisonSociale() + " est inactif.");
                }
            }, () -> constats.refuser("fournisseurId", "FOURNISSEUR_INTROUVABLE", "Le fournisseur désigné n'existe pas."));
        }
        if (f.getExpressionBesoinId() != null) {
            expressions.findById(f.getExpressionBesoinId()).ifPresentOrElse(eb -> {
                if (eb.getStatut() == StatutExpressionBesoin.REJETEE) {
                    constats.refuser("expressionBesoinId", "EXPRESSION_BESOIN_REJETEE",
                            "L'expression de besoin " + eb.getNumero() + " a été rejetée.");
                } else if (eb.etatDuVisa() != EtatVisaBesoin.VISE) {
                    constats.refuser("expressionBesoinId", "BESOIN_NON_VISE", "L'expression de besoin " + eb.getNumero()
                            + " n'est pas visée par le service du budget : aucun crédit ne lui est réservé.");
                }
            }, () -> constats.refuser("expressionBesoinId", "EXPRESSION_BESOIN_INTROUVABLE",
                    "L'expression de besoin désignée n'existe pas."));
        }
        ImputationSaisie.controler(lignes, constats, f.getLigneBudgetaireId(), null, "ligneBudgetaireCode", "La ligne",
                f::setLigneBudgetaireCode);
    }

    /** Ligne choisie hors création (modification, attribution, terme d'un circuit) : même contrôle. */
    public void exigerLigne(UUID ligneId, Consumer<String> fixerReference) {
        ImputationSaisie.exiger(lignes, ligneId, null, "ligneBudgetaireCode", "La ligne", fixerReference);
    }

    /** Champs modifiés par une étape de circuit : la ligne choisie écrit la référence, qui ne se saisit pas. */
    public void exigerImputationModifiee(Map<String, Object> champs) {
        ImputationSaisie.choisieDansChamps(lignes, champs, "ligneBudgetaireCode", "La ligne");
    }

    /** Fournisseur, expression de besoin (vide sans elle), objet (vide quand l'expression départage). */
    @Override
    public Optional<CleDoublon> cle(CreerMarcheDossierRequest f) {
        if (f.getFournisseurId() == null) {
            return Optional.empty();
        }
        if (f.getExpressionBesoinId() != null) {
            return Optional.of(CleDoublon.probable("expressionBesoinId",
                    "dossier du même fournisseur pour cette expression de besoin",
                    CleMetier.de(f.getFournisseurId(), f.getExpressionBesoinId(), null)));
        }
        if (CleMetier.normaliser(f.getObjet()).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("objet", "dossier du même fournisseur de même objet",
                CleMetier.de(f.getFournisseurId(), null, f.getObjet())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        String[] parties = cle.valeur().split("\\" + CleMetier.SEPARATEUR, 3);
        return RegleDeCreation.existants(TYPE, repository.memeDossier(parties[0], parties[1], parties[2]));
    }
}
