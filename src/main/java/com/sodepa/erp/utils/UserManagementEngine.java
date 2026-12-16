package com.sodepa.erp.utils;

import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DerogationPermissionEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDerogation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.share.FileStorageService;
import com.sodepa.erp.share.PosteDto;
import com.sodepa.erp.user.application.outputs.HabilitationOutput;
import com.sodepa.erp.user.application.outputs.HabilitationOutput.Provenance;
import com.sodepa.erp.user.application.outputs.HabilitationOutput.TypeProvenance;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Résolution des habilitations effectives d'un compte, et de leur provenance.
 * <p>
 * Les sources dépendent de la nature du compte (US-HAB-001) :
 * </p>
 * <ul>
 *   <li>compte d'employé : les postes qu'il occupe (permissions du poste et
 *       profils rattachés au poste), les postes d'un délégant pendant une
 *       délégation active, ses dérogations ;</li>
 *   <li>compte hors employé : ses profils attribués, dans leur fenêtre de
 *       validité, et ses dérogations.</li>
 * </ul>
 * <p>
 * Un circuit en service qui désigne ses lanceurs a le dernier mot sur le droit
 * de créer ce qu'il valide : les personnes désignées le reçoivent, les autres
 * le perdent, dérogation comprise (voir {@link DroitsDesCircuits}).
 * </p>
 * <p>
 * Une donnée hors modèle (profil attribué au compte d'un employé, affectation
 * ou délégation d'un compte hors employé) ne donne rien : les règles d'écriture
 * l'empêchent, et le moteur ne la lit pas s'il en restait une.
 * </p>
 */
@RequiredArgsConstructor
@Component
@Transactional(readOnly = true)
public class UserManagementEngine implements UserManagementEnginePort {

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Douala");

    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final AffectationPosteRepository affectationPosteRepository;
    private final DelegationPouvoirRepository delegationPouvoirRepository;
    private final DerogationPermissionRepository derogationPermissionRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AffectationProfilUtilisateurRepository affectationProfilRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ProfilPosteRepository profilPosteRepository;

    /** Absent hors de l'application complète : les circuits ne changent alors aucun droit. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private DroitsDesCircuits droitsDesCircuits;

    private static final long AUTH_CACHE_TTL_MS = 5_000L;
    private static final int AUTH_CACHE_MAX_SIZE = 512;

    private record CachedAuthContext(AuthContext context, long expiresAtMillis) {}

    private final Map<UUID, CachedAuthContext> authContextCache = new java.util.concurrent.ConcurrentHashMap<>();

    /** Une habilitation et la source qui la donne. */
    private record Droit(Permissions permission, Provenance provenance) {}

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
        Set<PosteDto> activePostes = postesOccupes(entity).stream()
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
    public List<HabilitationOutput> resolveHabilitations(UUID userId) {
        if (userId == null) {
            return List.of();
        }
        return userRepository.findById(userId)
                .map(compte -> recenserDroits(compte).stream()
                        .collect(Collectors.groupingBy(Droit::permission, TreeMap::new,
                                Collectors.mapping(Droit::provenance, Collectors.toList())))
                        .entrySet().stream()
                        .map(e -> new HabilitationOutput(e.getKey(), e.getValue().stream().distinct().toList()))
                        .toList())
                .orElseGet(List::of);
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
        return postesOccupes(entity)
                .stream()
                .map(aff -> PosteDto.fromEntity(aff.getPoste()))
                .collect(Collectors.toSet());
    }

    @Override
    public Set<PosteDto> getUserAllPostByUserId(UUID id) {
        UtilisateurEntity entity = getUserEntityById(id);
        if (!entity.estCompteEmploye()) {
            return Set.of();
        }
        return affectationPosteRepository.findByEmployeUtilisateurId(entity.getId())
                .stream()
                .map(aff -> PosteDto.fromEntity(aff.getPoste()))
                .collect(Collectors.toSet());
    }

    @Override
    public Set<Permissions> resolveEffectivePermissionsSansProfil(UUID userId, UUID profilIgnore) {
        if (userId == null) {
            return Collections.emptySet();
        }
        return userRepository.findById(userId)
                .map(compte -> {
                    Set<Permissions> permissions = EnumSet.noneOf(Permissions.class);
                    recenserDroits(compte, profilIgnore).forEach(d -> permissions.add(d.permission()));
                    return (Set<Permissions>) permissions;
                })
                .orElseGet(Collections::emptySet);
    }

    private Set<Permissions> resolveEffectivePermissions(UtilisateurEntity entity) {
        Set<Permissions> permissions = EnumSet.noneOf(Permissions.class);
        recenserDroits(entity).forEach(d -> permissions.add(d.permission()));
        return permissions;
    }

    /**
     * Toutes les habilitations du compte, chacune avec sa source, selon la
     * nature du compte (voir l'en-tête de la classe).
     */
    private List<Droit> recenserDroits(UtilisateurEntity compte) {
        return recenserDroits(compte, null);
    }

    /**
     * @param profilIgnore profil dont les permissions ne sont pas comptées,
     *                     {@code null} pour tout compter
     */
    private List<Droit> recenserDroits(UtilisateurEntity compte, UUID profilIgnore) {
        List<Droit> droits = new ArrayList<>();
        if (compte.getNatureCompte() == NatureCompte.EMPLOYE) {
            droitsDesPostes(postesOccupes(compte), droits, null, profilIgnore);
            droitsDesDelegations(compte, droits, profilIgnore);
        } else if (compte.getNatureCompte() == NatureCompte.HORS_EMPLOYE) {
            droitsDesProfilsAttribues(compte, droits, profilIgnore);
        }
        droitsDesDerogations(compte, droits);
        appliquerLesCircuits(compte, droits);
        return droits;
    }

    /** Les circuits qui désignent leurs lanceurs remplacent toute autre source du droit de créer. */
    private void appliquerLesCircuits(UtilisateurEntity compte, List<Droit> droits) {
        if (droitsDesCircuits == null) {
            return;
        }
        List<PosteEntity> postes = new ArrayList<>();
        postesOccupes(compte).forEach(a -> postes.add(a.getPoste()));
        delegationsEnCours(compte).forEach(d -> postesOccupes(d.getDelegant()).forEach(a -> postes.add(a.getPoste())));
        DroitsDesCircuits.Effet effet = droitsDesCircuits.effet(compte.getId(), postes);
        droits.removeIf(d -> effet.regis().contains(d.permission()));
        effet.accordes().forEach((permission, circuit) ->
                droits.add(new Droit(permission, new Provenance(TypeProvenance.CIRCUIT, circuit, null))));
    }

    /**
     * Affectations actives d'un compte d'employé dans leur fenêtre de dates. Un
     * compte hors employé n'occupe aucun poste.
     */
    private List<AffectationPosteEntity> postesOccupes(UtilisateurEntity compte) {
        if (!compte.estCompteEmploye()) {
            return List.of();
        }
        return affectationsEnCours(affectationPosteRepository.findByEmployeUtilisateurIdAndStatut(compte.getId(), StatutAffectation.ACTIF));
    }

    private static List<AffectationPosteEntity> affectationsEnCours(Collection<AffectationPosteEntity> affectations) {
        LocalDate today = LocalDate.now(FUSEAU);
        return affectations.stream()
                .filter(aff -> aff.getPoste() != null && aff.getStatut() == StatutAffectation.ACTIF)
                .filter(aff -> aff.getDateDebut() == null || !aff.getDateDebut().isAfter(today))
                .filter(aff -> aff.getDateFin() == null || !aff.getDateFin().isBefore(today))
                .toList();
    }

    /**
     * Permissions des postes et des profils rattachés à ces postes. Pour une
     * délégation, chaque droit est attribué à la délégation, qui en borne la durée.
     * Un profil désactivé par l'administrateur ne donne plus rien, même rattaché.
     */
    private void droitsDesPostes(List<AffectationPosteEntity> affectations, List<Droit> droits, DelegationPouvoirEntity delegation,
                                 UUID profilIgnore) {
        if (affectations.isEmpty()) {
            return;
        }
        Map<UUID, PosteEntity> postes = new LinkedHashMap<>();
        Map<UUID, LocalDate> finParPoste = new HashMap<>();
        for (AffectationPosteEntity aff : affectations) {
            postes.put(aff.getPoste().getId(), aff.getPoste());
            finParPoste.merge(aff.getPoste().getId(), aff.getDateFin() == null ? LocalDate.MAX : aff.getDateFin(),
                    (a, b) -> a.isAfter(b) ? a : b);
        }

        for (PosteEntity poste : postes.values()) {
            Provenance provenance = delegation != null
                    ? provenanceDelegation(delegation, "poste " + poste.getIntitule())
                    : new Provenance(TypeProvenance.POSTE, poste.getIntitule(), sansTerme(finParPoste.get(poste.getId())));
            if (poste.getPermissions() != null) {
                poste.getPermissions().forEach(p -> droits.add(new Droit(p, provenance)));
            }
        }

        if (profilPosteRepository == null) {
            return;
        }
        for (ProfilPosteEntity rattachement : profilPosteRepository.findByPosteIdIn(postes.keySet())) {
            if (rattachement.getProfil() == null || !rattachement.getProfil().isActif()
                    || rattachement.getProfil().getPermissions() == null
                    || (profilIgnore != null && profilIgnore.equals(rattachement.getProfil().getId()))) {
                continue;
            }
            PosteEntity poste = postes.get(rattachement.getPosteId());
            String intitulePoste = poste != null ? poste.getIntitule() : "";
            String libelle = rattachement.getProfil().getLibelle() + " (poste " + intitulePoste + ")";
            Provenance provenance = delegation != null
                    ? provenanceDelegation(delegation, libelle)
                    : new Provenance(TypeProvenance.PROFIL_DE_POSTE, libelle,
                            sansTerme(finParPoste.get(rattachement.getPosteId())));
            rattachement.getProfil().getPermissions().forEach(p -> droits.add(new Droit(p, provenance)));
        }
    }

    /**
     * Postes et profils de poste du délégant, pendant une délégation active.
     * Délégant et délégataire sont des employés (RG-HAB-008).
     * <p>
     * Le type et le plafond de la délégation ne bornent pas encore ce qu'elle
     * transmet : c'est l'objet d'US-HAB-003.
     * </p>
     */
    private void droitsDesDelegations(UtilisateurEntity compte, List<Droit> droits, UUID profilIgnore) {
        for (DelegationPouvoirEntity del : delegationsEnCours(compte)) {
            droitsDesPostes(postesOccupes(del.getDelegant()), droits, del, profilIgnore);
        }
    }

    /** Délégations reçues par un compte d'employé et en cours aujourd'hui. */
    private List<DelegationPouvoirEntity> delegationsEnCours(UtilisateurEntity compte) {
        if (compte.getNatureCompte() != NatureCompte.EMPLOYE) {
            return List.of();
        }
        Instant now = Instant.now();
        return delegationPouvoirRepository.findByDelegataireIdAndStatut(compte.getId(), StatutDelegation.ACTIVE).stream()
                .filter(del -> del.getDateDebut() == null || !del.getDateDebut().isAfter(now))
                .filter(del -> del.getDateFin() == null || !del.getDateFin().isBefore(now))
                .filter(del -> del.getDelegant() != null && del.getDelegant().estCompteEmploye())
                .toList();
    }

    private void droitsDesDerogations(UtilisateurEntity compte, List<Droit> droits) {
        Instant now = Instant.now();
        for (DerogationPermissionEntity der : derogationPermissionRepository.findByUtilisateurIdAndStatut(compte.getId(), StatutDerogation.ACTIVE)) {
            boolean enCours = (der.getDateDebut() == null || !der.getDateDebut().isAfter(now))
                    && (der.getDateFin() == null || !der.getDateFin().isBefore(now));
            if (enCours && der.getPermission() != null) {
                String libelle = der.getReferenceDecision() != null && !der.getReferenceDecision().isBlank()
                        ? der.getReferenceDecision() : der.getMotif();
                droits.add(new Droit(der.getPermission(),
                        new Provenance(TypeProvenance.DEROGATION, libelle, jour(der.getDateFin()))));
            }
        }
    }

    /** Profils attribués à un compte hors employé, dans leur fenêtre de validité. */
    private void droitsDesProfilsAttribues(UtilisateurEntity compte, List<Droit> droits, UUID profilIgnore) {
        if (affectationProfilRepository == null) {
            return;
        }
        LocalDate today = LocalDate.now(FUSEAU);
        for (AffectationProfilUtilisateurEntity aff : affectationProfilRepository.findByUtilisateurIdAndActifTrue(compte.getId())) {
            boolean enCours = (aff.getDateDebut() == null || !aff.getDateDebut().isAfter(today))
                    && (aff.getDateFin() == null || !aff.getDateFin().isBefore(today));
            if (enCours && aff.getProfil() != null && aff.getProfil().isActif() && aff.getProfil().getPermissions() != null
                    && (profilIgnore == null || !profilIgnore.equals(aff.getProfil().getId()))) {
                Provenance provenance = new Provenance(TypeProvenance.PROFIL, aff.getProfil().getLibelle(), aff.getDateFin());
                aff.getProfil().getPermissions().forEach(p -> droits.add(new Droit(p, provenance)));
            }
        }
    }

    private static Provenance provenanceDelegation(DelegationPouvoirEntity delegation, String objet) {
        UtilisateurEntity delegant = delegation.getDelegant();
        String libelle = delegant.getPrenom() + " " + delegant.getNom() + " — " + objet;
        return new Provenance(TypeProvenance.DELEGATION, libelle, jour(delegation.getDateFin()));
    }

    private static LocalDate sansTerme(LocalDate date) {
        return date == null || LocalDate.MAX.equals(date) ? null : date;
    }

    private static LocalDate jour(Instant instant) {
        return instant == null ? null : instant.atZone(FUSEAU).toLocalDate();
    }
}
