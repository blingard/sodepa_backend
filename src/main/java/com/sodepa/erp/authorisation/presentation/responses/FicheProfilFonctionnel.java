package com.sodepa.erp.authorisation.presentation.responses;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Définition d'un profil fonctionnel, telle que le valideur la compare : la
 * fiche proposée par une demande face à la fiche en vigueur (#221).
 *
 * <p>Les permissions sont des noms triés, et non des valeurs de
 * {@code Permissions} : une permission retirée du code depuis la soumission
 * reste lisible, et la demande peut être rejetée en connaissance de cause.</p>
 *
 * @param code                  code du profil
 * @param libelle               libellé
 * @param description           description
 * @param plafondEngagementFcfa plafond d'engagement porté par le profil
 * @param mfaRequis             le profil impose-t-il la double authentification à ses porteurs ?
 * @param permissions           permissions du profil, par ordre alphabétique
 */
public record FicheProfilFonctionnel(
        String code,
        String libelle,
        String description,
        BigDecimal plafondEngagementFcfa,
        boolean mfaRequis,
        List<String> permissions
) {

    /** Fiche d'un profil en vigueur. */
    public static FicheProfilFonctionnel depuis(ProfilFonctionnelEntity profil) {
        return new FicheProfilFonctionnel(profil.getCode(), profil.getLibelle(), profil.getDescription(),
                profil.getPlafondEngagementFcfa(), profil.isMfaRequis(),
                triees(profil.getPermissions() == null ? List.of() : profil.getPermissions().stream().map(Enum::name).toList()));
    }

    /** Noms distincts et triés, sans valeur nulle. */
    public static List<String> triees(Collection<String> permissions) {
        return permissions.stream().filter(Objects::nonNull).distinct().sorted().toList();
    }
}
