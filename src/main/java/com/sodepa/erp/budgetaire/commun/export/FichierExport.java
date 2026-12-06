package com.sodepa.erp.budgetaire.commun.export;

/** Fichier produit, prêt à être rendu en pièce jointe. */
public record FichierExport(String nomFichier, String typeMime, byte[] contenu) {
}
