package com.sodepa.erp.messagerie.application;

import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import org.owasp.html.Sanitizers;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Nettoie le HTML d'un mail reçu avant de l'afficher dans l'ERP.
 *
 * <p>Ne survivent que la mise en forme, les tableaux, les liens et les images :
 * ni script, ni formulaire, ni cadre, ni feuille de style. Les styles en ligne
 * sont filtrés propriété par propriété, sans {@code url()}, pour qu'aucun
 * contenu distant ne se charge par ce biais.</p>
 *
 * <p>Les images distantes trahissent l'ouverture du mail à son expéditeur :
 * elles sont retirées tant que la personne ne les demande pas, et leur nombre
 * est rendu pour le lui proposer.</p>
 */
public final class NettoyageHtml {

    private static final Pattern DISTANTE = Pattern.compile("^\\s*(https?:)?//", Pattern.CASE_INSENSITIVE);
    /** Image intégrée au mail ({@code cid:}), déjà convertie par le serveur : rien ne se charge. */
    private static final Pattern INTEGREE = Pattern.compile(
            "^data:image/(png|jpe?g|gif|webp|bmp);base64,[A-Za-z0-9+/=\\s]+$", Pattern.CASE_INSENSITIVE);

    private static final PolicyFactory SOCLE = Sanitizers.FORMATTING
            .and(Sanitizers.BLOCKS)
            .and(Sanitizers.STYLES)
            .and(Sanitizers.TABLES)
            .and(new HtmlPolicyBuilder()
                    // Liens : sans référent ni accès à la page qui les ouvre.
                    .allowElements("a")
                    // Jamais de data: dans un lien, seules les images intégrées en ont besoin.
                    .allowAttributes("href").matching((element, attribut, valeur) ->
                            valeur.strip().regionMatches(true, 0, "data:", 0, 5) ? null : valeur).onElements("a")
                    .requireRelsOnLinks("noopener", "noreferrer", "nofollow")
                    .allowElements("span", "div", "font", "center", "hr", "br", "pre", "code", "small", "big",
                            "sub", "sup", "u", "s", "strike", "blockquote", "caption", "col", "colgroup")
                    .allowAttributes("color", "face", "size").onElements("font")
                    .allowAttributes("align", "valign", "bgcolor", "width", "height", "border", "cellpadding",
                            "cellspacing", "colspan", "rowspan", "dir")
                    .onElements("table", "thead", "tbody", "tfoot", "tr", "td", "th", "p", "div", "span", "img",
                            "col", "colgroup", "caption", "center", "hr", "blockquote")
                    .allowAttributes("title").globally()
                    .allowStandardUrlProtocols()
                    .toFactory());

    private NettoyageHtml() {
    }

    /** HTML nettoyé, et nombre d'images distantes retirées. */
    public record Resultat(String html, int imagesBloquees) {
    }

    public static Resultat nettoyer(String html, boolean imagesDistantes) {
        if (html == null || html.isBlank()) {
            return new Resultat("", 0);
        }
        AtomicInteger bloquees = new AtomicInteger();
        PolicyFactory images = new HtmlPolicyBuilder()
                .allowElements((nom, attributs) -> {
                    int i = attributs.indexOf("src");
                    if (i >= 0 && !imagesDistantes && DISTANTE.matcher(attributs.get(i + 1)).find()) {
                        bloquees.incrementAndGet();
                        return null;
                    }
                    return nom;
                }, "img")
                .allowAttributes("src").matching((element, attribut, valeur) ->
                        DISTANTE.matcher(valeur).find() || INTEGREE.matcher(valeur.strip()).matches()
                                ? valeur.strip() : null).onElements("img")
                .allowAttributes("alt", "width", "height").onElements("img")
                .allowStandardUrlProtocols()
                .allowUrlProtocols("data")
                .toFactory();
        String propre = SOCLE.and(images).sanitize(html);
        return new Resultat(propre, bloquees.get());
    }

    /** Texte brut d'un HTML, pour un aperçu ou une réponse citée. */
    public static String texte(String html) {
        if (html == null) {
            return "";
        }
        String sansBalises = html
                .replaceAll("(?is)<(script|style|head)[^>]*>.*?</\\1>", " ")
                .replaceAll("(?i)<br\\s*/?>|</p>|</div>|</tr>|</h[1-6]>|</li>", "\n")
                .replaceAll("(?i)</t[dh]>", " ")
                .replaceAll("<[^>]+>", "");
        return decoderEntites(sansBalises)
                .replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll(" *\\n *", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .strip();
    }

    /** Les entités courantes ; {@code &amp;} en dernier pour ne rien décoder deux fois. */
    private static String decoderEntites(String texte) {
        return texte.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&");
    }
}
