package com.sodepa.erp.workflow.application;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.workflow.infrastructure.entities.ValidationStepActionMode;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Ce qu'une étape demande au valideur qui approuve : un document, des champs du dossier, ou rien.
 * <p>
 * Une seule source pour l'écran (ce qu'il propose et exige) et pour le contrôle de la décision
 * (ce que le serveur accepte), afin que l'un ne promette pas ce que l'autre refuse.
 * <p>
 * Les champs proposés sont ceux listés sur le valideur de l'étape s'il y en a ; sinon, les champs
 * métier du dossier. Une entrée de la liste du valideur peut préciser le champ :
 * {@code {"montant": {"type": "NOMBRE", "libelle": "Montant accordé", "obligatoire": true}}}, ou seulement
 * son type : {@code {"dateEffet": "DATE"}}. Sans précision, le type se déduit de la valeur actuelle.
 */
public final class ChampsModifiables {

    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern DATE_HEURE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}.*");
    private static final Pattern NOMBRE_SAISI = Pattern.compile("-?\\d+([.,]\\d+)?");

    private ChampsModifiables() {
    }

    static boolean fichierPermis(ValidationStepActionMode mode) {
        return mode == ValidationStepActionMode.ADD_FILE
                || mode == ValidationStepActionMode.FILE_AND_ATTRIBUTE
                || mode == ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE;
    }

    static boolean champsPermis(ValidationStepActionMode mode) {
        return mode == ValidationStepActionMode.SET_ATTRIBUTE
                || mode == ValidationStepActionMode.FILE_AND_ATTRIBUTE
                || mode == ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE;
    }

    static boolean fichierObligatoire(ValidationStepActionMode mode) {
        return mode == ValidationStepActionMode.ADD_FILE || mode == ValidationStepActionMode.FILE_AND_ATTRIBUTE;
    }

    /** Au moins un champ doit être modifié pour approuver. */
    static boolean modificationObligatoire(ValidationStepActionMode mode) {
        return mode == ValidationStepActionMode.SET_ATTRIBUTE || mode == ValidationStepActionMode.FILE_AND_ATTRIBUTE;
    }

    /**
     * Champs proposés au valideur.
     *
     * @param mode           ce que l'étape attend du valideur
     * @param listeValideur  champs listés sur le valideur de l'étape (ignorés pour une révision)
     * @param revision       tâche de révision rendue à l'auteur : tous les champs métier lui sont ouverts
     * @param sansDonnees    dossier sans données métier modifiables (opération du catalogue)
     * @param donneesDossier données actuelles du dossier
     */
    static List<ChampModifiableResponse> decrire(ValidationStepActionMode mode, Map<String, Object> listeValideur,
                                                 boolean revision, boolean sansDonnees,
                                                 Map<String, Object> donneesDossier) {
        if (!champsPermis(mode)) {
            return List.of();
        }
        Map<String, Object> donnees = donneesDossier != null ? donneesDossier : Map.of();
        boolean listeExplicite = !revision && listeValideur != null && !listeValideur.isEmpty();
        List<ChampModifiableResponse> champs = new ArrayList<>();
        if (listeExplicite) {
            // Le circuit a désigné ces champs : s'il impose une modification, chacun est à renseigner.
            boolean obligatoireParDefaut = modificationObligatoire(mode);
            listeValideur.forEach((cle, precision) -> {
                if (proposable(cle, precision)) {
                    champs.add(decrireChamp(cle, precision, donnees.get(cle), obligatoireParDefaut));
                }
            });
        } else if (!sansDonnees) {
            donnees.forEach((cle, valeur) -> {
                if (WorkflowService.estChampMetier(cle) && estScalaire(valeur)) {
                    champs.add(decrireChamp(cle, null, valeur, false));
                }
            });
        }
        return List.copyOf(champs);
    }

    /**
     * Champ que la liste du valideur peut proposer : un champ métier, ou un champ qui désigne une
     * entité ({@code ligneBudgetaireId}, {@code uniteOrganisationnelleId}…) que le circuit déclare
     * comme {@code REFERENCE} avec son type : il se choisit alors dans une liste et son existence est
     * contrôlée, ce n'est plus un identifiant brut.
     *
     * @param precision précision du champ dans la liste du valideur ({@code {"type": "REFERENCE", "reference": …}})
     */
    public static boolean proposable(String cle, Object precision) {
        if (WorkflowService.estChampMetier(cle)) {
            return true;
        }
        return cle != null && !cle.isBlank() && !cle.startsWith("_")
                && precision instanceof Map<?, ?> p
                && typeNomme(p.get("type")) == TypeChamp.REFERENCE
                && p.get("reference") instanceof String r && !r.isBlank();
    }

    /**
     * Contrôle les champs saisis à l'approbation : chaque champ obligatoire est renseigné, chaque valeur
     * a la nature attendue. Les champs hors liste sont refusés ailleurs (champ non modifiable).
     */
    public static void exigerConformes(List<ChampModifiableResponse> champs, Map<String, Object> saisis) {
        Map<String, Object> valeurs = saisis != null ? saisis : Map.of();
        List<String> manquants = champs.stream()
                .filter(ChampModifiableResponse::obligatoire)
                .filter(c -> estVide(valeurs.get(c.cle())))
                .map(ChampModifiableResponse::libelle)
                .toList();
        if (!manquants.isEmpty()) {
            throw new RequeteInvalideException("CHAMP_OBLIGATOIRE",
                    "Renseignez avant d'approuver : " + String.join(", ", manquants) + ".");
        }
        List<String> nonConformes = champs.stream()
                .filter(c -> valeurs.containsKey(c.cle()) && !estVide(valeurs.get(c.cle())))
                .filter(c -> !estConforme(c, valeurs.get(c.cle())))
                .map(c -> c.libelle() + " (" + attendu(c.type()) + ")")
                .toList();
        if (!nonConformes.isEmpty()) {
            throw new RequeteInvalideException("CHAMP_TYPE_INVALIDE",
                    "Valeur non conforme pour : " + String.join(", ", nonConformes) + ".");
        }
    }

    // ─── Description d'un champ ──────────────────────────────────────────────

    private static ChampModifiableResponse decrireChamp(String cle, Object precision, Object valeur,
                                                        boolean obligatoireParDefaut) {
        TypeChamp type = null;
        String libelle = null;
        boolean obligatoire = obligatoireParDefaut;
        List<String> valeursPossibles = List.of();
        String reference = null;
        if (precision instanceof Map<?, ?> p) {
            type = typeNomme(p.get("type"));
            libelle = p.get("libelle") instanceof String s && !s.isBlank() ? s.trim() : null;
            if (p.get("obligatoire") instanceof Boolean b) {
                obligatoire = b;
            }
            if (p.get("valeursPossibles") instanceof List<?> l) {
                valeursPossibles = l.stream().filter(java.util.Objects::nonNull).map(Object::toString).toList();
            }
            reference = p.get("reference") instanceof String r && !r.isBlank() ? r.trim() : null;
        } else {
            type = typeNomme(precision);
        }
        return new ChampModifiableResponse(cle, libelle != null ? libelle : libelle(cle),
                type != null ? type : typeDeduit(cle, valeur), estScalaire(valeur) ? valeur : null, obligatoire,
                valeursPossibles, reference, false, null);
    }

    private static TypeChamp typeNomme(Object nom) {
        if (!(nom instanceof String s) || s.isBlank()) {
            return null;
        }
        try {
            return TypeChamp.valueOf(s.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException inconnu) {
            return null;
        }
    }

    /** Nature déduite de la valeur actuelle, à défaut du nom du champ. */
    static TypeChamp typeDeduit(String cle, Object valeur) {
        if (valeur instanceof Boolean) {
            return TypeChamp.BOOLEEN;
        }
        if (valeur instanceof Number) {
            return TypeChamp.NOMBRE;
        }
        if (valeur instanceof String s && !s.isBlank()) {
            if (DATE.matcher(s).matches()) {
                return TypeChamp.DATE;
            }
            if (DATE_HEURE.matcher(s).matches()) {
                return TypeChamp.DATE_HEURE;
            }
            return TypeChamp.TEXTE;
        }
        String k = cle.toLowerCase(Locale.ROOT);
        if (k.startsWith("date")) {
            return TypeChamp.DATE;
        }
        if (k.contains("montant") || k.contains("quantite") || k.contains("nombre") || k.contains("taux")
                || k.contains("prix") || k.contains("salaire") || k.contains("budget")) {
            return TypeChamp.NOMBRE;
        }
        if (cle.matches("(est|is|a)[A-Z].*")) {
            return TypeChamp.BOOLEEN;
        }
        return TypeChamp.TEXTE;
    }

    /**
     * {@code compteImmoCode} ou {@code compte_immo_code} → « Compte immo code » ; les accents que le nom
     * Java ne porte pas sont rétablis ({@link MotsAccentues}) : {@code dateEcheance} → « Date échéance ».
     */
    public static String libelle(String cle) {
        String mots = MotsAccentues.accentuer(cle.replace('_', ' ')
                .replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                // « enfantsACharge » → « enfants A Charge »
                .replaceAll("([A-Z])([A-Z][a-z])", "$1 $2")
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.FRENCH)
                // Préfixe des booléens Java : « isAuxiliaire » → « Auxiliaire ».
                .replaceFirst("^is (?=\\S)", ""));
        return mots.isEmpty() ? cle : Character.toUpperCase(mots.charAt(0)) + mots.substring(1);
    }

    // ─── Contrôle des valeurs ────────────────────────────────────────────────

    private static boolean estScalaire(Object valeur) {
        return valeur == null || valeur instanceof String || valeur instanceof Number || valeur instanceof Boolean;
    }

    public static boolean estVide(Object valeur) {
        return valeur == null || (valeur instanceof String s && s.isBlank());
    }

    /** La valeur a la nature du champ ; une liste n'admet que ses valeurs possibles. */
    public static boolean estConforme(ChampModifiableResponse champ, Object valeur) {
        if (champ.type() == TypeChamp.LISTE) {
            return valeur != null && champ.valeursPossibles().contains(valeur.toString());
        }
        return estConforme(champ.type(), valeur);
    }

    static boolean estConforme(TypeChamp type, Object valeur) {
        return switch (type) {
            case LISTE, REFERENCE -> valeur instanceof String || valeur instanceof Number;
            case FICHIER -> true;
            case TEXTE -> estScalaire(valeur);
            case NOMBRE -> valeur instanceof Number
                    || (valeur instanceof String s && NOMBRE_SAISI.matcher(s.trim()).matches() && nombre(s) != null);
            case BOOLEEN -> valeur instanceof Boolean
                    || (valeur instanceof String s && (s.equalsIgnoreCase("true") || s.equalsIgnoreCase("false")));
            case DATE -> valeur instanceof String s && date(s.trim());
            case DATE_HEURE -> valeur instanceof String s && dateHeure(s.trim());
        };
    }

    private static BigDecimal nombre(String s) {
        try {
            return new BigDecimal(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean date(String s) {
        try {
            LocalDate.parse(s);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static boolean dateHeure(String s) {
        try {
            OffsetDateTime.parse(s);
            return true;
        } catch (DateTimeParseException e) {
            try {
                LocalDateTime.parse(s);
                return true;
            } catch (DateTimeParseException e2) {
                return false;
            }
        }
    }

    private static String attendu(TypeChamp type) {
        return switch (type) {
            case TEXTE -> "texte attendu";
            case NOMBRE -> "nombre attendu";
            case BOOLEEN -> "oui ou non attendu";
            case DATE -> "date attendue";
            case DATE_HEURE -> "date et heure attendues";
            case LISTE -> "une des valeurs proposées attendue";
            case REFERENCE -> "élément de la liste attendu";
            case FICHIER -> "fichier attendu";
        };
    }
}
