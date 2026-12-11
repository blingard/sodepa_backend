package com.sodepa.erp.configuration.ratelimit;

/**
 * Ce qui distingue deux compteurs d'une même règle de limitation de débit.
 */
public enum ThrottleKeyType {
    /** Adresse du client (routes d'authentification) ou adresse et navigateur. */
    PUBLIC_ENDPOINT,
    /**
     * Adresse du client <em>et</em> identifiant de connexion lu dans le corps
     * (#225) : les agents d'un même site, qui sortent par une seule adresse,
     * ont chacun leur compteur. Le plafond {@code ip-limit} de la règle borne
     * en plus l'adresse seule, contre l'essai d'identifiants en série.
     */
    PUBLIC_IP_AND_USERNAME,
    AUTHENTICATED_USER,
    AUTHENTICATED_ENDPOINT
}
