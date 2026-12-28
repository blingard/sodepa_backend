package com.sodepa.erp.budgetaire.reallocation.application;

import com.sodepa.erp.utils.Permissions;

import java.util.Set;

import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.ANALYSEE;
import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.AU_COMITE;
import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.A_DECIDER;
import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.A_EXECUTER;
import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.A_REGULARISER_CA;
import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.A_REVOIR;
import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.COMPLEMENT_DEMANDE;
import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.EN_ATTENTE_CA;
import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.EN_ATTENTE_TUTELLE;
import static com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation.SOUMISE;

/**
 * Geste qu'un utilisateur peut faire sur une demande : son habilitation, les
 * états où il a un sens, et qui en est écarté.
 *
 * <p>
 * Tout le circuit se lit ici. L'ordre des étapes et la séparation des
 * personnes viennent de la procédure : ils sont portés par le budget, et non
 * par le moteur de validation générique, où chacun pourrait les reconfigurer.
 * Ce que la procédure laisse au choix de la Direction Générale (seuil, niveaux,
 * délai) est dans les paramètres.
 * </p>
 */
public enum GesteReallocation {
    COMPLETER("être complétée", Permissions.DEMANDER_BUDGET_REALLOCATION, Personne.LE_DEMANDEUR, COMPLEMENT_DEMANDE),
    ABANDONNER("être abandonnée", Permissions.DEMANDER_BUDGET_REALLOCATION, Personne.LE_DEMANDEUR,
            SOUMISE, COMPLEMENT_DEMANDE, ANALYSEE, AU_COMITE, A_DECIDER),
    ANALYSER("être analysée", Permissions.ANALYSER_BUDGET_REALLOCATION, Personne.NOUVELLE, SOUMISE),
    DEMANDER_COMPLEMENT("être renvoyée au demandeur", Permissions.ANALYSER_BUDGET_REALLOCATION,
            Personne.PAS_LE_DEMANDEUR, SOUMISE),
    /** Demande irrecevable, refus du CA, décision devenue inexécutable. */
    CLASSER("être classée sans suite", Permissions.ANALYSER_BUDGET_REALLOCATION, Personne.PAS_LE_DEMANDEUR,
            SOUMISE, EN_ATTENTE_CA, A_REVOIR),
    PROPOSER("être proposée au DG", Permissions.PROPOSER_BUDGET_REALLOCATION, Personne.NOUVELLE, ANALYSEE),
    RENVOYER("être renvoyée à l'analyse", Permissions.PROPOSER_BUDGET_REALLOCATION, Personne.PAS_LE_DEMANDEUR,
            ANALYSEE),
    DONNER_AVIS("recevoir l'avis du comité", Permissions.DONNER_AVIS_BUDGET_REALLOCATION, Personne.NOUVELLE, AU_COMITE),
    DECIDER("être décidée", Permissions.DECIDER_BUDGET_REALLOCATION, Personne.NOUVELLE, A_DECIDER),
    /** Le DG agit avant tout avis : seul le demandeur en est écarté. */
    PRENDRE_MESURE("faire l'objet d'une mesure conservatoire", Permissions.PRENDRE_MESURE_CONSERVATOIRE_BUDGET,
            Personne.PAS_LE_DEMANDEUR, SOUMISE, COMPLEMENT_DEMANDE, ANALYSEE, AU_COMITE, A_DECIDER, EN_ATTENTE_TUTELLE, EN_ATTENTE_CA),
    SAISIR_TUTELLE("être soumise à une tutelle", Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION, Personne.TOUTE,
            ANALYSEE, AU_COMITE, A_DECIDER, EN_ATTENTE_TUTELLE, EN_ATTENTE_CA),
    /** Une réponse peut arriver après une mesure conservatoire : le dossier la reçoit quand même. */
    REPONDRE_TUTELLE("recevoir la réponse d'une tutelle", Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION,
            Personne.TOUTE, EtatReallocation.values()),
    ENREGISTRER_RESOLUTION("recevoir la résolution du CA", Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION,
            Personne.PAS_LE_DEMANDEUR, EN_ATTENTE_CA, A_REGULARISER_CA),
    EXECUTER("être exécutée", Permissions.EXECUTER_BUDGET_REALLOCATION, Personne.NOUVELLE, A_EXECUTER, A_REVOIR);

    /** Qui peut faire le geste, parmi ceux qui en ont l'habilitation. */
    public enum Personne {
        TOUTE,
        LE_DEMANDEUR,
        PAS_LE_DEMANDEUR,
        /** Qui n'a encore franchi aucune étape de ce dossier. */
        NOUVELLE
    }

    private final String libelle;
    private final Permissions permission;
    private final Personne personne;
    private final Set<EtatReallocation> etats;

    GesteReallocation(String libelle, Permissions permission, Personne personne, EtatReallocation... etats) {
        this.libelle = libelle;
        this.permission = permission;
        this.personne = personne;
        this.etats = Set.of(etats);
    }

    /** Ce que la demande subit : « La demande … ne peut pas être analysée ». */
    public String libelle() {
        return libelle;
    }

    public Permissions permission() {
        return permission;
    }

    public Personne personne() {
        return personne;
    }

    public Set<EtatReallocation> etats() {
        return etats;
    }

    /**
     * États où une demande attend ce geste : la boîte de réception de ceux qui
     * peuvent le faire. Une saisine, une mesure ou un classement sont des choix,
     * pas des tâches.
     */
    public Set<EtatReallocation> etatsEnAttente() {
        return switch (this) {
            case COMPLETER, ANALYSER, PROPOSER, DONNER_AVIS, DECIDER, ENREGISTRER_RESOLUTION, EXECUTER -> etats;
            case REPONDRE_TUTELLE -> Set.of(EN_ATTENTE_TUTELLE);
            default -> Set.of();
        };
    }
}
