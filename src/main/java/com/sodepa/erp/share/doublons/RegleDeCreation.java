package com.sodepa.erp.share.doublons;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Le contrôle unique de la création d'un type d'entité, que la création vienne
 * de l'API, d'une étape de circuit, de la route de vérification ou de la
 * création réelle en fin de circuit.
 *
 * @param <F> formulaire de création
 */
public interface RegleDeCreation<F> {

    /** Type, tel que le nomment les demandes et le catalogue des circuits (ex. {@code BANQUE}). */
    String type();

    /** Refus certains, sans rien écrire : références inconnues, règles métier. */
    void controler(F formulaire, Constats constats);

    /** Clé de doublon de ce formulaire ; vide si le type n'en a pas ou si elle n'est pas renseignée. */
    Optional<CleDoublon> cle(F formulaire);

    /** Fiches déjà en base qui portent cette clé. */
    List<Ressemblance> existants(CleDoublon cle);

    /** Ce que lit l'utilisateur quand une fiche porte déjà cette clé bloquante ; vide : la phrase commune. */
    default Optional<String> messageExistant(CleDoublon cle) {
        return Optional.empty();
    }

    /**
     * La même règle, pour un autre formulaire du même type (celui d'une étape
     * de circuit, par exemple), converti avant d'être contrôlé.
     */
    default <G> RegleDeCreation<G> pour(Function<G, F> conversion) {
        return pour(conversion, Map.of());
    }

    /**
     * @param champs nom des champs de cet autre formulaire, quand ils diffèrent : champ de la règle → champ du formulaire
     */
    default <G> RegleDeCreation<G> pour(Function<G, F> conversion, Map<String, String> champs) {
        RegleDeCreation<F> regle = this;
        return new RegleDeCreation<>() {
            @Override
            public String type() {
                return regle.type();
            }

            @Override
            public void controler(G formulaire, Constats constats) {
                Constats releves = new Constats();
                regle.controler(conversion.apply(formulaire), releves);
                releves.liste().forEach(c -> constats.ajouter(new Constat(renomme(champs, c.champ()),
                        c.code(), c.message(), c.bloquant(), c.ressemblances())));
            }

            @Override
            public Optional<CleDoublon> cle(G formulaire) {
                return regle.cle(conversion.apply(formulaire))
                        .map(c -> new CleDoublon(renomme(champs, c.champ()), c.valeur(), c.libelle(),
                                c.bloquante()));
            }

            @Override
            public List<Ressemblance> existants(CleDoublon cle) {
                return regle.existants(cle);
            }

            @Override
            public Optional<String> messageExistant(CleDoublon cle) {
                return regle.messageExistant(cle);
            }
        };
    }

    /**
     * La même règle, dont les refus ne sont pas relevés quand la condition
     * tient : à une étape de circuit, une référence peut désigner une entité
     * qui naîtra plus tôt dans le même circuit. Les refus seront relevés à la
     * création réelle, quand elle existera ; la clé de doublon reste contrôlée.
     */
    default RegleDeCreation<F> sansRefusSi(Predicate<F> condition) {
        RegleDeCreation<F> regle = this;
        return new RegleDeCreation<>() {
            @Override
            public String type() {
                return regle.type();
            }

            @Override
            public void controler(F formulaire, Constats constats) {
                if (!condition.test(formulaire)) {
                    regle.controler(formulaire, constats);
                }
            }

            @Override
            public Optional<CleDoublon> cle(F formulaire) {
                return regle.cle(formulaire);
            }

            @Override
            public List<Ressemblance> existants(CleDoublon cle) {
                return regle.existants(cle);
            }

            @Override
            public Optional<String> messageExistant(CleDoublon cle) {
                return regle.messageExistant(cle);
            }
        };
    }

    private static String renomme(Map<String, String> champs, String champ) {
        return champ == null ? null : champs.getOrDefault(champ, champ);
    }

    /** Lignes [identifiant, libellé] d'une requête de ressemblance, en fiches existantes. */
    static List<Ressemblance> existants(String type, List<Object[]> lignes) {
        return lignes.stream()
                .map(l -> Ressemblance.existant(type, l[0], l[1] != null ? l[1].toString() : null))
                .toList();
    }
}
