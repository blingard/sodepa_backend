package com.sodepa.erp.budgetaire.commun.perimetre;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.DomainePermission;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Périmètre budgétaire d'un utilisateur (US-BUD-115, H-31).
 *
 * <p>
 * Une permission dit ce qu'on peut faire, le périmètre dit sur quelles
 * structures. La Direction Générale et le Service du Budget détiennent
 * {@link Permissions#BUDGET_TOUTES_STRUCTURES} et voient tout ; les autres ne
 * voient que les structures que leur donnent leurs postes :
 * </p>
 * <ul>
 *   <li>la structure dont ils occupent le poste d'ordonnateur (le DUO) ;</li>
 *   <li>la structure dont leur unité est le service d'engagement (le CSAFC) ;</li>
 *   <li>la structure dont relève leur unité, la plus proche en remontant
 *       l'organigramme ;</li>
 *   <li>à défaut, les structures placées sous leur unité.</li>
 * </ul>
 *
 * <p>
 * Seuls comptent les postes qui portent un droit du budget : l'agent de la
 * Direction Générale qui assure l'intérim d'un CSAFC exerce ces droits dans
 * l'unité de l'intérim, pas sur le budget de la Direction Générale. Chercher
 * une ligne à imputer n'en est pas un : ce droit accompagne la rédaction d'une
 * demande d'achat, que presque tous les postes ont. Si aucun poste n'en porte
 * (droits reçus par dérogation), tous comptent.
 * </p>
 *
 * <p>
 * Une délégation en cours transmet le périmètre du délégant, comme elle
 * transmet ses droits. L'utilisateur est toujours celui du jeton : aucun
 * identifiant reçu dans une requête n'est lu ici.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PerimetreBudgetaire {

    private final UtilsService utilsService;
    private final AffectationPosteRepository affectations;
    private final DelegationPouvoirRepository delegations;
    private final StructureBudgetaireRepository structures;
    private final UniteOrganisationnelleRepository unites;
    private final ProfilPosteRepository profilsDesPostes;
    private final Clock horloge;

    /** Périmètre de l'utilisateur connecté. */
    public Perimetre courant() {
        if (utilsService.detientUnePermission(Permissions.BUDGET_TOUTES_STRUCTURES)) {
            return Perimetre.GLOBAL;
        }
        UUID utilisateur = utilsService.getCurrentUserIdOrNull();
        return new Perimetre(false, utilisateur == null ? Set.of() : structuresDe(porteursDeDroits(postes(utilisateur))));
    }

    /**
     * Refuse d'agir sur une structure hors du périmètre.
     *
     * @param objet ce que l'utilisateur vise, au féminin ou non : « La ligne IT-P01 × 6043 »
     * @throws AccesRefuseException (403) avec un message qui dit pourquoi
     */
    public void exigerAcces(UUID structureId, String objet) {
        if (!courant().couvre(structureId)) {
            throw new AccesRefuseException(objet + " relève d'une structure hors de votre périmètre budgétaire.");
        }
    }

    /** Postes occupés aujourd'hui par l'utilisateur, et par ceux qui lui ont donné délégation. */
    private List<PosteEntity> postes(UUID utilisateur) {
        Instant maintenant = horloge.instant();
        List<PosteEntity> postes = new ArrayList<>(postesOccupes(utilisateur));
        for (DelegationPouvoirEntity d : delegations.findByDelegataireIdAndStatut(utilisateur, StatutDelegation.ACTIVE)) {
            boolean enCours = (d.getDateDebut() == null || !d.getDateDebut().isAfter(maintenant))
                    && (d.getDateFin() == null || !d.getDateFin().isBefore(maintenant));
            if (enCours && d.getDelegant() != null) {
                postes.addAll(postesOccupes(d.getDelegant().getId()));
            }
        }
        return postes;
    }

    private List<PosteEntity> postesOccupes(UUID utilisateur) {
        LocalDate aujourdhui = LocalDate.now(horloge);
        return affectations.findByEmployeUtilisateurIdAndStatut(utilisateur, StatutAffectation.ACTIF).stream()
                .filter(a -> a.getDateDebut() == null || !a.getDateDebut().isAfter(aujourdhui))
                .filter(a -> a.getDateFin() == null || !a.getDateFin().isBefore(aujourdhui))
                .map(AffectationPosteEntity::getPoste)
                .filter(p -> p != null && p.getUniteOrganisationnelle() != null)
                .toList();
    }

    /** Postes dont les permissions propres ou les profils ouvrent un droit du budget ; tous, si aucun n'en ouvre. */
    private List<PosteEntity> porteursDeDroits(List<PosteEntity> postes) {
        if (postes.size() < 2) {
            return postes;
        }
        Set<UUID> parProfil = profilsDesPostes.findByPosteIdIn(postes.stream().map(PosteEntity::getId).toList()).stream()
                .filter(r -> r.getProfil().isActif() && ouvreUnDroit(r.getProfil().getPermissions()))
                .map(ProfilPosteEntity::getPosteId).collect(Collectors.toSet());
        List<PosteEntity> porteurs = postes.stream()
                .filter(p -> parProfil.contains(p.getId()) || ouvreUnDroit(p.getPermissions())).toList();
        return porteurs.isEmpty() ? postes : porteurs;
    }

    private static boolean ouvreUnDroit(Set<Permissions> permissions) {
        return permissions != null && permissions.stream()
                .anyMatch(p -> p.domaine() == DomainePermission.BUDGET && p != Permissions.LISTER_LIGNES_IMPUTABLES);
    }

    private Set<UUID> structuresDe(Collection<PosteEntity> postes) {
        if (postes.isEmpty()) {
            return Set.of();
        }
        // Désactivées comprises : leurs exercices passés restent dans le périmètre. Quelques dizaines au plus.
        List<StructureBudgetaireEntity> toutes = structures.findAll();
        Map<UUID, String> chemins = unites.findAllById(toutes.stream().map(StructureBudgetaireEntity::getUniteId).toList())
                .stream().collect(Collectors.toMap(UniteOrganisationnelleEntity::getId, u -> chemin(u.getMaterializedPath())));
        Set<UUID> retenues = new HashSet<>();
        for (PosteEntity poste : postes) {
            UniteOrganisationnelleEntity unite = poste.getUniteOrganisationnelle();
            toutes.stream()
                    .filter(s -> poste.getId().equals(s.getOrdonnateurPosteId())
                            || unite.getId().equals(s.getServiceEngagementUniteId()))
                    .forEach(s -> retenues.add(s.getId()));
            retenues.addAll(rattachement(chemin(unite.getMaterializedPath()), toutes,
                    s -> chemins.getOrDefault(s.getUniteId(), "")));
        }
        return retenues;
    }

    /** Structure la plus proche au-dessus de l'unité (elle comprise), sinon celles placées dessous. */
    private static Set<UUID> rattachement(String cheminUnite, List<StructureBudgetaireEntity> structures,
                                          Function<StructureBudgetaireEntity, String> chemin) {
        if (cheminUnite.isEmpty()) {
            return Set.of();
        }
        StructureBudgetaireEntity plusProche = null;
        for (StructureBudgetaireEntity s : structures) {
            String c = chemin.apply(s);
            if (!c.isEmpty() && cheminUnite.startsWith(c)
                    && (plusProche == null || c.length() > chemin.apply(plusProche).length())) {
                plusProche = s;
            }
        }
        if (plusProche != null) {
            return Set.of(plusProche.getId());
        }
        return structures.stream().filter(s -> chemin.apply(s).startsWith(cheminUnite))
                .map(StructureBudgetaireEntity::getId).collect(Collectors.toSet());
    }

    /** Chemin terminé par « / » : « /DG/RANCH » ne doit pas couvrir « /DG/RANCH2 ». */
    private static String chemin(String materializedPath) {
        if (materializedPath == null || materializedPath.isBlank()) {
            return "";
        }
        return materializedPath.endsWith("/") ? materializedPath : materializedPath + "/";
    }
}
