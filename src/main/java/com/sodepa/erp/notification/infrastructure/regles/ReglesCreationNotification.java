package com.sodepa.erp.notification.infrastructure.regles;

import com.sodepa.erp.notification.application.template.SafeHtmlTemplateEngine;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.notification.presentation.dto.UpsertNotificationRuleRequest;
import com.sodepa.erp.notification.presentation.dto.UpsertNotificationTemplateRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Locale;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;
import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Règles et modèles de notification, sous circuit. Leurs routes créent ou
 * mettent à jour (« upsert ») : seule la création porte une clé de doublon.
 * Quand la fiche existe déjà, l'enregistrement la modifie et aucune clé
 * n'est posée.
 *
 * <ul>
 *   <li>Règle : événement × canal, unique en base, doublon certain (deux
 *   demandes de création de la même règle ne peuvent pas attendre ensemble).</li>
 *   <li>Modèle : événement × langue, unique en base, doublon certain. Son
 *   code se saisit : c'est l'identifiant technique que l'enregistrement
 *   suivant reprend pour le modifier.</li>
 * </ul>
 */
@Configuration
public class ReglesCreationNotification {

    public static final String REGLE = "REGLE_NOTIFICATION";
    public static final String MODELE = "MODELE_NOTIFICATION";

    private final JdbcTemplate jdbc;
    private final SafeHtmlTemplateEngine moteur;

    public ReglesCreationNotification(JdbcTemplate jdbc, SafeHtmlTemplateEngine moteur) {
        this.jdbc = jdbc;
        this.moteur = moteur;
    }

    @Bean
    public RegleSimple<UpsertNotificationRuleRequest> regleCreationRegleNotification() {
        return new RegleSimple<>(REGLE, UpsertNotificationRuleRequest.class,
                (f, c) -> {
                    if (vide(f.typeEvenement())) {
                        c.refuser("typeEvenement", "CHAMP_OBLIGATOIRE", "Le type d'événement est obligatoire.");
                    }
                    if (f.canal() == null) {
                        c.refuser("canal", "CHAMP_OBLIGATOIRE", "Le canal est obligatoire.");
                    } else if (f.canal() == CanalNotification.EMAIL_ET_SMS) {
                        c.refuser("canal", "CANAL_COMPOSITE", "Le canal composite EMAIL_ET_SMS ne se configure pas en règle unitaire.");
                    }
                    if (f.critique() && !f.actif()) {
                        c.refuser("actif", "REGLE_CRITIQUE_INACTIVE", "Une règle marquée critique doit rester active.");
                    }
                    if (f.fallbackCanal() != null && f.fallbackCanal() == f.canal()) {
                        c.refuser("fallbackCanal", "CANAL_DE_SECOURS_IDENTIQUE", "Le canal de secours doit différer du canal de la règle.");
                    }
                },
                f -> vide(f.typeEvenement()) || f.canal() == null || regleExiste(f) ? null
                        : CleDoublon.certaine("typeEvenement", "règle de cet événement sur ce canal",
                        CleMetier.de(evenement(f.typeEvenement()), f.canal().name())),
                parCle(jdbc, "sys_notification_rules", "type_evenement || ' / ' || canal",
                        colonnes("type_evenement", "canal")));
    }

    @Bean
    public RegleSimple<UpsertNotificationTemplateRequest> regleCreationModeleNotification() {
        return new RegleSimple<>(MODELE, UpsertNotificationTemplateRequest.class,
                (f, c) -> {
                    if (vide(f.code())) {
                        c.refuser("code", "CHAMP_OBLIGATOIRE", "Le code du modèle est obligatoire.");
                    }
                    if (vide(f.typeEvenement())) {
                        c.refuser("typeEvenement", "CHAMP_OBLIGATOIRE", "Le type d'événement est obligatoire.");
                    }
                    if (vide(f.sujetTemplate())) {
                        c.refuser("sujetTemplate", "CHAMP_OBLIGATOIRE", "Le sujet est obligatoire.");
                    }
                    if (vide(f.bodyTextTemplate())) {
                        c.refuser("bodyTextTemplate", "CHAMP_OBLIGATOIRE", "Le corps texte est obligatoire.");
                    }
                    if (!c.refuse("sujetTemplate") && !c.refuse("bodyTextTemplate")) {
                        try {
                            moteur.validateTemplate(f.sujetTemplate(), f.bodyTextTemplate(), f.bodyHtmlTemplate(),
                                    f.allowedPlaceholders());
                        } catch (RuntimeException e) {
                            c.refuser("bodyTextTemplate", "MODELE_INVALIDE", e.getMessage());
                        }
                    }
                },
                f -> vide(f.code()) || vide(f.typeEvenement()) || modeleExiste(f) ? null
                        : CleDoublon.certaine("typeEvenement", "modèle de cet événement dans cette langue",
                        CleMetier.de(evenement(f.typeEvenement()), langue(f.langue()))),
                parCle(jdbc, "sys_notification_templates", "code || ' — ' || type_evenement || ' / ' || langue",
                        colonnes("type_evenement", "langue")));
    }

    private boolean regleExiste(UpsertNotificationRuleRequest f) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM sys_notification_rules WHERE type_evenement = ? AND canal = ?)",
                Boolean.class, evenement(f.typeEvenement()), f.canal().name()));
    }

    /** Même recherche que l'enregistrement : par code, puis par événement × langue. */
    private boolean modeleExiste(UpsertNotificationTemplateRequest f) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM sys_notification_templates WHERE code = ? OR (type_evenement = ? AND langue = ?))",
                Boolean.class, f.code().trim().toUpperCase(Locale.ROOT), evenement(f.typeEvenement()), langue(f.langue())));
    }

    private static String evenement(String typeEvenement) {
        return typeEvenement.trim().toUpperCase(Locale.ROOT);
    }

    private static String langue(String langue) {
        return langue != null && !langue.isBlank() ? langue.trim().toLowerCase(Locale.ROOT) : "fr";
    }
}
