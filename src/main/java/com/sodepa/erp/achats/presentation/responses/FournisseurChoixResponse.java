package com.sodepa.erp.achats.presentation.responses;

import java.util.UUID;

/** Ce qu'il faut pour choisir un fournisseur dans un formulaire, sans ses coordonnées bancaires. */
public record FournisseurChoixResponse(UUID id, String code, String raisonSociale) {
}
