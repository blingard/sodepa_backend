package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.utils.DomainePermission;
import com.sodepa.erp.utils.Permissions;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

/**
 * Catalogue des permissions de l'ERP SODEPA : code, domaine et description de
 * chacune, tels que {@link Permissions} les déclare.
 * <p>
 * Le front y lit la liste et le regroupement par domaine au lieu de les
 * recopier : une permission ajoutée côté serveur apparaît d'elle-même, dans son
 * domaine, sur les écrans qui en choisissent une (attribution, studio des
 * circuits). Les libellés restent traduits par le front.
 * <p>
 * Aucune permission n'est exigée : le catalogue ne dit rien des droits de
 * personne, et sa liste est déjà livrée dans le code du front. L'exiger
 * fermait le choix d'une permission initiatrice à qui configure les circuits
 * sans consulter les comptes.
 */
@Service
public class PermissionCatalogService {

    public record PermissionDescriptor(
            Permissions code,
            DomainePermission domaine,
            String domaineLibelle,
            String description
    ) {}

    public record PermissionDomainGroup(
            DomainePermission domaine,
            String libelle,
            List<PermissionDescriptor> permissions
    ) {}

    private static final List<PermissionDescriptor> CATALOGUE = Arrays.stream(Permissions.values())
            .map(p -> new PermissionDescriptor(p, p.domaine(), p.domaine().libelle(), p.description()))
            .toList();

    /** Toutes les permissions, ou celles d'un domaine. */
    public List<PermissionDescriptor> listAll(DomainePermission domaine) {
        if (domaine == null) {
            return CATALOGUE;
        }
        return CATALOGUE.stream().filter(p -> p.domaine() == domaine).toList();
    }

    /**
     * Les permissions groupées par domaine, dans l'ordre de {@link DomainePermission} ;
     * un domaine sans permission n'apparaît pas.
     */
    public List<PermissionDomainGroup> listGroupedByDomain() {
        return Arrays.stream(DomainePermission.values())
                .map(d -> new PermissionDomainGroup(d, d.libelle(), listAll(d)))
                .filter(g -> !g.permissions().isEmpty())
                .toList();
    }
}
