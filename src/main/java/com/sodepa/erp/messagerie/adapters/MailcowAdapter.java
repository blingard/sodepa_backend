package com.sodepa.erp.messagerie.adapters;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.spi.ServeurMessageriePort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * mailcow, en production, par son API ({@code /api/v1}, en-tête {@code X-API-Key}).
 *
 * <p>La boîte reçoit un mot de passe principal aléatoire que personne ne
 * connaît ni ne garde : l'ERP ne s'en sert jamais. Il ouvre la boîte avec un
 * mot de passe d'application nommé {@value #NOM_APPLICATION}, limité à l'IMAP
 * et à l'envoi authentifié. Pour le changer, l'ERP supprime le sien et en
 * crée un autre.</p>
 *
 * <p>L'API répond 200 même en cas d'échec : seul le champ {@code type} de la
 * réponse dit si l'opération a réussi.</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "sodepa.messagerie", name = "serveur", havingValue = "mailcow")
public class MailcowAdapter implements ServeurMessageriePort {

    static final String NOM_APPLICATION = "ERP SODEPA";
    private static final List<String> PROTOCOLES = List.of("imap_access", "smtp_access");
    private static final SecureRandom ALEA = new SecureRandom();
    /** Corps lus et écrits ici, en texte : indépendant des convertisseurs de l'application. */
    private static final ObjectMapper JSON = new ObjectMapper();

    private final RestClient client;

    public MailcowAdapter(MessagerieProperties proprietes) {
        this(RestClient.builder().requestFactory(fabrique()), proprietes);
    }

    private static SimpleClientHttpRequestFactory fabrique() {
        SimpleClientHttpRequestFactory fabrique = new SimpleClientHttpRequestFactory();
        fabrique.setConnectTimeout(Duration.ofSeconds(5));
        fabrique.setReadTimeout(Duration.ofSeconds(20));
        return fabrique;
    }

    MailcowAdapter(RestClient.Builder constructeur, MessagerieProperties proprietes) {
        MessagerieProperties.Mailcow mailcow = proprietes.getMailcow();
        if (mailcow.getUrl() == null || mailcow.getUrl().isBlank()
                || mailcow.getCleApi() == null || mailcow.getCleApi().isBlank()) {
            throw new IllegalStateException(
                    "Messagerie sur mailcow : sodepa.messagerie.mailcow.url et cle-api sont obligatoires.");
        }
        this.client = constructeur
                .baseUrl(mailcow.getUrl().replaceAll("/+$", "") + "/api/v1")
                .defaultHeader("X-API-Key", mailcow.getCleApi())
                .build();
    }

    @Override
    public String nom() {
        return "mailcow";
    }

    @Override
    public void creerBoite(String adresse, String nomAffiche, int quotaMo, String motDePasse) {
        String cle = normaliser(adresse);
        if (existe(cle)) {
            envoyer("/edit/mailbox", Map.of("items", List.of(cle),
                    "attr", Map.of("name", nomAffiche, "quota", quotaMo, "active", 1)));
        } else {
            String principal = aleatoire();
            Map<String, Object> boite = new LinkedHashMap<>();
            boite.put("local_part", cle.substring(0, cle.indexOf('@')));
            boite.put("domain", cle.substring(cle.indexOf('@') + 1));
            boite.put("name", nomAffiche);
            boite.put("password", principal);
            boite.put("password2", principal);
            boite.put("quota", quotaMo);
            boite.put("active", 1);
            boite.put("force_pw_update", 0);
            // Le droit aux mots de passe d'application : c'est par l'un d'eux que l'ERP ouvre la boîte.
            boite.put("acl", List.of("app_passwds"));
            envoyer("/add/mailbox", boite);
        }
        changerMotDePasse(cle, motDePasse);
        log.info("Boîte {} créée ou mise à jour sur mailcow", cle);
    }

    @Override
    public void changerMotDePasse(String adresse, String motDePasse) {
        String cle = normaliser(adresse);
        List<Integer> anciens = new ArrayList<>();
        JsonNode existants = lire("/get/app-passwd/all/" + cle);
        if (existants != null && existants.isArray()) {
            for (JsonNode a : existants) {
                if (NOM_APPLICATION.equals(a.path("name").asText())) {
                    anciens.add(a.path("id").asInt());
                }
            }
        }
        if (!anciens.isEmpty()) {
            envoyer("/delete/app-passwd", anciens);
        }
        Map<String, Object> application = new LinkedHashMap<>();
        application.put("username", cle);
        application.put("app_name", NOM_APPLICATION);
        application.put("app_passwd", motDePasse);
        application.put("app_passwd2", motDePasse);
        application.put("protocols", PROTOCOLES);
        application.put("active", 1);
        envoyer("/add/app-passwd", application);
    }

    @Override
    public void activer(String adresse, boolean active) {
        envoyer("/edit/mailbox", Map.of("items", List.of(normaliser(adresse)),
                "attr", Map.of("active", active ? 1 : 0)));
    }

    /**
     * Un alias de même adresse que la boîte passe avant elle : le courrier
     * part aux destinataires de l'alias, la boîte n'en reçoit plus.
     */
    @Override
    public void changerQuota(String adresse, int quotaMo) {
        String cle = normaliser(adresse);
        envoyer("/edit/mailbox", Map.of("items", List.of(cle), "attr", Map.of("quota", quotaMo)));
        log.info("Quota de {} porté à {} Mo sur mailcow", cle, quotaMo);
    }

    @Override
    public void rediriger(String adresse, List<String> vers) {
        String cle = normaliser(adresse);
        List<Integer> alias = new ArrayList<>();
        JsonNode existants = lire("/get/alias/all");
        if (existants != null && existants.isArray()) {
            for (JsonNode a : existants) {
                if (cle.equals(normaliser(a.path("address").asText("")))) {
                    alias.add(a.path("id").asInt());
                }
            }
        }
        List<String> cibles = vers == null ? List.of()
                : vers.stream().map(MailcowAdapter::normaliser).distinct().toList();
        if (cibles.isEmpty()) {
            if (!alias.isEmpty()) {
                envoyer("/delete/alias", alias);
            }
            return;
        }
        String destinataires = String.join(",", cibles);
        if (alias.isEmpty()) {
            Map<String, Object> nouveau = new LinkedHashMap<>();
            nouveau.put("address", cle);
            nouveau.put("goto", destinataires);
            nouveau.put("active", 1);
            envoyer("/add/alias", nouveau);
        } else {
            envoyer("/edit/alias", Map.of("items", alias, "attr", Map.of("goto", destinataires, "active", 1)));
        }
    }

    @Override
    public boolean existe(String adresse) {
        JsonNode boite = lire("/get/mailbox/" + normaliser(adresse));
        return boite != null && boite.isObject() && boite.hasNonNull("username");
    }

    private JsonNode lire(String chemin) {
        try {
            return analyser(client.get().uri(chemin).retrieve().body(String.class));
        } catch (RestClientException e) {
            throw new ServeurMessagerieException("mailcow injoignable (" + chemin + ") : " + e.getMessage(), e);
        }
    }

    private void envoyer(String chemin, Object corps) {
        JsonNode reponse;
        try {
            reponse = analyser(client.post().uri(chemin).contentType(MediaType.APPLICATION_JSON)
                    .body(JSON.writeValueAsString(corps)).retrieve().body(String.class));
        } catch (RestClientException | JsonProcessingException e) {
            throw new ServeurMessagerieException("mailcow injoignable (" + chemin + ") : " + e.getMessage(), e);
        }
        verifier(chemin, reponse);
    }

    private static JsonNode analyser(String corps) {
        if (corps == null || corps.isBlank()) {
            return null;
        }
        try {
            return JSON.readTree(corps);
        } catch (JsonProcessingException e) {
            throw new ServeurMessagerieException("Réponse de mailcow illisible : " + e.getOriginalMessage(), e);
        }
    }

    /** Un échec se lit dans {@code type} : {@code danger} ou {@code error}, au premier élément d'un tableau ou à la racine. */
    static void verifier(String chemin, JsonNode reponse) {
        List<JsonNode> messages = new ArrayList<>();
        if (reponse != null && reponse.isArray()) {
            reponse.forEach(messages::add);
        } else if (reponse != null) {
            messages.add(reponse);
        }
        for (JsonNode m : messages) {
            String type = m.path("type").asText("");
            if ("danger".equals(type) || "error".equals(type)) {
                throw new ServeurMessagerieException("mailcow a refusé " + chemin + " : " + m.path("msg"));
            }
        }
    }

    private static String normaliser(String adresse) {
        return adresse.trim().toLowerCase(Locale.ROOT);
    }

    private static String aleatoire() {
        byte[] octets = new byte[24];
        ALEA.nextBytes(octets);
        return "Aa1-" + Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }
}
