package com.sodepa.erp.tempsreel.application;

/** Ce qui a changé, et que l'écran doit relire. */
public enum Sujet {
    /** Mes notifications : la cloche. */
    NOTIFICATIONS,
    /** Des tâches de validation : la liste « À valider ». */
    TACHES,
    /** Mes droits : les menus et les boutons. */
    DROITS,
    /** Une boîte de messagerie que j'ouvre : le compteur de mails. */
    MESSAGES,
    /** Une de mes discussions : ses messages, ses participants ou ce que j'en ai lu. */
    DISCUSSIONS,
    /** Un appel commence, est pris ou finit dans une de mes discussions. */
    APPELS,
    /** Une réunion où je suis : planifiée, déplacée, annulée, sur le point de commencer, ou une réponse. */
    REUNIONS
}
