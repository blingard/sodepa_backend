package com.sodepa.erp.budgetaire.campagne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.EtatActe;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.CampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.CampagneRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Retrouve la campagne d'un exercice, et dit si ses travaux sont ouverts.
 *
 * <p>
 * Les travaux d'une campagne vont de la signature de la lettre-circulaire à
 * l'approbation du budget : avant, personne n'a été saisi ; après, le budget
 * est voté.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class CampagneEnCours {

    private final ExerciceBudgetaireRepository exerciceRepository;
    private final CampagneRepository campagneRepository;

    public ExerciceBudgetaireEntity exercice(Integer annee) {
        return exerciceRepository.findByAnnee(annee)
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice " + annee + " n'existe pas."));
    }

    public CampagneEntity campagne(Integer annee) {
        return campagneRepository.findByExerciceId(exercice(annee).getId())
                .orElseThrow(() -> new RessourceIntrouvableException("La campagne " + annee + " n'est pas ouverte."));
    }

    /** Exercice dont la campagne reçoit des travaux. */
    public ExerciceBudgetaireEntity ouverte(Integer annee) {
        ExerciceBudgetaireEntity exercice = exercice(annee);
        exigerOuverte(exercice);
        return exercice;
    }

    public void exigerOuverte(ExerciceBudgetaireEntity exercice) {
        if (!lettreSignee(exercice)) {
            throw new ConflitMetierException("CAMPAGNE_NON_OUVERTE", "La campagne " + exercice.getAnnee()
                    + " commence à la signature de sa lettre-circulaire.");
        }
        exigerEnPreparation(exercice);
    }

    /** Même question, pour dire à l'écran ce qui est possible. */
    public boolean estOuverte(ExerciceBudgetaireEntity exercice) {
        return exercice.getEtat() == EtatExercice.EN_PREPARATION && lettreSignee(exercice);
    }

    static void exigerEnPreparation(ExerciceBudgetaireEntity exercice) {
        if (exercice.getEtat() != EtatExercice.EN_PREPARATION) {
            throw new ConflitMetierException("BUDGET_VERROUILLE", "Le budget " + exercice.getAnnee()
                    + " est déjà approuvé : sa préparation est terminée.");
        }
    }

    private boolean lettreSignee(ExerciceBudgetaireEntity exercice) {
        return campagneRepository.findByExerciceId(exercice.getId())
                .filter(c -> c.getEtat() == EtatActe.SIGNE).isPresent();
    }
}
