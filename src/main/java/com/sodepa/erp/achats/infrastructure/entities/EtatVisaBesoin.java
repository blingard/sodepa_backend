package com.sodepa.erp.achats.infrastructure.entities;

/** Où en est le visa budgétaire d'une demande d'acquisition (US-BUD-241). */
public enum EtatVisaBesoin {
    /** Pas de demande en cours : ligne à choisir, montant absent, ou article en stock. */
    NON_DEMANDE,
    A_VISER,
    /** Crédit mis de côté : la commande peut se préparer. */
    VISE,
    REFUSE
}
