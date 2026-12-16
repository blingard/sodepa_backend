package com.sodepa.erp.messagerie.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Messagerie professionnelle : une boîte par compte lié à un employé, ouverte
 * par l'ERP avec un mot de passe d'application qui lui est propre.
 *
 * <p>Le serveur de mail est interchangeable : docker-mailserver pour les
 * essais locaux, mailcow en production. Sans serveur configuré, les boîtes
 * sont préparées mais restent « à créer ».</p>
 */
@Component
@ConfigurationProperties(prefix = "sodepa.messagerie")
@Getter
@Setter
public class MessagerieProperties {

    /** Serveur de mail : {@code aucun}, {@code docker-mailserver} ou {@code mailcow}. */
    private String serveur = "aucun";

    /** Domaine des adresses professionnelles. */
    private String domaine = "sodepa.cm";

    /** Taille d'une boîte, en mébioctets. */
    private int quotaMo = 1024;

    /** Taille maximale d'un message, pièces jointes comprises, en mébioctets. */
    private int tailleMaxMessageMo = 10;

    /**
     * Clé de chiffrement des mots de passe d'application (32 octets en
     * Base64). Lue dans Vault, jamais dans un fichier versionné.
     */
    private String cle;

    /** Délai entre deux passes de création des boîtes en attente, en millisecondes. */
    private long delaiProvisionnementMs = 60_000;

    /** Délai entre deux passages du suivi des départs (copies, redirections, retours). */
    private long delaiDepartsMs = 60_000;

    /** Messages copiés au plus par passage, tous départs confondus. */
    private int messagesParPassage = 500;

    /** Boîtes veillées au plus par serveur de l'application (une connexion IMAP chacune), pour le temps réel. */
    private int boitesVeilleesMax = 200;

    private Imap imap = new Imap();
    private Smtp smtp = new Smtp();
    private DockerMailserver dockerMailserver = new DockerMailserver();
    private Mailcow mailcow = new Mailcow();

    @Getter
    @Setter
    public static class Imap {
        private String hote = "localhost";
        private int port = 3143;
        /** IMAPS (TLS dès la connexion) plutôt qu'IMAP en clair. */
        private boolean ssl = false;
        /** Passage en TLS par STARTTLS, exigé s'il est vrai. */
        private boolean starttls = false;
    }

    @Getter
    @Setter
    public static class Smtp {
        private String hote = "localhost";
        private int port = 3587;
        private boolean ssl = false;
        private boolean starttls = false;
    }

    @Getter
    @Setter
    public static class DockerMailserver {
        /**
         * Dossier de configuration de docker-mailserver, partagé avec son
         * conteneur ({@code /tmp/docker-mailserver}) : l'ERP y écrit les
         * comptes, les quotas et les redirections.
         */
        private String dossierConfig = "docker-data/dms/config";
    }

    @Getter
    @Setter
    public static class Mailcow {
        /** Adresse de mailcow, par exemple {@code https://mail.sodepa.cm}. */
        private String url;
        /** Clé d'API en lecture-écriture (en-tête X-API-Key), lue dans Vault. */
        private String cleApi;
    }
}
