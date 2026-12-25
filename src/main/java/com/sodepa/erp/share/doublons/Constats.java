package com.sodepa.erp.share.doublons;

import com.sodepa.erp.share.erreurs.ApiException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/** Les refus relevés par la règle de création d'un type, champ par champ. */
public final class Constats {

    private final List<Constat> liste = new ArrayList<>();

    /** Refus certain : la création ne pourra pas aboutir tant que ce champ ne change pas. */
    public Constats refuser(String champ, String code, String message) {
        liste.add(Constat.refus(champ, code, message));
        return this;
    }

    public Constats ajouter(Constat constat) {
        liste.add(constat);
        return this;
    }

    /**
     * Joue un contrôle qui lève une {@link ApiException} et relève son refus
     * sous ce champ, sans interrompre les contrôles des autres champs.
     */
    public Constats verifier(String champ, Runnable controle) {
        try {
            controle.run();
        } catch (ApiException e) {
            refuser(champ, e.getCode(), e.getMessage());
        }
        return this;
    }

    /**
     * Comme {@link #verifier}, pour un contrôle qui rend ce qu'il a lu.
     *
     * @return la valeur lue, ou {@code null} si le contrôle a refusé
     */
    public <T> T obtenir(String champ, Supplier<T> controle) {
        try {
            return controle.get();
        } catch (ApiException e) {
            refuser(champ, e.getCode(), e.getMessage());
            return null;
        }
    }

    /** Vrai si un refus est déjà relevé sous ce champ. */
    public boolean refuse(String champ) {
        return liste.stream().anyMatch(c -> Objects.equals(champ, c.champ()));
    }

    public List<Constat> liste() {
        return List.copyOf(liste);
    }
}
