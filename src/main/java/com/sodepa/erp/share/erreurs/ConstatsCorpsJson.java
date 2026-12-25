package com.sodepa.erp.share.erreurs;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Champ fautif d'un corps JSON que Jackson n'a pas pu lire, sous la forme
 * d'un constat de refus ({@code champ, code, message, bloquant, ressemblances}),
 * la même que celle des refus de création ({@code details.constats}).
 *
 * <p>Seules les erreurs qui désignent un champ en donnent un : valeur absente
 * ou nulle là où un oui/non ou un nombre est attendu ({@code CHAMP_OBLIGATOIRE}),
 * valeur d'un autre type ou mal formée ({@code CHAMP_TYPE_INVALIDE}). Le
 * chemin suit le JSON : {@code lignes[0].montant}. Jackson 3 (lecture des
 * requêtes par Spring) et Jackson 2 sont reconnus.</p>
 */
final class ConstatsCorpsJson {

    static final String CHAMP_OBLIGATOIRE = "CHAMP_OBLIGATOIRE";
    static final String CHAMP_TYPE_INVALIDE = "CHAMP_TYPE_INVALIDE";

    private static final int PROFONDEUR_MAX = 10;
    private static final int VALEURS_LISTEES_MAX = 20;

    private ConstatsCorpsJson() {
    }

    /** Le constat du champ fautif, si l'erreur de lecture en désigne un. */
    static Optional<Map<String, Object>> constat(Throwable erreur) {
        Throwable t = erreur;
        for (int i = 0; t != null && i < PROFONDEUR_MAX; i++, t = t.getCause()) {
            Throwable cause = t;
            Optional<Lecture> lecture = jackson3(cause).or(() -> jackson2(cause));
            if (lecture.isPresent()) {
                return lecture.filter(l -> !l.chemin().isEmpty()).map(ConstatsCorpsJson::enConstat);
            }
        }
        return Optional.empty();
    }

    /** Ce que dit l'erreur de Jackson : chemin du champ, type attendu, valeur manquante ou non. */
    private record Lecture(String chemin, Class<?> attendu, boolean manquante) {
    }

    private static Optional<Lecture> jackson3(Throwable t) {
        if (!(t instanceof tools.jackson.databind.exc.MismatchedInputException e)) {
            return Optional.empty();
        }
        StringBuilder chemin = new StringBuilder();
        for (tools.jackson.core.JacksonException.Reference r : e.getPath()) {
            ajouter(chemin, r.getPropertyName(), r.getIndex());
        }
        boolean manquante = !(e instanceof tools.jackson.databind.exc.InvalidFormatException)
                && (e instanceof tools.jackson.databind.exc.InvalidNullException || valeurManquante(e.getOriginalMessage()));
        return Optional.of(new Lecture(chemin.toString(), e.getTargetType(), manquante));
    }

    private static Optional<Lecture> jackson2(Throwable t) {
        if (!(t instanceof com.fasterxml.jackson.databind.exc.MismatchedInputException e)) {
            return Optional.empty();
        }
        StringBuilder chemin = new StringBuilder();
        for (com.fasterxml.jackson.databind.JsonMappingException.Reference r : e.getPath()) {
            ajouter(chemin, r.getFieldName(), r.getIndex());
        }
        boolean manquante = !(e instanceof com.fasterxml.jackson.databind.exc.InvalidFormatException)
                && (e instanceof com.fasterxml.jackson.databind.exc.InvalidNullException
                || valeurManquante(e.getOriginalMessage()));
        return Optional.of(new Lecture(chemin.toString(), e.getTargetType(), manquante));
    }

    /** Propriété : {@code .nom} ; élément d'une liste : {@code [i]}. */
    private static void ajouter(StringBuilder chemin, String propriete, int index) {
        if (propriete != null) {
            if (!chemin.isEmpty()) {
                chemin.append('.');
            }
            chemin.append(propriete);
        } else if (index >= 0) {
            chemin.append('[').append(index).append(']');
        }
    }

    /** « Cannot map `null` into type `boolean` », « Missing required creator property 'x' ». */
    private static boolean valeurManquante(String message) {
        return message != null && (message.contains("`null`") || message.startsWith("Missing required creator property"));
    }

    private static Map<String, Object> enConstat(Lecture l) {
        String attendu = attendu(l.attendu());
        String message = l.manquante()
                ? "Le champ « " + l.chemin() + " » est obligatoire" + (attendu != null ? " (" + attendu + ")." : ".")
                : "Valeur non conforme pour « " + l.chemin() + " »" + (attendu != null ? " : " + attendu + "." : ".");
        Map<String, Object> constat = new LinkedHashMap<>();
        constat.put("champ", l.chemin());
        constat.put("code", l.manquante() ? CHAMP_OBLIGATOIRE : CHAMP_TYPE_INVALIDE);
        constat.put("message", message);
        constat.put("bloquant", true);
        constat.put("ressemblances", List.of());
        return constat;
    }

    /** Nature de la valeur attendue, en français ; {@code null} si elle ne se dit pas simplement. */
    static String attendu(Class<?> t) {
        if (t == null) {
            return null;
        }
        if (t == boolean.class || t == Boolean.class) {
            return "oui ou non attendu, true ou false";
        }
        if (t.isPrimitive() && t != char.class || Number.class.isAssignableFrom(t)) {
            return "nombre attendu";
        }
        if (t == LocalDate.class) {
            return "date attendue (AAAA-MM-JJ)";
        }
        if (t == LocalDateTime.class || t == OffsetDateTime.class || t == ZonedDateTime.class || t == Instant.class) {
            return "date et heure attendues (AAAA-MM-JJTHH:MM)";
        }
        if (t == LocalTime.class) {
            return "heure attendue (HH:MM)";
        }
        if (t == UUID.class) {
            return "identifiant attendu";
        }
        if (t.isEnum()) {
            Object[] valeurs = t.getEnumConstants();
            String liste = Arrays.stream(valeurs).limit(VALEURS_LISTEES_MAX)
                    .map(v -> ((Enum<?>) v).name()).collect(Collectors.joining(", "));
            return "une de ces valeurs attendue : " + liste + (valeurs.length > VALEURS_LISTEES_MAX ? "…" : "");
        }
        if (t == String.class || t == char.class || t == Character.class) {
            return "texte attendu";
        }
        if (t.isArray() || Collection.class.isAssignableFrom(t)) {
            return "liste attendue";
        }
        return null;
    }
}
