package com.sodepa.erp.ged.core.spi;

import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Port SPI d'identité et d'habilitations.
 * <p>
 * Tout projet hôte fournit l'identité courante exclusivement à partir de son mécanisme
 * d'authentification vérifié, sans passe-droit implicite ni repli vers un utilisateur par défaut.
 * </p>
 */
public interface GedIdentityPort {

    /**
     * Retourne l'acteur authentifié courant, ou {@link Optional#empty()} si la requête est anonyme.
     */
    Optional<GedActor> getCurrentActor();

    /**
     * Exige un acteur authentifié valide (fail-closed).
     */
    GedActor requireCurrentActor() throws GedAccessDeniedException;

    /**
     * Exige que l'acteur authentifié courant détienne explicitement la permission demandée.
     */
    void requirePermission(String permissionCode) throws GedAccessDeniedException;

    /**
     * Vérifie sans lever d'exception si l'acteur courant détient explicitement la permission demandée.
     */
    boolean hasPermission(String permissionCode);

    /**
     * Postes que l'acteur courant occupe aujourd'hui, le principal d'abord :
     * ce sont les seuls au nom desquels il peut émettre un document. Un hôte
     * qui ne gère pas de postes n'en renvoie aucun, et l'émission est refusée.
     */
    default List<GedPosteEmetteur> postesEmetteurs() {
        return List.of();
    }

    /** Poste occupé, et l'unité au nom de laquelle il émet. */
    record GedPosteEmetteur(String posteCode, String posteIntitule, String uniteCode, String uniteIntitule) {
    }

    /**
     * Identité immuable d'un acteur résolu depuis le projet hôte (sans privilège implicite caché).
     */
    record GedActor(
            String userId,
            String username,
            String displayName,
            String tenantId,
            Set<String> permissions,
            Set<String> posteCodes,
            Set<String> unitCodes
    ) {
        public GedActor {
            permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
            posteCodes = posteCodes == null ? Set.of() : Set.copyOf(posteCodes);
            unitCodes = unitCodes == null ? Set.of() : Set.copyOf(unitCodes);
        }
    }
}
