package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.AnnoncesReunions.Invites;
import com.sodepa.erp.discussions.application.VuesDiscussions.Invite;
import com.sodepa.erp.discussions.application.VuesDiscussions.InviteExterne;
import com.sodepa.erp.discussions.application.VuesDiscussions.Reunion;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity.Type;
import com.sodepa.erp.discussions.infrastructure.DiscussionRepository;
import com.sodepa.erp.discussions.infrastructure.InviteExterneEntity;
import com.sodepa.erp.discussions.infrastructure.InviteExterneRepository;
import com.sodepa.erp.discussions.infrastructure.ParticipantEntity;
import com.sodepa.erp.discussions.infrastructure.ParticipantEntity.Reponse;
import com.sodepa.erp.discussions.infrastructure.ParticipantRepository;
import com.sodepa.erp.discussions.infrastructure.ReunionEntity;
import com.sodepa.erp.discussions.infrastructure.ReunionRepository;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Les réunions planifiées de la personne connectée : celles qu'elle organise et
 * celles où elle est invitée. On y entre par l'appel de leur discussion.
 */
@Service
@RequiredArgsConstructor
public class MesReunions {

    /** Le rappel part ce temps avant le début. */
    static final Duration RAPPEL = Duration.ofMinutes(15);
    static final int SUJET_MAX = 100;
    static final int DESCRIPTION_MAX = 2000;
    static final int MOTIF_MAX = 500;
    private static final Duration DUREE_MAX = Duration.ofHours(12);
    private static final Duration PERIODE_MAX = Duration.ofDays(400);

    private final ReunionRepository reunions;
    private final DiscussionRepository depot;
    private final ParticipantRepository participants;
    private final InviteExterneRepository depotExternes;
    private final InvitesExternes externes;
    private final MesDiscussions discussions;
    private final MesAppels appels;
    private final LectureDiscussions lecture;
    private final AnnoncesReunions annonces;
    private final SignauxTempsReel signaux;

    /**
     * Ce qu'on saisit pour planifier ou modifier une réunion ; {@code invites} ne compte pas l'organisateur,
     * {@code externes} sont des personnes sans compte.
     */
    public record Demande(String sujet, String description, Instant debut, Instant fin, List<UUID> invites,
                          List<InvitesExternes.Saisie> externes) {
    }

    /** Mes réunions qui touchent cette période, annulées comprises. */
    @Transactional(readOnly = true)
    public List<Reunion> lister(Instant du, Instant au) {
        if (!du.isBefore(au) || Duration.between(du, au).compareTo(PERIODE_MAX) > 0) {
            throw new RequeteInvalideException("Choisissez une période de " + PERIODE_MAX.toDays() + " jours au plus.");
        }
        UUID moi = discussions.moi();
        return vues(reunions.duCompte(moi, du, au), moi);
    }

    @Transactional
    public Reunion planifier(Demande demande) {
        String sujet = sujetValide(demande.sujet());
        String description = texteValide(demande.description(), DESCRIPTION_MAX, "La description");
        Instant debut = minute(demande.debut());
        Instant fin = minute(demande.fin());
        verifierHoraire(debut, fin);
        UUID moi = discussions.moi();
        Map<String, String> externesVoulus = InvitesExternes.valides(demande.externes());
        Set<UUID> voulus = voulus(demande, moi, externesVoulus);
        DiscussionEntity discussion = discussions.creer(Type.REUNION, sujet, voulus);
        ReunionEntity reunion = reunions.saveAndFlush(ReunionEntity.builder().discussionId(discussion.getId())
                .organisateurId(moi).description(description).debut(debut).fin(fin).rappelLe(rappelInutile(debut))
                .build());
        annonces.invitation(reunion, sujet,
                new Invites(voulus, externes.definir(discussion.getId(), externesVoulus).ajoutes()));
        prevenir(lecture.membres(discussion));
        return vue(reunion, moi);
    }

    /**
     * Change le sujet, l'horaire ou les invités. Déplacée, la réunion redemande
     * une réponse à chacun ; un simple ajout de personnes ne dérange pas les autres.
     */
    @Transactional
    public Reunion modifier(UUID id, Demande demande) {
        UUID moi = discussions.moi();
        ReunionEntity reunion = organisee(id, moi);
        DiscussionEntity discussion = discussions.retenir(id);
        String sujet = sujetValide(demande.sujet());
        String description = texteValide(demande.description(), DESCRIPTION_MAX, "La description");
        Instant debut = minute(demande.debut());
        Instant fin = minute(demande.fin());
        boolean deplacee = !debut.equals(reunion.getDebut()) || !fin.equals(reunion.getFin());
        boolean modifiee = deplacee || !sujet.equals(discussion.getNom())
                || !Objects.equals(description, reunion.getDescription());
        if (deplacee) {
            verifierHoraire(debut, fin);
        }
        Set<UUID> avant = lecture.membres(discussion);
        Map<String, String> externesVoulus = InvitesExternes.valides(demande.externes());
        Set<UUID> voulus = voulus(demande, moi, externesVoulus);

        Set<UUID> retires = sauf(avant, moi);
        retires.removeAll(voulus);
        InvitesExternes.Changement changement = externes.definir(id, externesVoulus);
        // Annoncé avec l'horaire qu'ils connaissent.
        annonces.retrait(reunion, discussion.getNom(), new Invites(retires, changement.retires()));
        retires.forEach(compte -> discussions.exclure(discussion, compte));
        discussion.setNom(sujet);
        reunion.setDescription(description);
        if (deplacee) {
            reunion.setDebut(debut);
            reunion.setFin(fin);
            reunion.setRappelLe(rappelInutile(debut));
            participants.findByDiscussionIdOrderByDateAjoutAscIdAsc(id).forEach(p -> p.setReponse(null));
            externes.oublierLesDecisions(id);
        }
        if (modifiee) {
            reunion.setVersion(reunion.getVersion() + 1);
        }
        reunions.flush();
        Set<UUID> ajoutes = discussions.inviter(discussion, voulus);
        Set<UUID> restants = sauf(avant, moi);
        restants.retainAll(voulus);
        annonces.invitation(reunion, sujet, new Invites(ajoutes, changement.ajoutes()));
        if (modifiee) {
            annonces.modification(reunion, sujet, new Invites(restants, changement.restants()), deplacee);
        }
        Set<UUID> tous = new HashSet<>(avant);
        tous.addAll(ajoutes);
        prevenir(tous);
        return vue(reunion, moi);
    }

    @Transactional
    public Reunion annuler(UUID id, String motif) {
        UUID moi = discussions.moi();
        ReunionEntity reunion = organisee(id, moi);
        DiscussionEntity discussion = discussions.retenir(id);
        reunion.setMotifAnnulation(texteValide(motif, MOTIF_MAX, "Le motif"));
        reunion.setAnnuleeLe(Instant.now());
        reunion.setVersion(reunion.getVersion() + 1);
        appels.terminer(id);
        Set<UUID> membres = lecture.membres(discussion);
        annonces.annulation(reunion, discussion.getNom(), new Invites(sauf(membres, moi), externes.de(id)));
        prevenir(membres);
        return vue(reunion, moi);
    }

    /** J'accepte ou je refuse l'invitation ; la réponse se change jusqu'à la fin de la réunion. */
    @Transactional
    public Reunion repondre(UUID id, Reponse reponse) {
        if (reponse == null) {
            throw new RequeteInvalideException("Acceptez ou refusez l'invitation.");
        }
        UUID moi = discussions.moi();
        ReunionEntity reunion = ouverte(id, moi);
        if (reunion.getOrganisateurId().equals(moi)) {
            throw new ConflitMetierException("Vous organisez cette réunion : annulez-la si vous ne pouvez pas y être.");
        }
        ParticipantEntity participation = participants.findByDiscussionIdAndUtilisateurId(id, moi).orElseThrow();
        if (participation.getReponse() != reponse) {
            participation.setReponse(reponse);
            DiscussionEntity discussion = depot.findById(id).orElseThrow();
            if (reponse == Reponse.REFUSEE) {
                annonces.refus(reunion, discussion.getNom(), moi);
            }
            participants.flush();
            prevenir(lecture.membres(discussion));
        }
        return vue(reunion, moi);
    }

    /** J'organise la réunion : je fais entrer cet invité externe, ou je le refuse, même s'il est déjà entré. */
    @Transactional
    public Reunion decider(UUID id, UUID externe, boolean admis) {
        UUID moi = discussions.moi();
        // Sans regarder l'heure : une réunion qui déborde accueille encore.
        ReunionEntity reunion = maintenue(id, moi);
        if (!reunion.getOrganisateurId().equals(moi)) {
            throw new AccesRefuseException("Seul l'organisateur fait entrer les invités externes.");
        }
        externes.decider(reunion, externe, admis);
        return vue(reunion, moi);
    }

    /** Rappelle les réunions qui commencent bientôt à ceux qui ne les ont pas refusées. */
    @Scheduled(fixedDelayString = "${sodepa.reunions.delai-verification-ms:30000}", initialDelay = 30_000)
    @SchedulerLock(name = "reunionsRappels", lockAtMostFor = "PT5M", lockAtLeastFor = "PT5S")
    @Transactional
    public void rappeler() {
        Instant maintenant = Instant.now();
        for (ReunionEntity reunion : reunions.findByAnnuleeLeIsNullAndRappelLeIsNullAndDebutBetween(maintenant,
                maintenant.plus(RAPPEL))) {
            reunion.setRappelLe(maintenant);
            Set<UUID> attendus = participants.findByDiscussionIdOrderByDateAjoutAscIdAsc(reunion.getDiscussionId())
                    .stream().filter(p -> p.getReponse() != Reponse.REFUSEE).map(ParticipantEntity::getUtilisateurId)
                    .collect(Collectors.toSet());
            depot.findById(reunion.getDiscussionId())
                    .ifPresent(d -> annonces.rappel(reunion, d.getNom(),
                            new Invites(attendus, externes.de(reunion.getDiscussionId()))));
            prevenir(attendus);
        }
    }

    // ---- Règles ---------------------------------------------------------------------------------------------

    /** Une réunion où je suis, ni annulée ni terminée. */
    private ReunionEntity ouverte(UUID id, UUID moi) {
        ReunionEntity reunion = maintenue(id, moi);
        if (!reunion.getFin().isAfter(Instant.now())) {
            throw new ConflitMetierException("Cette réunion est terminée.");
        }
        return reunion;
    }

    /** Une réunion où je suis, et qui n'est pas annulée. */
    private ReunionEntity maintenue(UUID id, UUID moi) {
        ReunionEntity reunion = reunions.findById(id)
                .filter(r -> participants.findByDiscussionIdAndUtilisateurId(id, moi).isPresent())
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Cette réunion n'existe pas ou vous n'y êtes pas invité."));
        if (reunion.getAnnuleeLe() != null) {
            throw new ConflitMetierException("Cette réunion est annulée.");
        }
        return reunion;
    }

    private ReunionEntity organisee(UUID id, UUID moi) {
        ReunionEntity reunion = ouverte(id, moi);
        if (!reunion.getOrganisateurId().equals(moi)) {
            throw new AccesRefuseException("Seul l'organisateur peut modifier ou annuler la réunion.");
        }
        return reunion;
    }

    private static Set<UUID> voulus(Demande demande, UUID moi, Map<String, String> externes) {
        Set<UUID> voulus = sauf(demande.invites() == null ? List.of() : demande.invites(), moi);
        if (voulus.isEmpty() && externes.isEmpty()) {
            throw new RequeteInvalideException("Choisissez au moins une personne.");
        }
        return voulus;
    }

    private static void verifierHoraire(Instant debut, Instant fin) {
        if (!debut.isAfter(Instant.now())) {
            throw new RequeteInvalideException("Choisissez un début à venir.");
        }
        if (!fin.isAfter(debut) || Duration.between(debut, fin).compareTo(DUREE_MAX) > 0) {
            throw new RequeteInvalideException(
                    "Une réunion finit après son début et dure au plus " + DUREE_MAX.toHours() + " heures.");
        }
    }

    private static Instant minute(Instant instant) {
        if (instant == null) {
            throw new RequeteInvalideException("Indiquez le début et la fin de la réunion.");
        }
        return instant.truncatedTo(ChronoUnit.MINUTES);
    }

    /** L'annonce qui part maintenant tient lieu de rappel si la réunion commence bientôt. */
    private static Instant rappelInutile(Instant debut) {
        Instant maintenant = Instant.now();
        return debut.isAfter(maintenant.plus(RAPPEL)) ? null : maintenant;
    }

    private static String sujetValide(String sujet) {
        String propre = sujet == null ? "" : sujet.replaceAll("\\p{Cntrl}+", " ").strip();
        if (propre.isEmpty() || propre.length() > SUJET_MAX) {
            throw new RequeteInvalideException("Donnez à la réunion un sujet de " + SUJET_MAX + " caractères au plus.");
        }
        return propre;
    }

    private static String texteValide(String texte, int max, String quoi) {
        String propre = texte == null ? "" : texte.replace("\0", "").strip();
        if (propre.length() > max) {
            throw new RequeteInvalideException(quoi + " compte au plus " + max + " caractères.");
        }
        return propre.isEmpty() ? null : propre;
    }

    // ---- Outils ---------------------------------------------------------------------------------------------

    private static Set<UUID> sauf(Collection<UUID> comptes, UUID moi) {
        Set<UUID> autres = new HashSet<>(comptes);
        autres.remove(moi);
        return autres;
    }

    private void prevenir(Collection<UUID> comptes) {
        comptes.forEach(c -> signaux.prevenir(Sujet.REUNIONS, c));
    }

    private Reunion vue(ReunionEntity reunion, UUID moi) {
        return vues(List.of(reunion), moi).getFirst();
    }

    private List<Reunion> vues(List<ReunionEntity> trouvees, UUID moi) {
        if (trouvees.isEmpty()) {
            return List.of();
        }
        Set<UUID> ids = trouvees.stream().map(ReunionEntity::getDiscussionId).collect(Collectors.toSet());
        Map<UUID, DiscussionEntity> parId = depot.findAllById(ids).stream()
                .collect(Collectors.toMap(DiscussionEntity::getId, Function.identity()));
        Map<UUID, List<ParticipantEntity>> presents = participants.findByDiscussionIdIn(ids).stream()
                .collect(Collectors.groupingBy(ParticipantEntity::getDiscussionId));
        Map<UUID, String> noms = lecture.noms(presents.values().stream().flatMap(List::stream)
                .map(ParticipantEntity::getUtilisateurId).toList());
        Map<UUID, List<InviteExterneEntity>> sansCompte = depotExternes.findByReunionIdInOrderByNomAscIdAsc(ids)
                .stream().collect(Collectors.groupingBy(InviteExterneEntity::getReunionId));
        Instant maintenant = Instant.now();
        return trouvees.stream().map(r -> {
            List<ParticipantEntity> siens = presents.getOrDefault(r.getDiscussionId(), List.of());
            return new Reunion(r.getDiscussionId(), parId.get(r.getDiscussionId()).getNom(), r.getDescription(),
                    r.getDebut(), r.getFin(), noms.getOrDefault(r.getOrganisateurId(), ""),
                    r.getOrganisateurId().equals(moi),
                    siens.stream().filter(p -> p.getUtilisateurId().equals(moi)).map(ParticipantEntity::getReponse)
                            .filter(Objects::nonNull).findFirst().orElse(null),
                    r.getAnnuleeLe(), r.getMotifAnnulation(),
                    siens.stream().filter(p -> !p.getUtilisateurId().equals(r.getOrganisateurId()))
                            .map(p -> new Invite(p.getUtilisateurId(), noms.getOrDefault(p.getUtilisateurId(), ""),
                                    p.getReponse()))
                            .sorted(Comparator.comparing(Invite::nom, String.CASE_INSENSITIVE_ORDER)).toList(),
                    sansCompte.getOrDefault(r.getDiscussionId(), List.of()).stream()
                            .map(e -> r.getOrganisateurId().equals(moi)
                                    ? new InviteExterne(e.getId(), e.getNom(), e.getEmail(),
                                    InvitesExternes.etat(e, maintenant), annonces.lien(e))
                                    : new InviteExterne(e.getId(), e.getNom(), null, null, null)).toList());
        }).toList();
    }
}
