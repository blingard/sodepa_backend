package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.workflow.application.ChampsModifiables;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Décrit, par réflexion, les champs qu'un valideur peut renseigner : ceux du
 * formulaire de création d'un type, ou ceux de l'entité JPA d'un circuit.
 *
 * <p>Seuls les champs simples sont proposés : textes, nombres, dates, oui/non,
 * listes fixes (énumérations), entités désignées et fichiers. Les listes et
 * les objets imbriqués ne le sont pas.</p>
 */
public final class DescripteurChamps {

    /** Champs techniques d'une entité : jamais proposés à la modification. */
    private static final Set<String> TECHNIQUES = Set.of(
            "id", "version", "statut", "status", "etat", "actif", "active", "enabled", "supprime", "deleted",
            "createdat", "createdby", "updatedat", "updatedby", "modifiedat", "modifiedby", "lastmodifiedat",
            "lastmodifiedby", "datecreation", "datemodification", "datemaj", "datemiseajour", "creepar",
            "modifiepar", "creeparid", "modifieparid", "creele", "modifiele", "validepar", "validele",
            "demandecreationid", "demandeapprobationid", "datesaisie", "optimisticversion",
            "numerochrono", "referenceinterne", "materializedpath",
            "workflowinstanceid", "makercheckerrequestid", "makerid", "checkerid", "requestid", "tenantid");

    private DescripteurChamps() {
    }

    // ─── Formulaire de création ──────────────────────────────────────────────

    /**
     * Champs d'un formulaire de création, dans l'ordre de leur déclaration.
     *
     * @param references champs qui désignent une autre entité
     * @param ignores    champs à ne pas proposer
     */
    public static List<ChampModifiableResponse> pourFormulaire(Class<?> formulaire,
                                                               Map<String, ReferenceCible> references,
                                                               Set<String> ignores) {
        return pourFormulaire(formulaire, references, ignores, null);
    }

    /**
     * Champs d'un formulaire de création, en excluant les champs ignorés,
     * les champs techniques et ceux marqués auto-générés / non modifiables
     * sur le formulaire ou sur l'entité JPA correspondante.
     */
    public static List<ChampModifiableResponse> pourFormulaire(Class<?> formulaire,
                                                               Map<String, ReferenceCible> references,
                                                               Set<String> ignores,
                                                               Class<?> entiteJpa) {
        List<ChampModifiableResponse> champs = new ArrayList<>();
        for (Field f : champsDeclares(formulaire)) {
            if (ignores.contains(f.getName()) || !formulaireModifiable(f, entiteJpa)) {
                continue;
            }
            ReferenceCible reference = references.containsKey(f.getName())
                    ? references.get(f.getName()) : referenceAnnotee(f);
            Optional<ChampModifiableResponse> champ = reference != null
                    ? Optional.of(new ChampModifiableResponse(f.getName(), libelleReference(f),
                            TypeChamp.REFERENCE, null, obligatoire(f), List.of(), reference.type(), false, null))
                    : decrire(f, obligatoire(f), longueurMax(f));
            champ.ifPresent(champs::add);
        }
        return List.copyOf(champs);
    }

    private static boolean formulaireModifiable(Field f, Class<?> entiteJpa) {
        if (f.isAnnotationPresent(NonModifiableParCircuit.class) || f.isAnnotationPresent(Id.class)
                || f.isAnnotationPresent(EmbeddedId.class) || f.isAnnotationPresent(GeneratedValue.class)
                || f.isAnnotationPresent(Version.class) || TECHNIQUES.contains(f.getName().toLowerCase(Locale.ROOT))) {
            return false;
        }
        if (entiteJpa != null) {
            for (Field champEntite : champsAvecHeritage(entiteJpa)) {
                if (!champEntite.getName().equals(f.getName())) {
                    continue;
                }
                if (champEntite.isAnnotationPresent(NonModifiableParCircuit.class)
                        || champEntite.isAnnotationPresent(Id.class)
                        || champEntite.isAnnotationPresent(EmbeddedId.class)
                        || champEntite.isAnnotationPresent(GeneratedValue.class)
                        || champEntite.isAnnotationPresent(Version.class)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Annotations de présence du formulaire. */
    private static boolean obligatoire(Field f) {
        return f.isAnnotationPresent(NotNull.class) || f.isAnnotationPresent(NotBlank.class)
                || f.isAnnotationPresent(NotEmpty.class);
    }

    private static Integer longueurMax(Field f) {
        Size size = f.getAnnotation(Size.class);
        return size != null && size.max() < Integer.MAX_VALUE ? size.max() : null;
    }

    // ─── Entité JPA ──────────────────────────────────────────────────────────

    /**
     * Champs métier modifiables d'une entité JPA : hors identifiant, version,
     * audit, statut, champs du moteur, collections, objets imbriqués et champs
     * marqués {@link NonModifiableParCircuit}.
     *
     * @param typeDeClasse      type du catalogue d'une classe JPA visée par une relation, s'il en a une liste
     * @param referencesConnues champs simples qui désignent une entité (repris du créateur du type)
     */
    public static List<ChampModifiableResponse> pourEntite(Class<?> entite,
                                                           Function<Class<?>, Optional<String>> typeDeClasse,
                                                           Map<String, ReferenceCible> referencesConnues) {
        List<ChampModifiableResponse> champs = new ArrayList<>();
        for (Field f : champsAvecHeritage(entite)) {
            if (!modifiable(f)) {
                continue;
            }
            if (f.isAnnotationPresent(ManyToOne.class) || f.isAnnotationPresent(OneToOne.class)) {
                typeDeClasse.apply(f.getType()).ifPresent(type -> champs.add(new ChampModifiableResponse(
                        f.getName(), libelleReference(f), TypeChamp.REFERENCE, null, false,
                        List.of(), type, false, null)));
                continue;
            }
            ReferenceCible reference = referencesConnues.containsKey(f.getName())
                    ? referencesConnues.get(f.getName()) : referenceAnnotee(f);
            if (reference != null) {
                champs.add(new ChampModifiableResponse(f.getName(), libelleReference(f),
                        TypeChamp.REFERENCE, null, false, List.of(), reference.type(), false, null));
                continue;
            }
            Column colonne = f.getAnnotation(Column.class);
            Integer longueur = colonne != null && f.getType() == String.class && colonne.length() != 255
                    && colonne.columnDefinition().isBlank() ? colonne.length() : null;
            decrire(f, false, longueur).filter(c -> c.type() != TypeChamp.FICHIER).ifPresent(champs::add);
        }
        return List.copyOf(champs);
    }

    /**
     * Champs simples d'une entité ou d'un formulaire marqués {@link ReferenceCircuit} :
     * ceux qui désignent une entité sans qu'un créateur les déclare.
     */
    public static Map<String, ReferenceCible> referencesAnnotees(Class<?> classe) {
        Map<String, ReferenceCible> references = new java.util.LinkedHashMap<>();
        List<Field> champs = classe.isRecord() ? champsDeclares(classe) : champsAvecHeritage(classe);
        for (Field f : champs) {
            ReferenceCible reference = referenceAnnotee(f);
            if (reference != null) {
                references.put(f.getName(), reference);
            }
        }
        return references;
    }

    private static ReferenceCible referenceAnnotee(Field f) {
        ReferenceCircuit annotation = f.getAnnotation(ReferenceCircuit.class);
        return annotation != null ? new ReferenceCible(annotation.value(), annotation.cle()) : null;
    }

    /** Le champ JPA de ce nom, s'il est modifiable par un circuit. */
    public static Optional<Field> champModifiable(Class<?> entite, String nom) {
        return champsAvecHeritage(entite).stream()
                .filter(f -> f.getName().equals(nom))
                .filter(DescripteurChamps::modifiable)
                .findFirst();
    }

    private static boolean modifiable(Field f) {
        if (f.isAnnotationPresent(Id.class) || f.isAnnotationPresent(EmbeddedId.class)
                || f.isAnnotationPresent(Version.class) || f.isAnnotationPresent(Transient.class)
                || f.isAnnotationPresent(OneToMany.class) || f.isAnnotationPresent(ManyToMany.class)
                || f.isAnnotationPresent(ElementCollection.class) || f.isAnnotationPresent(Embedded.class)
                || f.isAnnotationPresent(NonModifiableParCircuit.class)) {
            return false;
        }
        Column colonne = f.getAnnotation(Column.class);
        if (colonne != null && (!colonne.updatable() || !colonne.insertable())) {
            return false;
        }
        JoinColumn jointure = f.getAnnotation(JoinColumn.class);
        if (jointure != null && (!jointure.updatable() || !jointure.insertable())) {
            return false;
        }
        return !TECHNIQUES.contains(f.getName().toLowerCase(Locale.ROOT));
    }

    // ─── Commun ──────────────────────────────────────────────────────────────

    /** Libellé d'un champ qui désigne une entité : celui de {@link LibelleChamp}, sinon tiré de son nom. */
    private static String libelleReference(Field f) {
        LibelleChamp explicite = f.getAnnotation(LibelleChamp.class);
        return explicite != null ? explicite.value() : libelleReference(f.getName());
    }

    /** Libellé d'un champ simple : celui de {@link LibelleChamp}, sinon tiré de son nom. */
    static String libelle(Field f) {
        LibelleChamp explicite = f.getAnnotation(LibelleChamp.class);
        return explicite != null ? explicite.value() : ChampsModifiables.libelle(f.getName());
    }

    /** Libellé d'un champ qui désigne une entité, sans son suffixe technique : « compteComptableCode » → « Compte comptable ». */
    static String libelleReference(String nom) {
        String racine = nom.replaceFirst("(Id|Code|Uuid)$", "");
        return ChampsModifiables.libelle(racine.isEmpty() ? nom : racine);
    }


    /** Nature d'un champ simple ; vide pour une liste ou un objet imbriqué. */
    private static Optional<ChampModifiableResponse> decrire(Field f, boolean obligatoire, Integer longueurMax) {
        Class<?> t = f.getType();
        String libelle = libelle(f);
        if (t.isEnum()) {
            List<String> valeurs = Arrays.stream(t.getEnumConstants()).map(c -> ((Enum<?>) c).name()).toList();
            return Optional.of(new ChampModifiableResponse(f.getName(), libelle, TypeChamp.LISTE, null, obligatoire,
                    valeurs, null, false, null));
        }
        TypeChamp type = typeSimple(t);
        if (type == null) {
            return Optional.empty();
        }
        return Optional.of(new ChampModifiableResponse(f.getName(), libelle, type, null, obligatoire, List.of(),
                null, false, type == TypeChamp.TEXTE ? longueurMax : null));
    }

    static TypeChamp typeSimple(Class<?> t) {
        if (t == String.class || t == UUID.class || t == Character.class || t == char.class) {
            return TypeChamp.TEXTE;
        }
        if (t == Boolean.class || t == boolean.class) {
            return TypeChamp.BOOLEEN;
        }
        if (Number.class.isAssignableFrom(t) || t == int.class || t == long.class || t == double.class
                || t == float.class || t == short.class || t == BigDecimal.class || t == BigInteger.class) {
            return TypeChamp.NOMBRE;
        }
        if (t == LocalDate.class) {
            return TypeChamp.DATE;
        }
        if (t == LocalDateTime.class || t == Instant.class || t == OffsetDateTime.class || t == ZonedDateTime.class) {
            return TypeChamp.DATE_HEURE;
        }
        if (MultipartFile.class.isAssignableFrom(t)) {
            return TypeChamp.FICHIER;
        }
        if (Collection.class.isAssignableFrom(t) || Map.class.isAssignableFrom(t) || t.isArray()) {
            return null;
        }
        return null;
    }

    /** Champs d'instance d'une classe ou d'un record, dans l'ordre de déclaration. */
    private static List<Field> champsDeclares(Class<?> classe) {
        if (classe.isRecord()) {
            return Arrays.stream(classe.getRecordComponents())
                    .map(rc -> {
                        try {
                            return classe.getDeclaredField(rc.getName());
                        } catch (NoSuchFieldException e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .toList();
        }
        return Arrays.stream(classe.getDeclaredFields())
                .filter(f -> !Modifier.isStatic(f.getModifiers()) && !f.isSynthetic())
                .toList();
    }

    /** Champs d'une entité et de ses classes mères, des mères vers l'entité. */
    private static List<Field> champsAvecHeritage(Class<?> classe) {
        List<Class<?>> lignee = new ArrayList<>();
        for (Class<?> c = classe; c != null && c != Object.class; c = c.getSuperclass()) {
            lignee.addFirst(c);
        }
        List<Field> champs = new ArrayList<>();
        for (Class<?> c : lignee) {
            Arrays.stream(c.getDeclaredFields())
                    .filter(f -> !Modifier.isStatic(f.getModifiers()) && !f.isSynthetic()
                            && !Modifier.isTransient(f.getModifiers()))
                    .forEach(champs::add);
        }
        return champs;
    }
}
