package com.sodepa.erp.budgetaire.visa.infrastructure.entities;

/** Cycle d'une demande de visa (§ 5 de la spécification). */
public enum EtatVisa {
    /** Demandé : rien n'est encore mis de côté. */
    A_VISER,
    /** Visé : le crédit est mis de côté, sans limite de durée (H-19). */
    VISE,
    /** Un bon d'engagement a remplacé la mise de côté. */
    CONSOMME,
    /** Crédit rendu : la demande a été abandonnée ou rejetée après le visa. */
    LIBERE,
    /** Visa refusé par le service du budget. */
    REFUSE,
    /** Retirée par son auteur avant le visa. */
    ABANDONNE
}
