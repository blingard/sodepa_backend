package com.sodepa.erp.user.infrastructure.adapter;

import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * Droits des comptes racines {@code admin_maker} et {@code admin_checker}.
 * <p>
 * Ce sont des comptes hors employé (RG-HAB-007) : ils reçoivent leurs droits du
 * profil « Administration initiale », qui porte toutes les habilitations, et non
 * plus de permissions directes. Le profil est complété à chaque démarrage : une
 * permission ajoutée au code y entre d'elle-même, sans quoi les racines d'une
 * base conservée recevraient un 403 sur les routes récentes.
 * </p>
 * <p>
 * Partagé par {@link UserSeeder} et le peuplement SODEPA, qui créent tous deux
 * les racines.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ComptesRacines {

    public static final String CODE_PROFIL = "PROFIL_ADMINISTRATION_INITIALE";

    private final ProfilFonctionnelRepository profilRepository;
    private final AffectationProfilUtilisateurRepository affectationProfilRepository;

    /** Le compte racine à créer : hors employé, sans fin d'accès, sans permission propre. */
    public static UtilisateurEntity.UtilisateurEntityBuilder nouveauCompte() {
        return UtilisateurEntity.builder().natureCompte(NatureCompte.HORS_EMPLOYE);
    }

    /**
     * Assure le profil « Administration initiale » complet et son attribution,
     * active et sans terme, au compte racine donné.
     */
    @Transactional
    public void preparer(UtilisateurEntity racine) {
        ProfilFonctionnelEntity profil = assurerProfil();
        boolean dejaAttribue = affectationProfilRepository.findByUtilisateurIdAndActifTrue(racine.getId()).stream()
                .anyMatch(a -> a.getProfil() != null && CODE_PROFIL.equals(a.getProfil().getCode()) && a.getDateFin() == null);
        if (!dejaAttribue) {
            affectationProfilRepository.save(AffectationProfilUtilisateurEntity.builder()
                    .utilisateurId(racine.getId())
                    .profil(profil)
                    .dateDebut(LocalDate.now())
                    .actif(true)
                    .build());
            log.info("Profil {} attribué au compte racine '{}'.", CODE_PROFIL, racine.getUsername());
        }
    }

    private ProfilFonctionnelEntity assurerProfil() {
        Set<Permissions> toutes = EnumSet.copyOf(Arrays.asList(Permissions.values()));
        ProfilFonctionnelEntity profil = profilRepository.findByCodeIgnoreCase(CODE_PROFIL)
                .orElseGet(() -> ProfilFonctionnelEntity.builder()
                        .code(CODE_PROFIL)
                        .libelle("Administration initiale")
                        .description("Toutes les habilitations, pour les comptes racines pendant le démarrage d'une base. "
                                + "Ne s'attribue à personne d'autre.")
                        .actif(true)
                        .build());
        if (profil.getId() == null || !toutes.equals(profil.getPermissions()) || !profil.isActif()) {
            profil.setPermissions(toutes);
            profil.setActif(true);
            profil = profilRepository.save(profil);
        }
        return profil;
    }
}
