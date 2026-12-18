package com.sodepa.erp.achats.infrastructure.adapter.regles;

import com.sodepa.erp.achats.infrastructure.entities.StatutExpressionBesoin;
import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.achats.presentation.requests.CreerMarcheDossierRequest;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Dossier de commande : fournisseur existant et actif, expression de besoin
 * existante et non rejetée, ligne budgétaire, facultative, désignant une ligne
 * d'un exercice non clos, et une seule ({@link LignesImputables}) — ou choisie
 * par son identifiant ({@code ligneBudgetaireId}), qui donne alors le code —
 * (refus sous leur champ). Un dossier non annulé du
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
                }
            }, () -> constats.refuser("expressionBesoinId", "EXPRESSION_BESOIN_INTROUVABLE",
                    "L'expression de besoin désignée n'existe pas."));
        }
        com.sodepa.erp.budgetaire.ligne.application.ImputationSaisie.controler(lignes, constats, f.getLigneBudgetaireId(),
                f.getLigneBudgetaireCode(), "ligneBudgetaireCode", "La ligne", f::setLigneBudgetaireCode);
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
                "La ligne", fixerTexte);
    }

    /** Champs modifiés par une étape de circuit sur l'entité : ligne choisie et texte ({@code ligneBudgetaireCode}). */
    public void exigerImputationModifiee(java.util.Map<String, Object> champs) {
        com.sodepa.erp.budgetaire.ligne.application.ImputationSaisie.exigerDansChamps(lignes, champs,
                "ligneBudgetaireCode", "La ligne");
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
