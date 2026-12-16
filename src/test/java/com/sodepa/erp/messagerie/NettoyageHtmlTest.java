package com.sodepa.erp.messagerie;

import com.sodepa.erp.messagerie.application.NettoyageHtml;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NettoyageHtmlTest {

    @Test
    @DisplayName("ni script, ni formulaire, ni cadre, ni gestionnaire d'événement ne survivent")
    void scriptsRetires() {
        String html = """
                <p onclick="voler()">Bonjour <b>Awa</b></p>
                <script>alert(1)</script>
                <iframe src="https://piege.example"></iframe>
                <form action="https://piege.example"><input name="mdp"></form>
                <a href="javascript:alert(1)">piège</a>
                <style>body{background:url(https://piege.example/x.png)}</style>
                """;
        String propre = NettoyageHtml.nettoyer(html, true).html();
        assertTrue(propre.contains("<b>Awa</b>"));
        for (String interdit : new String[]{"script", "onclick", "iframe", "form", "input", "javascript:", "style>",
                "piege.example"}) {
            assertFalse(propre.contains(interdit), interdit + " a survécu : " + propre);
        }
    }

    @Test
    @DisplayName("les images distantes sont retirées et comptées, sauf à la demande")
    void imagesDistantes() {
        String html = "<p>Lettre</p><img src=\"https://suivi.example/pixel.gif\" alt=\"\">"
                + "<img src=\"http://suivi.example/logo.png\" alt=\"Logo\">";
        NettoyageHtml.Resultat bloque = NettoyageHtml.nettoyer(html, false);
        assertEquals(2, bloque.imagesBloquees());
        assertFalse(bloque.html().contains("suivi.example"), bloque.html());
        assertTrue(bloque.html().contains("Lettre"));

        NettoyageHtml.Resultat autorise = NettoyageHtml.nettoyer(html, true);
        assertEquals(0, autorise.imagesBloquees());
        assertTrue(autorise.html().contains("https://suivi.example/pixel.gif"), autorise.html());
    }

    @Test
    @DisplayName("un style en ligne ne charge rien de distant ; les liens s'ouvrent sans référent")
    void stylesEtLiens() {
        String html = "<div style=\"color:red;background-image:url(https://suivi.example/x.png)\">"
                + "<a href=\"https://sodepa.cm\">site</a></div>";
        String propre = NettoyageHtml.nettoyer(html, false).html();
        assertFalse(propre.contains("suivi.example"), propre);
        assertTrue(propre.contains("color:red"), propre);
        assertTrue(propre.contains("href=\"https://sodepa.cm\""), propre);
        assertTrue(propre.contains("noreferrer"), propre);
    }

    @Test
    @DisplayName("une image intégrée reste ; un lien data: et une image SVG intégrée sont retirés")
    void donneesIntegrees() {
        String html = "<img src=\"data:image/png;base64,iVBORw0KGgo=\" alt=\"logo\">"
                + "<img src=\"data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=\" alt=\"svg\">"
                + "<a href=\"data:text/html;base64,PHNjcmlwdD4=\">piège</a>";
        NettoyageHtml.Resultat r = NettoyageHtml.nettoyer(html, false);
        assertTrue(r.html().contains("data:image/png;base64,iVBORw0KGgo"), r.html());
        assertEquals(0, r.imagesBloquees());
        assertFalse(r.html().contains("svg+xml"), r.html());
        assertFalse(r.html().contains("data:text"), r.html());
        assertTrue(r.html().contains("piège"), r.html());
    }

    @Test
    @DisplayName("le texte d'un HTML garde ses paragraphes, sans balise ni entité")
    void texte() {
        assertEquals("Bonjour Awa,\nÀ demain & merci.",
                NettoyageHtml.texte("<p>Bonjour&nbsp;<b>Awa</b>,</p><p>À demain &amp; merci.</p><style>p{}</style>"));
    }
}
