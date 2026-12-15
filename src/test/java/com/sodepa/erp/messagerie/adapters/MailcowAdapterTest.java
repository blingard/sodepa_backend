package com.sodepa.erp.messagerie.adapters;

import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.spi.ServeurMessageriePort.ServeurMessagerieException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Appels à l'API de mailcow, sur des réponses simulées d'après sa
 * spécification OpenAPI. À vérifier sur un vrai serveur mailcow.
 */
class MailcowAdapterTest {

    private MockRestServiceServer serveur;
    private MailcowAdapter adaptateur;

    @BeforeEach
    void preparer() {
        MessagerieProperties p = new MessagerieProperties();
        p.getMailcow().setUrl("https://mail.sodepa.test/");
        p.getMailcow().setCleApi("cle-de-test");
        RestClient.Builder constructeur = RestClient.builder();
        serveur = MockRestServiceServer.bindTo(constructeur).build();
        adaptateur = new MailcowAdapter(constructeur, p);
    }

    private static final String SUCCES = "[{\"type\":\"success\",\"msg\":[\"ok\"]}]";

    @Test
    @DisplayName("nouvelle boîte : création, puis mot de passe d'application limité à l'IMAP et au SMTP")
    void nouvelleBoite() {
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/get/mailbox/paul.mbarga@sodepa.cm"))
                .andExpect(header("X-API-Key", "cle-de-test"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/add/mailbox"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.local_part").value("paul.mbarga"))
                .andExpect(jsonPath("$.domain").value("sodepa.cm"))
                .andExpect(jsonPath("$.quota").value(1024))
                .andExpect(jsonPath("$.active").value(1))
                .andExpect(jsonPath("$.acl[0]").value("app_passwds"))
                .andRespond(withSuccess(SUCCES, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/get/app-passwd/all/paul.mbarga@sodepa.cm"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/add/app-passwd"))
                .andExpect(jsonPath("$.username").value("paul.mbarga@sodepa.cm"))
                .andExpect(jsonPath("$.app_name").value("ERP SODEPA"))
                .andExpect(jsonPath("$.app_passwd").value("Ms7-secret"))
                .andExpect(jsonPath("$.app_passwd2").value("Ms7-secret"))
                .andExpect(jsonPath("$.protocols.length()").value(2))
                .andExpect(jsonPath("$.protocols[0]").value("imap_access"))
                .andExpect(jsonPath("$.protocols[1]").value("smtp_access"))
                .andRespond(withSuccess(SUCCES, MediaType.APPLICATION_JSON));

        adaptateur.creerBoite("Paul.Mbarga@sodepa.cm", "Paul Mbarga", 1024, "Ms7-secret");
        serveur.verify();
    }

    @Test
    @DisplayName("boîte existante : mise à jour, et remplacement du seul mot de passe de l'ERP")
    void boiteExistante() {
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/get/mailbox/a@sodepa.cm"))
                .andRespond(withSuccess("{\"username\":\"a@sodepa.cm\",\"active\":1}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/edit/mailbox"))
                .andExpect(jsonPath("$.items[0]").value("a@sodepa.cm"))
                .andExpect(jsonPath("$.attr.quota").value(1024))
                .andRespond(withSuccess(SUCCES, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/get/app-passwd/all/a@sodepa.cm"))
                .andRespond(withSuccess("[{\"id\":4,\"name\":\"Thunderbird\"},{\"id\":9,\"name\":\"ERP SODEPA\"}]",
                        MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/delete/app-passwd"))
                .andExpect(content().json("[9]"))
                .andRespond(withSuccess(SUCCES, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/add/app-passwd"))
                .andRespond(withSuccess(SUCCES, MediaType.APPLICATION_JSON));

        adaptateur.creerBoite("a@sodepa.cm", "A", 1024, "Ms7-secret");
        serveur.verify();
    }

    @Test
    @DisplayName("redirection : un alias de même adresse, créé, modifié puis supprimé")
    void redirection() {
        String sansAlias = "[{\"id\":3,\"address\":\"contact@sodepa.cm\",\"goto\":\"accueil@sodepa.cm\"}]";
        String avecAlias = "[{\"id\":3,\"address\":\"contact@sodepa.cm\"},"
                + "{\"id\":12,\"address\":\"Desire.Wetjeng@sodepa.cm\",\"goto\":\"awa.ngo@sodepa.cm\"}]";
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/get/alias/all"))
                .andRespond(withSuccess(sansAlias, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/add/alias"))
                .andExpect(jsonPath("$.address").value("desire.wetjeng@sodepa.cm"))
                .andExpect(jsonPath("$.goto").value("awa.ngo@sodepa.cm"))
                .andExpect(jsonPath("$.active").value(1))
                .andRespond(withSuccess(SUCCES, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/get/alias/all"))
                .andRespond(withSuccess(avecAlias, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/edit/alias"))
                .andExpect(jsonPath("$.items[0]").value(12))
                .andExpect(jsonPath("$.attr.goto").value("paul.mbia@sodepa.cm,awa.ngo@sodepa.cm"))
                .andRespond(withSuccess(SUCCES, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/get/alias/all"))
                .andRespond(withSuccess(avecAlias, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/delete/alias"))
                .andExpect(content().json("[12]"))
                .andRespond(withSuccess(SUCCES, MediaType.APPLICATION_JSON));

        adaptateur.rediriger("desire.wetjeng@sodepa.cm", List.of("Awa.Ngo@sodepa.cm"));
        adaptateur.rediriger("desire.wetjeng@sodepa.cm", List.of("paul.mbia@sodepa.cm", "awa.ngo@sodepa.cm"));
        adaptateur.rediriger("desire.wetjeng@sodepa.cm", List.of());
        serveur.verify();
    }

    @Test
    @DisplayName("quota : seul le quota de la boîte est changé")
    void quota() {
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/edit/mailbox"))
                .andExpect(jsonPath("$.items[0]").value("a@sodepa.cm"))
                .andExpect(jsonPath("$.attr.quota").value(1536))
                .andExpect(jsonPath("$.attr.active").doesNotExist())
                .andRespond(withSuccess(SUCCES, MediaType.APPLICATION_JSON));
        adaptateur.changerQuota("A@sodepa.cm", 1536);
        serveur.verify();
    }

    @Test
    @DisplayName("un refus de mailcow (réponse 200, type danger) est une erreur")
    void refus() {
        serveur.expect(requestTo("https://mail.sodepa.test/api/v1/edit/mailbox"))
                .andExpect(jsonPath("$.attr.active").value(0))
                .andRespond(withSuccess("[{\"type\":\"danger\",\"msg\":[\"access_denied\"]}]",
                        MediaType.APPLICATION_JSON));
        ServeurMessagerieException e = assertThrows(ServeurMessagerieException.class,
                () -> adaptateur.activer("a@sodepa.cm", false));
        assertTrue(e.getMessage().contains("access_denied"));
    }

    @Test
    @DisplayName("sans adresse ni clé d'API, l'adaptateur refuse de démarrer")
    void configurationIncomplete() {
        assertThrows(IllegalStateException.class, () -> new MailcowAdapter(new MessagerieProperties()));
    }
}
