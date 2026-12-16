package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.VuesDiscussions.AppelEnCours;
import com.sodepa.erp.discussions.application.VuesDiscussions.Entree;
import com.sodepa.erp.discussions.infrastructure.AppelEntity;
import com.sodepa.erp.discussions.infrastructure.AppelRepository;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity.Type;
import com.sodepa.erp.discussions.infrastructure.DiscussionRepository;
import com.sodepa.erp.discussions.infrastructure.InviteExterneEntity;
import com.sodepa.erp.discussions.infrastructure.InviteExterneRepository;
import com.sodepa.erp.discussions.infrastructure.MessageEntity;
import com.sodepa.erp.discussions.infrastructure.ReunionRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Les appels audio et vidéo d'une discussion.
 *
 * <p>Qui participe à la discussion peut appeler et rejoindre. L'ERP ouvre la
 * salle et délivre un jeton nominatif ; les arrivées, les départs et la fin
 * viennent du serveur vidéo, qui les annonce.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MesAppels {

    private final MesDiscussions discussions;
    private final DiscussionRepository depot;
    private final AppelRepository appels;
    private final ReunionRepository reunions;
    private final InviteExterneRepository externes;
    private final LectureDiscussions lecture;
    private final Visio visio;
    private final SignauxTempsReel signaux;
    private final Enregistrements enregistrements;

    /** Rejoint l'appel en cours de cette discussion, ou en lance un. */
    @Transactional
    public Entree rejoindre(UUID discussionId, boolean video) {
        DiscussionEntity discussion = discussions.retenir(discussionId);
        UUID moi = discussions.moi();
        if (reunions.existsByDiscussionIdAndAnnuleeLeIsNotNull(discussionId)) {
            throw new ConflitMetierException("Cette réunion est annulée.");
        }
        AppelEntity appel = appels.findByDiscussionIdAndFinIsNull(discussionId).orElse(null);
        if (appel != null && !visio.ouvertes(Set.of(appel.getId())).contains(appel.getId())) {
            // Salle perdue sans que sa fin ait été annoncée (serveur vidéo redémarré).
            clore(appel);
            appels.flush();
            appel = null;
        }
        if (appel == null) {
            appel = appels.saveAndFlush(AppelEntity.builder().id(UUID.randomUUID()).discussionId(discussionId)
                    .lancePar(moi).video(video).debut(Instant.now()).build());
            visio.ouvrirSalle(appel.getId());
            discussions.publier(discussion, moi, MessageEntity.builder().id(UUID.randomUUID())
                    .appelId(appel.getId()).build(), List.of());
            prevenir(discussion);
        }
        return new Entree(appel.getId(), discussionId, discussion.getType(), lecture.titres(List.of(discussion), moi).get(discussionId),
                appel.isVideo(), visio.adresse(),
                visio.jeton(appel.getId(), moi, lecture.noms(List.of(moi)).getOrDefault(moi, ""), false),
                reunions.existsByDiscussionIdAndOrganisateurId(discussionId, moi),
                enregistrements.enCours(appel.getId()));
    }

    /** Les appels en cours dans mes discussions. */
    @Transactional(readOnly = true)
    public List<AppelEnCours> enCours() {
        UUID moi = discussions.moi();
        Map<UUID, DiscussionEntity> miennes = discussions.miennes();
        List<AppelEntity> trouves = miennes.isEmpty() ? List.of()
                : appels.findByDiscussionIdInAndFinIsNullOrderByDebutDesc(miennes.keySet());
        if (trouves.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> titres = lecture.titres(trouves.stream().map(a -> miennes.get(a.getDiscussionId())).toList(), moi);
        Map<UUID, String> noms = lecture.noms(trouves.stream().map(AppelEntity::getLancePar).toList());
        Instant maintenant = Instant.now();
        return trouves.stream().map(a -> new AppelEnCours(a.getId(), a.getDiscussionId(),
                titres.get(a.getDiscussionId()), miennes.get(a.getDiscussionId()).getType(), a.isVideo(),
                noms.getOrDefault(a.getLancePar(), ""), a.getLancePar().equals(moi),
                Math.max(0, Duration.between(a.getDebut(), maintenant).toSeconds()))).toList();
    }

    /** Refuse un appel à deux, ce qui y met fin. Dans un groupe, les autres continuent : il n'y a rien à faire. */
    @Transactional
    public void refuser(UUID discussionId) {
        DiscussionEntity discussion = discussions.retenir(discussionId);
        if (discussion.getType() == Type.PRIVEE) {
            appels.findByDiscussionIdAndFinIsNull(discussionId).filter(a -> a.getReponduLe() == null)
                    .ifPresent(this::clore);
        }
    }

    /** Une annonce du serveur vidéo, dont la signature est vérifiée avant tout. */
    @Transactional
    public void annonce(byte[] corps, String signature) {
        visio.lire(corps, signature).ifPresent(annonce -> {
            if (annonce.type() == Visio.TypeAnnonce.MICRO || annonce.type() == Visio.TypeAnnonce.CAPTURE) {
                // Une capture finit le plus souvent après l'appel.
                enregistrements.suivre(annonce.salle());
                return;
            }
            appels.findById(annonce.salle()).filter(a -> a.getFin() == null).ifPresent(appel -> {
                switch (annonce.type()) {
                    case ARRIVEE -> arrivee(appel, annonce.compte());
                    case DEPART -> depart(appel);
                    default -> clore(appel);
                }
            });
        });
    }

    private void arrivee(AppelEntity appel, UUID compte) {
        if (appel.getReponduLe() == null && !compte.equals(appel.getLancePar())) {
            appel.setReponduLe(Instant.now());
            depot.findById(appel.getDiscussionId()).ifPresent(this::prevenir);
        }
    }

    /** À deux, l'appel finit quand l'un raccroche ; à plusieurs, quand le serveur vidéo ferme la salle vide. */
    private void depart(AppelEntity appel) {
        if (depot.findById(appel.getDiscussionId()).filter(d -> d.getType() == Type.PRIVEE).isPresent()) {
            clore(appel);
        }
    }

    /** Met fin à l'appel en cours de cette discussion, s'il y en a un. */
    void terminer(UUID discussionId) {
        appels.findByDiscussionIdAndFinIsNull(discussionId).ifPresent(this::clore);
    }

    private void clore(AppelEntity appel) {
        appel.setFin(Instant.now());
        MesDiscussions.aLaFin(TransactionSynchronization.STATUS_COMMITTED, () -> visio.fermerSalle(appel.getId()));
        depot.findById(appel.getDiscussionId()).ifPresent(this::prevenir);
    }

    private void prevenir(DiscussionEntity discussion) {
        lecture.membres(discussion).forEach(c -> {
            signaux.prevenir(Sujet.APPELS, c);
            signaux.prevenir(Sujet.DISCUSSIONS, c);
        });
    }

    /**
     * Clôt les appels dont la salle n'existe plus : une annonce de fin a pu se perdre. Clôt aussi ceux où ne
     * restent que des invités externes : la salle de la SODEPA ne leur sert pas sans elle.
     */
    @Scheduled(fixedDelayString = "${sodepa.visio.delai-verification-ms:60000}", initialDelay = 60_000)
    @SchedulerLock(name = "visioAppelsPerdus", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    @Transactional
    public void cloreLesAppelsPerdus() {
        Map<UUID, AppelEntity> anciens = appels.findByFinIsNullAndDebutBefore(Instant.now().minusSeconds(60)).stream()
                .collect(Collectors.toMap(AppelEntity::getId, a -> a));
        if (anciens.isEmpty()) {
            return;
        }
        try {
            Set<UUID> ouvertes = visio.ouvertes(anciens.keySet());
            anciens.values().stream().filter(a -> !ouvertes.contains(a.getId()) || externesSeuls(a))
                    .forEach(this::clore);
        } catch (ServiceIndisponibleException e) {
            log.debug("Serveur vidéo injoignable : appels en cours non vérifiés.");
        }
    }

    private boolean externesSeuls(AppelEntity appel) {
        Set<UUID> invites = externes.findByReunionIdInOrderByNomAscIdAsc(List.of(appel.getDiscussionId())).stream()
                .map(InviteExterneEntity::getId).collect(Collectors.toSet());
        if (invites.isEmpty()) {
            return false;
        }
        Set<UUID> presents = visio.presents(appel.getId());
        return !presents.isEmpty() && invites.containsAll(presents);
    }
}
