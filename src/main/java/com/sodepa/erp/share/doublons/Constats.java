package com.sodepa.erp.share.doublons;

import java.util.ArrayList;
import java.util.List;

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

    public List<Constat> liste() {
        return List.copyOf(liste);
    }
}
