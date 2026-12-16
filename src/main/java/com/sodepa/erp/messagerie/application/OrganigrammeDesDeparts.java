package com.sodepa.erp.messagerie.application;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Ce que les départs lisent dans l'organigramme et les comptes. */
public interface OrganigrammeDesDeparts {

    /** Un compte actif qui occupe aujourd'hui un poste. */
    record Occupant(UUID utilisateurId, boolean titulaire) {
    }

    /**
     * Les postes que quitte le compte : ceux qu'il occupe encore aujourd'hui,
     * sinon ceux de ses dernières affectations closes ; vide s'il n'en a jamais eu.
     */
    List<UUID> postesAuDepart(UUID utilisateurId);

    /**
     * Les comptes actifs qui occupent aujourd'hui le poste, titulaire d'abord,
     * puis par prise de fonction la plus récente.
     */
    List<Occupant> occupants(UUID posteId);

    /** Libellé du poste pour l'administration ; vide s'il est inconnu. */
    String libelle(UUID posteId);

    /** Ceux de ces comptes qui sont actifs. */
    Set<UUID> actifs(Collection<UUID> utilisateurIds);
}
