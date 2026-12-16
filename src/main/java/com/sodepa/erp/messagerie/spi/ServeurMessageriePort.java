package com.sodepa.erp.messagerie.spi;

import java.util.List;

/**
 * Ce que l'ERP demande au serveur de mail pour gérer les boîtes : les créer,
 * leur donner le mot de passe d'application de l'ERP, les ouvrir ou les fermer.
 *
 * <p>Chaque appel est idempotent : rejouer une création déjà faite ne crée
 * rien de plus, et met seulement à jour le mot de passe et le quota.</p>
 */
public interface ServeurMessageriePort {

    /** Nom du serveur, pour les journaux et l'écran d'administration. */
    String nom();

    /**
     * Crée la boîte si elle n'existe pas, active, avec ce quota, et lui donne
     * ce mot de passe d'application. Le mot de passe n'est valable que pour
     * l'IMAP et l'envoi authentifié.
     *
     * @param adresse     adresse complète, en minuscules
     * @param nomAffiche  nom du titulaire, ou de la boîte partagée
     * @param quotaMo     taille de la boîte en mébioctets
     * @param motDePasse  mot de passe d'application de l'ERP, en clair
     */
    void creerBoite(String adresse, String nomAffiche, int quotaMo, String motDePasse);

    /** Remplace le mot de passe d'application de l'ERP pour cette boîte. */
    void changerMotDePasse(String adresse, String motDePasse);

    /**
     * Ouvre ou ferme la boîte. Fermée, elle ne reçoit plus rien et n'accepte
     * plus de connexion ; son contenu est conservé.
     */
    void activer(String adresse, boolean active);

    /** Change la taille d'une boîte, ouverte ou fermée. */
    void changerQuota(String adresse, int quotaMo);

    /** Vrai si le serveur connaît cette boîte, ouverte ou fermée. */
    boolean existe(String adresse);

    /**
     * Redirige le courrier qui arrive à cette adresse vers ces destinataires,
     * à la place de la boîte, qu'elle soit ouverte ou fermée. Une liste vide
     * retire la redirection : le courrier revient à la boîte.
     */
    void rediriger(String adresse, List<String> vers);

    /** Erreur du serveur de mail, avec un message lisible. */
    class ServeurMessagerieException extends RuntimeException {
        public ServeurMessagerieException(String message) {
            super(message);
        }

        public ServeurMessagerieException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
