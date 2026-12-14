package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.CurrentUserAuthenticationToken;
import com.sodepa.erp.share.PosteData;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Adaptateur SODEPA d'identité et d'habilitations vers Keycloak / IAM / Organigramme.
 * <p>
 * Strictement fail-closed : aucune dérogation nominative ni repli implicite en l'absence
 * d'une authentification {@link CurrentUserAuthenticationToken} valide.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class SodepaGedIdentityAdapter implements GedIdentityPort {

    private final UtilsService utilsService;
    private final PosteRepository posteRepository;
    private final GedProperties gedProperties;
    private final EmployeRepository employeRepository;
    private final PostesOccupes postesOccupes;

    /** Postes de l'affectation en cours, lus en base : pas ceux, figés, de la session. */
    @Override
    @Transactional(readOnly = true)
    public List<GedPosteEmetteur> postesEmetteurs() {
        UUID userId = utilsService.getCurrentUserIdOrNull();
        if (userId == null) {
            return List.of();
        }
        return employeRepository.findByUtilisateurId(userId)
                .map(e -> postesOccupes.postesEnCours(e.getId()).stream()
                        .filter(p -> p.getCodePoste() != null && p.getUniteOrganisationnelle() != null)
                        .map(SodepaGedIdentityAdapter::emetteur)
                        .toList())
                .orElse(List.of());
    }

    private static GedPosteEmetteur emetteur(PosteEntity p) {
        return new GedPosteEmetteur(p.getCodePoste().trim(), p.getIntitule(),
                p.getUniteOrganisationnelle().getCode(), p.getUniteOrganisationnelle().getIntitule());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GedActor> getCurrentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof CurrentUserAuthenticationToken token) || token.getUserData().isEmpty()) {
            return Optional.empty();
        }
        UserData userData = token.getUserData().get();

        Set<String> permissionNames = userData.permissions() == null
                ? Set.of()
                : userData.permissions().stream()
                        .map(Permissions::name)
                        .collect(Collectors.toUnmodifiableSet());

        Set<String> posteCodes = new LinkedHashSet<>();
        Set<String> unitCodes = new LinkedHashSet<>();
        if (userData.posteData() != null) {
            for (PosteData posteData : userData.posteData()) {
                if (posteData == null) {
                    continue;
                }
                if (posteData.codePoste() != null && !posteData.codePoste().isBlank()) {
                    String codePoste = posteData.codePoste().trim();
                    posteCodes.add(codePoste);
                    posteRepository.findByCodePoste(codePoste)
                            .map(p -> p.getUniteOrganisationnelle())
                            .filter(u -> u != null && u.getCode() != null && !u.getCode().isBlank())
                            .ifPresent(u -> unitCodes.add(u.getCode().trim()));
                } else if (posteData.id() != null && !posteData.id().isBlank()) {
                    try {
                        UUID posteId = UUID.fromString(posteData.id().trim());
                        posteRepository.findById(posteId).ifPresent(p -> {
                            if (p.getCodePoste() != null && !p.getCodePoste().isBlank()) {
                                posteCodes.add(p.getCodePoste().trim());
                            }
                            if (p.getUniteOrganisationnelle() != null
                                    && p.getUniteOrganisationnelle().getCode() != null
                                    && !p.getUniteOrganisationnelle().getCode().isBlank()) {
                                unitCodes.add(p.getUniteOrganisationnelle().getCode().trim());
                            }
                        });
                    } catch (IllegalArgumentException ignored) {
                        // Identifiant de poste non UUID ignoré sans faille.
                    }
                }
            }
        }

        String tenantId = gedProperties.getMultiTenant().getDefaultTenantId();
        return Optional.of(new GedActor(
                userData.userId(),
                userData.username(),
                userData.name(),
                tenantId,
                permissionNames,
                posteCodes,
                unitCodes
        ));
    }

    @Override
    @Transactional(readOnly = true)
    public GedActor requireCurrentActor() throws GedAccessDeniedException {
        return getCurrentActor().orElseThrow(
                () -> new GedAccessDeniedException("Authentification requise pour accéder à la GED."));
    }

    @Override
    public void requirePermission(String permissionCode) throws GedAccessDeniedException {
        if (permissionCode == null || permissionCode.isBlank()) {
            throw new GedAccessDeniedException("Habilitation GED requise manquante.");
        }
        Permissions permission;
        try {
            permission = Permissions.valueOf(permissionCode.trim());
        } catch (IllegalArgumentException ex) {
            throw new GedAccessDeniedException("Habilitation GED inconnue : " + permissionCode, ex);
        }
        try {
            utilsService.hasPermission(permission);
        } catch (RuntimeException ex) {
            throw new GedAccessDeniedException("Habilitation GED refusée : " + permission.name(), ex);
        }
    }

    @Override
    public boolean hasPermission(String permissionCode) {
        if (permissionCode == null || permissionCode.isBlank()) {
            return false;
        }
        try {
            Permissions permission = Permissions.valueOf(permissionCode.trim());
            return utilsService.detientUnePermission(permission);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
