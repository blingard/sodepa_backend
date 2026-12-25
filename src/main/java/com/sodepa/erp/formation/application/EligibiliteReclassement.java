package com.sodepa.erp.formation.application;

import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.Period;

/**
 * Éligibilité d'un agent au reclassement post-formation (procédures SODEPA) :
 * une ancienneté d'au moins 5 ans et une formation d'au moins 18 mois, l'une
 * et l'autre paramétrables.
 *
 * <p>Contrôlée trois fois, avec les mêmes messages : à la vérification et à la
 * soumission (constats bloquants de la règle de création), puis à
 * l'exécution du circuit, car l'ancienneté se calcule au jour de la création
 * réelle et les seuils peuvent avoir changé entre-temps.</p>
 */
@Component
public class EligibiliteReclassement {

    /** Ancienneté sous le minimum : constat sur {@code employeId}. */
    public static final String ANCIENNETE_INSUFFISANTE = "RECLASSEMENT_ANCIENNETE_INSUFFISANTE";
    /** Formation trop courte : constat sur {@code dureeFormationMois}. */
    public static final String DUREE_INSUFFISANTE = "RECLASSEMENT_DUREE_INSUFFISANTE";

    static final String PARAM_ANCIENNETE = "formation.anciennete_min_reclassement_annees";
    static final String PARAM_DUREE = "formation.duree_min_formation_reclassement_mois";

    /** Paramètres lus tard : les règles de création qui s'en servent naissent tôt. */
    private final ObjectProvider<ParametreConfigurationService> parametres;

    public EligibiliteReclassement(ObjectProvider<ParametreConfigurationService> parametres) {
        this.parametres = parametres;
    }

    /** Ancienneté en années révolues au jour donné ; 0 sans date d'embauche. */
    public static int anciennete(LocalDate dateEmbauche, LocalDate auJour) {
        return dateEmbauche == null ? 0 : Math.max(0, Period.between(dateEmbauche, auJour).getYears());
    }

    /** Refus d'ancienneté, ou {@code null} si l'agent est éligible. */
    public String refusAnciennete(LocalDate dateEmbauche) {
        int annees = anciennete(dateEmbauche, LocalDate.now());
        int minimum = entier(PARAM_ANCIENNETE, 5);
        return annees >= minimum ? null : String.format(
                "Reclassement non éligible : l'employé cumule %d ans d'ancienneté (minimum requis selon les procédures SODEPA : %d ans).",
                annees, minimum);
    }

    /** Refus de durée de formation, ou {@code null} si elle suffit (ou n'est pas renseignée). */
    public String refusDuree(Integer dureeFormationMois) {
        if (dureeFormationMois == null) {
            return null;
        }
        int minimum = entier(PARAM_DUREE, 18);
        return dureeFormationMois >= minimum ? null : String.format(
                "Reclassement non éligible : la formation a duré %d mois (minimum requis donnant droit à reclassement : %d mois).",
                dureeFormationMois, minimum);
    }

    private int entier(String cle, int defaut) {
        ParametreConfigurationService service = parametres.getIfAvailable();
        return service == null ? defaut : service.getInt(cle, defaut);
    }
}
