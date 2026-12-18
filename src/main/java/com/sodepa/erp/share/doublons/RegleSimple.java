package com.sodepa.erp.share.doublons;

import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Règle de création écrite en quelques lignes, pour les référentiels dont le
 * contrôle tient en des références à vérifier et une clé de doublon cherchée
 * par une requête.
 *
 * <p>Elle garde la classe de son formulaire : un même type peut avoir
 * plusieurs formulaires (créer, dupliquer…), la règle se choisit par lui.</p>
 *
 * @param <F> formulaire de création
 */
public final class RegleSimple<F> implements RegleDeCreation<F> {

    private final String type;
    private final Class<F> formulaire;
    private final BiConsumer<F, Constats> controles;
    private final Function<F, CleDoublon> cle;
    private final Function<String, List<Object[]>> requete;

    /**
     * @param controles refus certains : références inconnues, règles métier
     * @param cle       clé de doublon du formulaire ; {@code null} s'il n'en porte pas
     * @param requete   lignes [identifiant, libellé] des fiches qui portent cette clé normalisée
     */
    public RegleSimple(String type, Class<F> formulaire, BiConsumer<F, Constats> controles,
                       Function<F, CleDoublon> cle, Function<String, List<Object[]>> requete) {
        this.type = type;
        this.formulaire = formulaire;
        this.controles = controles;
        this.cle = cle;
        this.requete = requete;
    }

    /** Classe du formulaire que la règle contrôle. */
    public Class<F> formulaire() {
        return formulaire;
    }

    @Override
    public String type() {
        return type;
    }

    @Override
    public void controler(F f, Constats constats) {
        if (controles != null) {
            controles.accept(f, constats);
        }
    }

    @Override
    public Optional<CleDoublon> cle(F f) {
        return Optional.ofNullable(cle.apply(f));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon c) {
        return RegleDeCreation.existants(type, requete.apply(c.valeur()));
    }

    /** Vrai si la valeur est absente ou blanche. */
    public static boolean vide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
