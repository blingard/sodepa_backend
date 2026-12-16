package com.sodepa.erp.discussions.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Le serveur vidéo LiveKit. Sans adresse, clé ou secret, les appels sont indisponibles et le reste fonctionne. */
@Component
@ConfigurationProperties(prefix = "sodepa.visio")
@Getter
@Setter
public class VisioProperties {

    /** Adresse du serveur vidéo vue de l'ERP, en http(s). */
    private String url;

    /** Adresse du serveur vidéo vue des navigateurs, en ws(s). */
    private String urlPublique;

    private String cleApi;

    /** Secret partagé avec le serveur vidéo : il signe les entrées en appel. Au moins 32 caractères. */
    private String secret;

    public boolean configuree() {
        return rempli(url) && rempli(urlPublique) && rempli(cleApi) && rempli(secret);
    }

    private static boolean rempli(String valeur) {
        return valeur != null && !valeur.isBlank();
    }
}
