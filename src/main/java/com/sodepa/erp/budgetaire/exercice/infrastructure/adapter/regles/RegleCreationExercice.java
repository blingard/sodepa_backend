package com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.regles;

import com.sodepa.erp.budgetaire.exercice.application.inputs.CreerExerciceInput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Year;
import java.util.List;
import java.util.Optional;

/**
 * Création d'un exercice budgétaire : année saisie, entre {@value #PREMIERE_ANNEE}
 * et l'année suivante ; une année n'a qu'un exercice (contrainte unique en
 * base), qu'il existe déjà ou qu'une demande l'attende.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationExercice implements RegleDeCreation<CreerExerciceInput> {

    public static final String TYPE = "BUDGET_EXERCICE";

    /** Plus ancien exercice accepté : en deçà, c'est une faute de frappe. */
    public static final int PREMIERE_ANNEE = 2000;

    private final ExerciceBudgetaireRepository exercices;
    private final Clock horloge;

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * Au plus l'exercice suivant : la procédure prépare le budget N+1 pendant
     * l'exercice N, jamais au-delà. Une année plus lointaine est presque
     * toujours une faute de frappe (2207 pour 2027), et un exercice créé ne se
     * supprime pas.
     */
    @Override
    public void controler(CreerExerciceInput f, Constats constats) {
        if (f.annee() == null) {
            constats.refuser("annee", "ANNEE_OBLIGATOIRE", "Indiquez l'année de l'exercice.");
            return;
        }
        int anneeMax = Year.now(horloge).getValue() + 1;
        if (f.annee() < PREMIERE_ANNEE || f.annee() > anneeMax) {
            constats.refuser("annee", "ANNEE_HORS_BORNES",
                    "L'année de l'exercice doit être comprise entre " + PREMIERE_ANNEE + " et " + anneeMax
                            + " : seul l'exercice suivant se prépare à l'avance.");
        }
    }

    @Override
    public Optional<CleDoublon> cle(CreerExerciceInput f) {
        return f.annee() == null ? Optional.empty()
                : Optional.of(CleDoublon.certaine("annee", "année de l'exercice", CleMetier.de(f.annee())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, exercices.memeAnnee(cle.valeur()));
    }

    @Override
    public Optional<String> messageExistant(CleDoublon cle) {
        return Optional.of("L'exercice " + cle.valeur() + " existe déjà.");
    }
}
