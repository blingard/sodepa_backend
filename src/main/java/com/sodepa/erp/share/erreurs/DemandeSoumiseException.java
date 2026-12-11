package com.sodepa.erp.share.erreurs;

import org.springframework.http.HttpStatus;

import java.util.Map;
import java.util.UUID;

/**
 * Réponse 202 : l'opération n'est pas faite, elle attend sa validation.
 * Ce n'est pas une erreur ; la forme d'exception permet de ne rien changer
 * aux méthodes, qui restent écrites comme si elles s'exécutaient.
 */
public class DemandeSoumiseException extends ApiException {

    public DemandeSoumiseException(UUID demandeId, String libelle) {
        super(HttpStatus.ACCEPTED, "DEMANDE_SOUMISE",
                "Demande envoyée en validation : " + libelle + ". Elle sera appliquée une fois approuvée.",
                Map.of("demandeId", demandeId.toString()));
    }
}
