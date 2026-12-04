package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.utils.Permissions;

import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Première attribution des permissions propres qui remplacent les
 * détournements (lot 3 du plan de contrôle d'accès).
 * <p>
 * Le référentiel technique, la GED, la lecture des régies et les objectifs
 * d'unité s'ouvraient avec des permissions d'autres domaines : le droit de
 * créer un bovin ouvrait les sites d'exploitation, celui de créer un dossier
 * de marché ouvrait la GED. Chaque route exige désormais une permission
 * propre. Pour que la bascule ne retire rien à personne, celui qui détient
 * l'une des anciennes permissions reçoit la nouvelle, <strong>une seule
 * fois</strong> : à la création d'un poste ou d'un profil par les seeders, et
 * sur une base existante par le changelog 43.0, qui recopie cette table.
 * Ensuite, la nouvelle permission vit sa vie : l'administrateur la retire ou
 * l'accorde sans toucher aux autres.
 * </p>
 * <p>
 * Seules les permissions de l'ancien budget ({@code VIEW_BUDGET},
 * {@code CREATE_BUDGET_PLAN}, {@code UPDATE_BUDGET_PLAN},
 * {@code VALIDATE_BUDGET_PLAN}) ne transmettent rien : elles n'avaient aucune
 * raison d'ouvrir ces routes et seront supprimées.
 * </p>
 */
public final class RepriseDesDetournements {

    private static final Map<Permissions, Set<Permissions>> ANCIENNES = new EnumMap<>(Permissions.class);

    static {
        ANCIENNES.put(Permissions.VIEW_REGIE, EnumSet.of(
                Permissions.CREATE_APPROVISIONNEMENT, Permissions.VALIDATE_APPROVISIONNEMENT,
                Permissions.UPDATE_APPROVISIONNEMENT, Permissions.SIGNER_DAF_APPROVISIONNEMENT,
                Permissions.SIGNER_DG_APPROVISIONNEMENT, Permissions.CREATE_DEPENSE_REGIE,
                Permissions.VALIDATE_DEPENSE_REGIE));
        ANCIENNES.put(Permissions.MANAGE_OBJECTIF_UNITE, EnumSet.of(
                Permissions.INIT_UPDATE_ORGANIGRAMME, Permissions.UPDATE_UNITE,
                Permissions.DELETE_UNITE, Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME));
        ANCIENNES.put(Permissions.CREATE_SITE_EXPLOITATION, EnumSet.of(
                Permissions.CREATE_UNITE, Permissions.CREATE_BOVIN));
        ANCIENNES.put(Permissions.VALIDATE_SITE_EXPLOITATION, EnumSet.of(
                Permissions.VALIDATE_UNITE, Permissions.VALIDATE_BOVIN));
        ANCIENNES.put(Permissions.CREATE_REFERENTIEL_TECHNIQUE, EnumSet.of(
                Permissions.CREATE_UNITE, Permissions.VALIDATE_UNITE,
                Permissions.CREATE_BOVIN, Permissions.VALIDATE_BOVIN));
        ANCIENNES.put(Permissions.VIEW_DOCUMENT_GED, EnumSet.of(
                Permissions.VIEW_FOLDER, Permissions.LIST_FOLDERS, Permissions.VIEW_EXPRESSION,
                Permissions.VIEW_ECRITURE, Permissions.VIEW_EMPLOYE,
                Permissions.WORKFLOW_SUPERVISION, Permissions.WORKFLOW_READ));
        ANCIENNES.put(Permissions.ARCHIVE_DOCUMENT_GED, EnumSet.of(
                Permissions.CREATE_FOLDER, Permissions.UPDATE_FOLDER, Permissions.CREATE_RECEPTION,
                Permissions.INIT_CREATE_ECRITURE, Permissions.CREATE_EMPLOYE,
                Permissions.WORKFLOW_DECISION, Permissions.WORKFLOW_CONFIG));
        ANCIENNES.put(Permissions.SIGN_DOCUMENT_GED, EnumSet.of(
                Permissions.VALIDATE_OR_REJECT_ECRITURE, Permissions.VALIDATE_FOLDER,
                Permissions.VALIDATE_EMPLOYE));
        ANCIENNES.put(Permissions.DELETE_DOCUMENT_GED, EnumSet.of(
                Permissions.DELETE_EMPLOYE, Permissions.DELETE_UNITE));
    }

    private RepriseDesDetournements() {
    }

    /**
     * Ajoute aux permissions données chaque permission propre dont l'une des
     * anciennes y figure. Rend un nouvel ensemble modifiable.
     */
    public static Set<Permissions> completer(Collection<Permissions> permissions) {
        Set<Permissions> resultat = permissions == null || permissions.isEmpty()
                ? EnumSet.noneOf(Permissions.class) : EnumSet.copyOf(permissions);
        ANCIENNES.forEach((propre, anciennes) -> {
            if (anciennes.stream().anyMatch(resultat::contains)) {
                resultat.add(propre);
            }
        });
        return resultat;
    }

    /** Table « permission propre → anciennes permissions qui la transmettent », pour les tests. */
    static Map<Permissions, Set<Permissions>> table() {
        return Map.copyOf(ANCIENNES);
    }
}
