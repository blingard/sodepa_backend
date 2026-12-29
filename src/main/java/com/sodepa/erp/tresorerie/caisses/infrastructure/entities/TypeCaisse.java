package com.sodepa.erp.tresorerie.caisses.infrastructure.entities;

/**
 * Typologie réglementaire des caisses SODEPA (M37).
 */
public enum TypeCaisse {
    /** Caisse A — Recettes / Encaissements (versement banque obligatoire). */
    CAISSE_A_RECETTES,
    /** Caisse B — Menues dépenses / Avances (plafond encadré, dépenses ≤ 100 000 FCFA). */
    CAISSE_B_MENUES_DEPENSES,
    /** Caisse centrale du Siège (Direction Générale). */
    CAISSE_CENTRALE
}
