package com.sodepa.erp.discussions.application;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Qui fait partie de quelle unité aujourd'hui, selon les postes occupés. */
public interface UnitesDesComptes {

    /** Les unités des postes que ce compte occupe, avec leur intitulé. */
    Map<UUID, String> duCompte(UUID compte);

    /** Les comptes des occupants des postes de cette unité. */
    Set<UUID> membres(UUID unite);

    Map<UUID, String> intitules(Collection<UUID> unites);
}
