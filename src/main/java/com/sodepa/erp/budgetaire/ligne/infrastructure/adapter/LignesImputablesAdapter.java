package com.sodepa.erp.budgetaire.ligne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables.LigneImputable;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.DisponibleTransitoire;
import com.sodepa.erp.share.doublons.CleMetier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lignes imputables : celles des exercices non clos. Un exercice clos ne
 * reçoit plus d'imputation ; un exercice en préparation ou approuvé est
 * accepté, car un besoin s'exprime souvent avant que le budget ne soit rendu
 * exécutoire, et le visa budgétaire vérifie ensuite le crédit disponible.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LignesImputablesAdapter implements LignesImputables {

    /** Un exercice en régime transitoire s'y ajoute en base : ses dépenses obligatoires s'imputent aussi. */
    static final List<String> ETATS_IMPUTABLES = List.of(EtatExercice.EXECUTOIRE.name());

    static final List<String> TOUS_ETATS = java.util.Arrays.stream(EtatExercice.values()).map(Enum::name).toList();

    private final LigneBudgetaireRepository repository;
    private final PerimetreBudgetaire perimetre;
    private final DisponibleTransitoire disponibleTransitoire;

    @Override
    public boolean existe(String reference) {
        String normalisee = CleMetier.normaliser(reference);
        String compacte = compacter(reference);
        if (compacte.isEmpty()) {
            return false;
        }
        return repository.referenceImputable(normalisee, compacte, ETATS_IMPUTABLES);
    }

    @Override
    public long compter(String reference) {
        String compacte = compacter(reference);
        if (compacte.isEmpty()) {
            return 0;
        }
        return repository.compterReferenceImputable(CleMetier.normaliser(reference), compacte, ETATS_IMPUTABLES);
    }

    @Override
    public java.util.Optional<LigneImputable> imputable(java.util.UUID id) {
        if (id == null) {
            return java.util.Optional.empty();
        }
        return lignes(repository.ligneImputable(id.toString(), ETATS_IMPUTABLES)).stream().findFirst();
    }

    @Override
    public java.util.Optional<LigneImputable> ligne(java.util.UUID id) {
        if (id == null) {
            return java.util.Optional.empty();
        }
        return lignes(repository.ligneImputable(id.toString(), TOUS_ETATS)).stream().findFirst();
    }

    private List<LigneImputable> lignes(List<Object[]> rangs) {
        Map<UUID, Long> restes = disponibleTransitoire.restes(rangs.stream().map(l -> UUID.fromString((String) l[0]))
                .toList());
        return rangs.stream().map(l -> {
            UUID id = UUID.fromString((String) l[0]);
            Long reste = restes.get(id);
            return new LigneImputable(id, (String) l[1], (String) l[2], ((Number) l[3]).intValue(),
                    reste == null ? ((Number) l[4]).longValue() : reste, reste != null);
        }).toList();
    }

    @Override
    public java.util.List<LigneImputable> rechercher(String recherche) {
        String normalisee = CleMetier.normaliser(recherche);
        String compacte = compacter(recherche);
        Perimetre portee = perimetre.courant();
        return lignes(repository.lignesImputables(compacte, normalisee.isEmpty() ? compacte : normalisee, ETATS_IMPUTABLES,
                        portee.toutes(), portee.pourRequete(), LIMITE));
    }

    /** Référence normalisée comme {@link CleMetier}, réduite à ses lettres et chiffres (comme en SQL). */
    public static String compacter(String reference) {
        return CleMetier.normaliser(reference).replaceAll("[^a-z0-9]", "");
    }
}
