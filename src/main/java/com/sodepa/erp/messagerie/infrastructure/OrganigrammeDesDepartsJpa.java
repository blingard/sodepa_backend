package com.sodepa.erp.messagerie.infrastructure;

import com.sodepa.erp.messagerie.application.OrganigrammeDesDeparts;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Les affectations et les comptes, lus en base pour les départs. */
@Component
@RequiredArgsConstructor
public class OrganigrammeDesDepartsJpa implements OrganigrammeDesDeparts {

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Douala");

    /** Titulaire d'abord, puis la prise de fonction la plus récente. */
    private static final Comparator<AffectationPosteEntity> PRIORITE = Comparator
            .comparing((AffectationPosteEntity a) -> a.getTypeAffectation() != TypeAffectation.TITULAIRE)
            .thenComparing(AffectationPosteEntity::getDateDebut, Comparator.nullsLast(Comparator.reverseOrder()));

    private final AffectationPosteRepository affectations;
    private final PosteRepository postes;
    private final UserRepository utilisateurs;

    @Override
    @Transactional(readOnly = true)
    public List<UUID> postesAuDepart(UUID utilisateurId) {
        List<AffectationPosteEntity> toutes = affectations.findByEmployeUtilisateurId(utilisateurId);
        LocalDate aujourdhui = LocalDate.now(FUSEAU);
        List<UUID> enCours = toutes.stream()
                .filter(a -> enCours(a, aujourdhui))
                .sorted(PRIORITE)
                .map(a -> a.getPoste().getId())
                .distinct()
                .toList();
        if (!enCours.isEmpty()) {
            return enCours;
        }
        // Sinon les dernières closes : celles qui ont pris fin le plus tard, le même jour.
        List<AffectationPosteEntity> finies = toutes.stream()
                .filter(a -> !enCours(a, aujourdhui))
                .filter(a -> a.getDateDebut() == null || !a.getDateDebut().isAfter(aujourdhui))
                .toList();
        LocalDate derniere = finies.stream().map(OrganigrammeDesDepartsJpa::fin)
                .max(Comparator.naturalOrder()).orElse(null);
        return finies.stream()
                .filter(a -> Objects.equals(fin(a), derniere))
                .sorted(PRIORITE)
                .map(a -> a.getPoste().getId())
                .distinct()
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Occupant> occupants(UUID posteId) {
        if (posteId == null) {
            return List.of();
        }
        LocalDate aujourdhui = LocalDate.now(FUSEAU);
        Set<UUID> vus = new LinkedHashSet<>();
        return affectations.findByPosteIdAndStatut(posteId, StatutAffectation.ACTIF).stream()
                .filter(a -> enCours(a, aujourdhui))
                .sorted(PRIORITE)
                .filter(a -> a.getEmploye() != null && a.getEmploye().getUtilisateur() != null
                        && a.getEmploye().getUtilisateur().isActif())
                .filter(a -> vus.add(a.getEmploye().getUtilisateur().getId()))
                .map(a -> new Occupant(a.getEmploye().getUtilisateur().getId(),
                        a.getTypeAffectation() == TypeAffectation.TITULAIRE))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public String libelle(UUID posteId) {
        if (posteId == null) {
            return null;
        }
        return postes.findById(posteId)
                .map(p -> p.getCodePoste() != null ? p.getIntitule() + " (" + p.getCodePoste() + ")" : p.getIntitule())
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> actifs(Collection<UUID> utilisateurIds) {
        if (utilisateurIds.isEmpty()) {
            return Set.of();
        }
        return utilisateurs.findAllById(utilisateurIds).stream()
                .filter(UtilisateurEntity::isActif)
                .map(UtilisateurEntity::getId)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static boolean enCours(AffectationPosteEntity a, LocalDate jour) {
        return a.getStatut() == StatutAffectation.ACTIF
                && (a.getDateDebut() == null || !a.getDateDebut().isAfter(jour))
                && (a.getDateFin() == null || !a.getDateFin().isBefore(jour));
    }

    /** Fin d'une affectation close : sa date de fin, sinon son début. */
    private static LocalDate fin(AffectationPosteEntity a) {
        return a.getDateFin() != null ? a.getDateFin() : a.getDateDebut() != null ? a.getDateDebut() : LocalDate.MIN;
    }
}
