package com.sodepa.erp.achats.infrastructure.adapter.regles;

import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.achats.presentation.requests.CreerExpressionBesoinRequest;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Expression de besoin : unité et demandeur existants (refus sous leur champ).
 * Une expression de la même unité, de l'année en cours et non rejetée, qui
 * porte déjà l'un des articles demandés (même désignation), est un doublon
 * probable : le même besoin exprimé deux fois. L'imputation budgétaire, facultative,
 * reste un texte mais doit désigner une ligne d'un exercice non clos
 * ({@link LignesImputables}) ; le crédit est contrôlé au visa budgétaire. Le numéro ({@code EB-AAAA-NNNN})
 * est attribué à la création réelle.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationExpressionBesoin implements RegleDeCreation<CreerExpressionBesoinRequest> {

    public static final String TYPE = "EXPRESSION_BESOIN";

    private final ExpressionBesoinRepository repository;
    private final UniteOrganisationnelleRepository unites;
    private final EmployeRepository employes;
    private final LignesImputables lignes;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerExpressionBesoinRequest f, Constats constats) {
        if (f.getUniteOrganisationnelleId() != null && !unites.existsById(f.getUniteOrganisationnelleId())) {
            constats.refuser("uniteOrganisationnelleId", "UNITE_INTROUVABLE", "Unité organisationnelle introuvable.");
        }
        if (f.getDemandeurId() != null && !employes.existsById(f.getDemandeurId())) {
            constats.refuser("demandeurId", "DEMANDEUR_INTROUVABLE", "Le demandeur désigné n'est pas un employé connu.");
        }
        String imputation = f.getLigneBudgetaireImputation();
        if (imputation != null && !imputation.isBlank() && !lignes.existe(imputation)) {
            constats.refuser("ligneBudgetaireImputation", LignesImputables.INTROUVABLE,
                    "L'imputation « " + imputation.strip() + " » ne désigne aucune ligne budgétaire d'un exercice ouvert.");
        }
    }

    /** Unité puis désignations des articles, normalisées et triées : l'ordre des lignes ne compte pas. */
    @Override
    public Optional<CleDoublon> cle(CreerExpressionBesoinRequest f) {
        List<String> designations = f.getLignes() == null ? List.of() : f.getLignes().stream()
                .filter(Objects::nonNull)
                .map(l -> CleMetier.normaliser(l.getDesignation()))
                .filter(d -> !d.isEmpty())
                .distinct()
                .sorted()
                .toList();
        if (f.getUniteOrganisationnelleId() == null || designations.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("lignes", "article déjà demandé par cette unité cette année",
                CleMetier.de(Stream.concat(Stream.of(f.getUniteOrganisationnelleId()), designations.stream()).toArray())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        List<String> parties = new ArrayList<>(Arrays.asList(cle.valeur().split("\\" + CleMetier.SEPARATEUR, -1)));
        String unite = parties.removeFirst();
        return RegleDeCreation.existants(TYPE, repository.memeBesoin(unite, parties));
    }
}
