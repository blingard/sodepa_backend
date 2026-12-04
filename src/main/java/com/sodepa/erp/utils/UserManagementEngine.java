package com.sodepa.erp.utils;

import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DerogationPermissionEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDerogation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.share.FileStorageService;
import com.sodepa.erp.share.PosteDto;
import com.sodepa.erp.user.application.outputs.UserRecordSmartOutput;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Composant applicatif `UserManagementEngine` du système ERP SODEPA.
 */
@RequiredArgsConstructor
@Component
@Transactional(readOnly = true)
public class UserManagementEngine implements UserManagementEnginePort {

    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final AffectationPosteRepository affectationPosteRepository;
    private final DelegationPouvoirRepository delegationPouvoirRepository;
    private final DerogationPermissionRepository derogationPermissionRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AffectationProfilUtilisateurRepository affectationProfilRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ProfilPosteRepository profilPosteRepository;

    private static final long AUTH_CACHE_TTL_MS = 5_000L;
    private static final int AUTH_CACHE_MAX_SIZE = 512;

    private record CachedAuthContext(AuthContext context, long expiresAtMillis) {}

    private final Map<UUID, CachedAuthContext> authContextCache = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public void evictAuthCache(UUID userId) {
        if (userId != null) {
            authContextCache.remove(userId);
        } else {
            authContextCache.clear();
        }
    }

    @Override
    public AuthContext resolveAuthContext(UUID userId) {
        if (userId == null) {
            throw new org.springframework.security.oauth2.jwt.JwtException("User ID is required");
        }
        long now = System.currentTimeMillis();
        CachedAuthContext cached = authContextCache.get(userId);
        if (cached != null && cached.expiresAtMillis() > now) {
            return cached.context();
        }

        // Chargement unique sans appel HTTP MinIO presigned-URL pour les filtres d'authentification
        UtilisateurEntity entity = getUserEntityById(userId);
        Set<Permissions> effectivePermissions = resolveEffectivePermissions(entity);
        Set<PosteDto> activePostes = getAllActiveAffectations(entity).stream()
                .map(aff -> PosteDto.fromEntity(aff.getPoste()))
                .collect(Collectors.toSet());

        UserOutput userOutput = UserOutput.builder()
                .id(entity.getId())
                .username(entity.getUsername())
                .nom(entity.getNom())
                .prenom(entity.getPrenom())
                .email(entity.getEmail())
                .photoProfile(entity.getPhotoProfile())
                .actif(entity.isActif())
                .telephones(entity.getTelephones())
                .permissions(effectivePermissions)
                .build();

        AuthContext context = new AuthContext(userOutput, activePostes);
        if (authContextCache.size() >= AUTH_CACHE_MAX_SIZE) {
            authContextCache.entrySet().removeIf(e -> e.getValue().expiresAtMillis() <= now);
            if (authContextCache.size() >= AUTH_CACHE_MAX_SIZE) {
                authContextCache.clear();
            }
        }
        authContextCache.put(userId, new CachedAuthContext(context, now + AUTH_CACHE_TTL_MS));
        return context;
    }

    private UtilisateurEntity getUserEntityById(UUID id) {
        UtilisateurEntity entity = userRepository.findById(id)
                .orElseThrow(() -> new org.springframework.security.oauth2.jwt.JwtException("User not found"));
        if (!entity.isActif()) {
            throw new org.springframework.security.oauth2.jwt.JwtException("Current user is not active");
        }
        return entity;
    }

    @Override
    public Set<Permissions> resolveEffectivePermissions(UUID userId) {
        if (userId == null) {
            return Collections.emptySet();
        }
        return userRepository.findById(userId)
                .map(this::resolveEffectivePermissions)
                .orElseGet(Collections::emptySet);
    }
    @Override
    public UserOutput getUserById(UUID id) {
        UtilisateurEntity entity = getUserEntityById(id);

        Set<Permissions> effectivePermissions = resolveEffectivePermissions(entity);

        return UserOutput.builder()
                .id(entity.getId())
                .username(entity.getUsername())
                .nom(entity.getNom())
                .prenom(entity.getPrenom())
                .email(entity.getEmail())
                .photoProfile(fileStorageService.getPresignedUrlFromFullUrl(entity.getPhotoProfile(), 1))
                .actif(entity.isActif())
                .telephones(entity.getTelephones())
                .permissions(effectivePermissions)
                .build();
    }



    @Override
    public Set<PosteDto> getUserAllActivePosteByUserId(UUID id) {
        UtilisateurEntity entity = getUserEntityById(id);
        return getAllActiveAffectations(entity)
                .stream()
                .map(aff -> PosteDto.fromEntity(aff.getPoste()))
                .collect(Collectors.toSet());
    }

    @Override
    public Set<PosteDto> getUserAllPostByUserId(UUID id) {
        UtilisateurEntity entity = getUserEntityById(id);
        return getAllAffectations(entity)
                .stream()
                .map(aff -> PosteDto.fromEntity(aff.getPoste()))
                .collect(Collectors.toSet());
    }

    private Set<AffectationPosteEntity> getAllAffectations(UtilisateurEntity entity) {
        return affectationPosteRepository.findByUtilisateurId(entity.getId())
                .stream().collect(Collectors.toSet());
    }

    private Set<AffectationPosteEntity> getAllActiveAffectations(UtilisateurEntity entity){
        final LocalDate today = LocalDate.now();
        return getAllAffectations(entity)
                .stream()
                .filter(affectationPosteEntity -> Objects.equals(affectationPosteEntity.getStatut(), StatutAffectation.ACTIF))
                .filter(aff -> {
                    boolean dateDebutOk = aff.getDateDebut() == null || !aff.getDateDebut().isAfter(today);
                    boolean dateFinOk = aff.getDateFin() == null || !aff.getDateFin().isBefore(today);
                    if (dateDebutOk && dateFinOk && aff.getPoste() != null && aff.getPoste().getPermissions() != null) {
                        return true;
                    }
                    return false;
                })
                .collect(Collectors.toSet());
    }

    /**
     * Résout dynamiquement les permissions effectives d'un utilisateur SODEPA depuis les 5 canaux en base :
     * - Permissions directes (utilisateur_permissions)
     * - Permissions des postes budgétés actifs (AffectationPosteEntity), y compris celles des profils
     *   fonctionnels rattachés à ces postes (ProfilPosteEntity)
     * - Permissions des délégations actives (DelegationPouvoirEntity), postes et profils du délégant
     * - Permissions dérogées exceptionnelles actives (DerogationPermissionEntity)
     * - Permissions des profils fonctionnels actifs (AffectationProfilUtilisateurEntity)
     */
    private Set<Permissions> resolveEffectivePermissions(UtilisateurEntity entity) {
        Set<Permissions> permissions = entity.getPermissions() != null
                ? new HashSet<>(entity.getPermissions())
                : new HashSet<>();
        Instant now = Instant.now();

        // 1. Affectations de postes actives
        Set<AffectationPosteEntity> affectations = getAllActiveAffectations(entity);
        for (AffectationPosteEntity aff : affectations) {
            permissions.addAll(aff.getPoste().getPermissions());
        }
        permissions.addAll(permissionsDesProfilsDePostes(affectations));

        // 2. Délégations actives (en tant que délégataire)
        List<DelegationPouvoirEntity> delegations = delegationPouvoirRepository.findByDelegataireIdAndStatut(
                entity.getId(), StatutDelegation.ACTIVE);
        for (DelegationPouvoirEntity del : delegations) {
            boolean dateDebutOk = del.getDateDebut() == null || !del.getDateDebut().isAfter(now);
            boolean dateFinOk = del.getDateFin() == null || !del.getDateFin().isBefore(now);
            if (dateDebutOk && dateFinOk && del.getDelegant() != null) {
                List<AffectationPosteEntity> delegantAffs = affectationPosteRepository.findByUtilisateurIdAndStatut(
                        del.getDelegant().getId(), StatutAffectation.ACTIF);
                for (AffectationPosteEntity aff : delegantAffs) {
                    if (aff.getPoste() != null && aff.getPoste().getPermissions() != null) {
                        permissions.addAll(aff.getPoste().getPermissions());
                    }
                }
                permissions.addAll(permissionsDesProfilsDePostes(delegantAffs));
            }
        }

        // 3. Dérogations nominatives d'habilitations exceptionnelles actives
        List<DerogationPermissionEntity> derogations = derogationPermissionRepository.findByUtilisateurIdAndStatut(
                entity.getId(), StatutDerogation.ACTIVE);
        for (DerogationPermissionEntity der : derogations) {
            boolean dateDebutOk = der.getDateDebut() == null || !der.getDateDebut().isAfter(now);
            boolean dateFinOk = der.getDateFin() == null || !der.getDateFin().isBefore(now);
            if (dateDebutOk && dateFinOk && der.getPermission() != null) {
                permissions.add(der.getPermission());
            }
        }

        // 4. Profils fonctionnels multidimensionnels actifs dans la fenêtre de validité (résolution dynamique sans duplication)
        if (affectationProfilRepository != null) {
            final LocalDate today = LocalDate.now();
            List<AffectationProfilUtilisateurEntity> profilAffs = affectationProfilRepository.findByUtilisateurIdAndActifTrue(entity.getId());
            for (AffectationProfilUtilisateurEntity aff : profilAffs) {
                boolean dateDebutOk = aff.getDateDebut() == null || !aff.getDateDebut().isAfter(today);
                boolean dateFinOk = aff.getDateFin() == null || !aff.getDateFin().isBefore(today);
                if (dateDebutOk && dateFinOk && aff.getProfil() != null && aff.getProfil().isActif() && aff.getProfil().getPermissions() != null) {
                    permissions.addAll(aff.getProfil().getPermissions());
                }
            }
        }

        return permissions;
    }

    /**
     * Permissions des profils actifs rattachés aux postes des affectations données.
     * <p>
     * Le profil suit le poste : le titulaire en hérite tant que son affectation
     * est active, et le délégataire tant que la délégation court. Un profil
     * désactivé par l'administrateur ne donne plus rien, même rattaché.
     * </p>
     */
    private Set<Permissions> permissionsDesProfilsDePostes(Collection<AffectationPosteEntity> affectations) {
        if (profilPosteRepository == null || affectations.isEmpty()) {
            return Set.of();
        }
        Set<UUID> posteIds = affectations.stream()
                .filter(aff -> aff.getPoste() != null && aff.getPoste().getId() != null)
                .map(aff -> aff.getPoste().getId())
                .collect(Collectors.toSet());
        if (posteIds.isEmpty()) {
            return Set.of();
        }
        Set<Permissions> permissions = new HashSet<>();
        for (ProfilPosteEntity rattachement : profilPosteRepository.findByPosteIdIn(posteIds)) {
            if (rattachement.getProfil() != null && rattachement.getProfil().isActif()
                    && rattachement.getProfil().getPermissions() != null) {
                permissions.addAll(rattachement.getProfil().getPermissions());
            }
        }
        return permissions;
    }
}
