package com.sodepa.erp.workflow.application.creation;

import java.util.Map;
import java.util.Set;

/**
 * Ce qu'un module fournit pour qu'une étape de circuit puisse créer l'une de
 * ses entités : le formulaire que le valideur remplit, et la création elle-même.
 *
 * <p>Le formulaire est la classe de création de l'API du module (par exemple
 * {@code CreateTiersRequest}) : la réflexion en tire les champs proposés, ses
 * annotations de validation les champs obligatoires et les contrôles. Les
 * données saisies attendent la fin du circuit : {@link #creer} n'est appelé
 * qu'à l'approbation finale, dans la transaction de la décision.</p>
 *
 * @param <F> classe du formulaire de création
 */
public interface CreateurEntite<F> {

    /** Type créé, tel que le nomme le catalogue (ex. {@code TIERS}). */
    String type();

    /** Formulaire de création : ses champs et ses annotations décrivent la saisie. */
    Class<F> formulaire();

    /** Champs qui désignent une autre entité existante : champ → entité visée. */
    default Map<String, ReferenceCible> references() {
        return Map.of();
    }

    /** Champs du formulaire à ne pas proposer (calculés par le module, techniques…). */
    default Set<String> champsIgnores() {
        return Set.of();
    }

    /**
     * Contrôles métier, sans rien écrire (unicité d'un code…). Appelé à la
     * saisie, puis de nouveau juste avant la création.
     *
     * @throws com.sodepa.erp.share.erreurs.RequeteInvalideException si le formulaire ne peut pas aboutir
     */
    default void verifier(F formulaire) {
    }

    /**
     * Contrôle unique de la création, partagé avec l'API du module : quand il
     * est fourni, il remplace {@link #verifier} et apporte le contrôle des
     * doublons (en base, dans les demandes et les saisies en attente).
     */
    default com.sodepa.erp.share.doublons.RegleDeCreation<F> regle() {
        return null;
    }

    /**
     * Contrôle des champs qu'une étape modifie sur une entité existante de ce
     * type (ceux de son entité JPA), à la saisie puis juste avant l'écriture.
     * Les valeurs peuvent être réécrites sur place (texte recalculé depuis la
     * ligne choisie…). Par défaut, aucun contrôle propre au module.
     *
     * @param champs valeurs saisies, déjà conformes au type de chaque champ
     * @throws com.sodepa.erp.share.erreurs.ApiException si la modification ne peut pas aboutir
     */
    default void controlerModification(Map<String, Object> champs) {
    }

    /**
     * Crée l'entité, sans passer par une demande de validation : le circuit qui
     * se termine en tient lieu.
     *
     * @return identifiant de l'entité créée
     */
    String creer(F formulaire, ContexteCreation contexte);
}
