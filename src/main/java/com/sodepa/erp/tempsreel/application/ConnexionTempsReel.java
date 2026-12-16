package com.sodepa.erp.tempsreel.application;

import java.util.UUID;

/**
 * Un compte suit ou ne suit plus le temps réel sur ce serveur : premier flux
 * ouvert, dernier flux fermé.
 */
public record ConnexionTempsReel(UUID compteId, boolean connecte) {
}
