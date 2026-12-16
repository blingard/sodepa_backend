package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.ArchivesReunions.Fichier;
import com.sodepa.erp.discussions.application.Enregistreur.Avancement;
import com.sodepa.erp.discussions.application.Enregistreur.Capture;
import com.sodepa.erp.discussions.application.VuesDiscussions.Enregistrement;
import com.sodepa.erp.discussions.infrastructure.AppelEntity;
import com.sodepa.erp.discussions.infrastructure.AppelRepository;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity;
import com.sodepa.erp.discussions.infrastructure.DiscussionRepository;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity.Etat;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity.Texte;
import com.sodepa.erp.discussions.infrastructure.EnregistrementRepository;
import com.sodepa.erp.discussions.infrastructure.ParticipantRepository;
import com.sodepa.erp.discussions.infrastructure.ReunionEntity;
import com.sodepa.erp.discussions.infrastructure.ReunionRepository;
import com.sodepa.erp.discussions.infrastructure.SonEntity;
import com.sodepa.erp.discussions.infrastructure.SonRepository;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * L'enregistrement des réunions. L'organisateur le lance et l'arrête, depuis la
 * réunion ; l'organisateur et les invités de l'ERP le revoient. Ce qui se passe
 * après la réunion est l'affaire de {@link TravauxEnregistrements}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Enregistrements {

    /** Une capture que le serveur vidéo ne connaît plus après ce temps est perdue. */
    private static final Duration PATIENCE = Duration.ofMinutes(5);
    /** Sur un serveur très occupé, une capture peut ne pas démarrer du premier coup. */
    private static final int LANCEMENTS = 3;

    private final EnregistrementRepository depot;
    private final SonRepository sons;
    private final AppelRepository appels;
    private final ReunionRepository reunions;
    private final ParticipantRepository participants;
    private final DiscussionRepository discussionsDepot;
    private final MesDiscussions discussions;
    private final LectureDiscussions lecture;
    private final Enregistreur enregistreur;
    private final Transcripteur transcripteur;
    private final ArchivesReunions archives;
    private final JetonsLecture jetons;
    private final AnnoncesReunions annonces;
    private final SignauxTempsReel signaux;
    private final PlatformTransactionManager transactions;

    // ---- Pendant la réunion -------------------------------------------------------------------------------

    /** Enregistre la réunion que j'organise, et qui est ouverte. */
    @Transactional
    public Enregistrement demarrer(UUID reunionId) {
        UUID moi = organisateur(reunionId);
        discussions.retenir(reunionId);
        AppelEntity appel = appels.findByDiscussionIdAndFinIsNull(reunionId).orElseThrow(
                () -> new ConflitMetierException("Ouvrez la réunion avant de l'enregistrer."));
        if (depot.existsByAppelIdAndEtat(appel.getId(), Etat.EN_COURS)) {
            throw new ConflitMetierException("Cette réunion est déjà enregistrée.");
        }
        EnregistrementEntity e = EnregistrementEntity.builder().id(UUID.randomUUID()).reunionId(reunionId)
                .appelId(appel.getId()).lancePar(moi).lanceLe(Instant.now()).etat(Etat.EN_COURS).texte(Texte.AUCUN)
                .build();
        filmer(e);
        depot.saveAndFlush(e);
        garderLesSons(e);
        prevenir(reunionId);
        return vue(e);
    }

    private void filmer(EnregistrementEntity e) {
        String capture;
        try {
            capture = enregistreur.filmer(e.getAppelId(), e.cleVideo());
        } catch (ServiceIndisponibleException ex) {
            arreterInconnues(e);
            throw ex;
        }
        // Refusé au dernier moment : ne pas laisser filmer une réunion dont l'ERP n'a pas trace.
        MesDiscussions.aLaFin(TransactionSynchronization.STATUS_ROLLED_BACK, () -> enregistreur.arreter(capture));
        e.setCapture(capture);
        e.setVideoEssais(e.getVideoEssais() + 1);
    }

    /** Sans réponse à temps, la capture a pu partir quand même : personne ne doit être filmé à l'insu de l'ERP. */
    private void arreterInconnues(EnregistrementEntity e) {
        try {
            Set<String> connues = sons.findByEnregistrementId(e.getId()).stream().map(SonEntity::getCapture)
                    .collect(Collectors.toSet());
            enregistreur.captures(e.getAppelId()).forEach((id, capture) -> {
                if (capture.avancement() == Avancement.EN_COURS && !connues.contains(id)) {
                    enregistreur.arreter(id);
                }
            });
        } catch (ServiceIndisponibleException ex) {
            log.warn("Salle {} : captures non vérifiées après un lancement manqué.", e.getAppelId());
        }
    }

    @Transactional
    public void arreter(UUID reunionId) {
        organisateur(reunionId);
        appels.findByDiscussionIdAndFinIsNull(reunionId).ifPresent(appel -> depot.retenirInacheves(appel.getId())
                .stream().filter(e -> e.getEtat() == Etat.EN_COURS).forEach(e -> {
                    // Arrêtée avant d'avoir démarré, une capture se termine en échec : ne pas la relancer.
                    e.setVideoEssais(LANCEMENTS);
                    enregistreur.arreter(e.getCapture());
                }));
    }

    /** Cette réunion est en train d'être enregistrée. */
    boolean enCours(UUID appel) {
        return depot.existsByAppelIdAndEtat(appel, Etat.EN_COURS);
    }

    /**
     * Relève auprès du serveur vidéo où en sont les captures d'une salle : il annonce un micro de plus ou une
     * capture finie, et une vérification régulière rattrape une annonce perdue.
     */
    @Transactional
    public void suivre(UUID salle) {
        List<EnregistrementEntity> inacheves = depot.retenirInacheves(salle);
        if (inacheves.isEmpty()) {
            return;
        }
        Map<String, Capture> captures = enregistreur.captures(salle);
        inacheves.forEach(e -> {
            if (e.getEtat() == Etat.EN_COURS) {
                suivreVideo(e, captures.get(e.getCapture()));
            }
            suivreSons(e, captures);
        });
    }

    private void suivreVideo(EnregistrementEntity e, Capture capture) {
        Avancement avancement = capture != null ? capture.avancement()
                : perdue(e.getLanceLe()) ? Avancement.RATEE : Avancement.EN_COURS;
        switch (avancement) {
            case EN_COURS -> garderLesSons(e);
            case FINIE -> {
                e.setEtat(Etat.A_RANGER);
                e.setVideoEssais(0);
                e.setDebut(Objects.requireNonNullElse(capture.debut(), e.getLanceLe()));
                e.setDureeSecondes(capture.duree().toSeconds());
                e.setTexte(transcripteur.installe() ? Texte.ATTENTE : Texte.AUCUN);
                prevenir(e.getReunionId());
            }
            case RATEE -> {
                if (!relancer(e, capture)) {
                    e.setEtat(Etat.ECHEC);
                    annoncerEchec(e);
                }
            }
        }
    }

    /** Refait une capture qui n'a rien gardé, tant que la réunion dure. */
    private boolean relancer(EnregistrementEntity e, Capture ratee) {
        if (ratee == null || ratee.debut() != null || e.getVideoEssais() >= LANCEMENTS
                || appels.findById(e.getAppelId()).filter(a -> a.getFin() == null).isEmpty()) {
            return false;
        }
        try {
            filmer(e);
            log.warn("Enregistrement {} : capture relancée, essai {} sur {}.", e.getId(), e.getVideoEssais(),
                    LANCEMENTS);
            return true;
        } catch (ServiceIndisponibleException ex) {
            return false;
        }
    }

    private void suivreSons(EnregistrementEntity e, Map<String, Capture> captures) {
        sons.findByEnregistrementId(e.getId()).stream().filter(s -> s.getEtat() == SonEntity.Etat.EN_COURS)
                .forEach(s -> {
                    Capture capture = captures.get(s.getCapture());
                    if (capture == null) {
                        if (perdue(e.getLanceLe())) {
                            s.setEtat(SonEntity.Etat.PERDU);
                        }
                    } else if (capture.avancement() == Avancement.FINIE) {
                        s.setDebut(capture.debut());
                        s.setEtat(capture.debut() == null ? SonEntity.Etat.PERDU : SonEntity.Etat.PRET);
                    } else if (capture.avancement() == Avancement.RATEE) {
                        s.setEtat(SonEntity.Etat.PERDU);
                    } else if (e.getEtat() != Etat.EN_COURS) {
                        enregistreur.arreter(s.getCapture());
                    }
                });
    }

    private static boolean perdue(Instant depuis) {
        return depuis.isBefore(Instant.now().minus(PATIENCE));
    }

    /** Garde à part le son de chaque micro qui ne l'est pas encore. */
    private void garderLesSons(EnregistrementEntity e) {
        try {
            Set<String> connus = sons.findByEnregistrementId(e.getId()).stream().map(SonEntity::getPiste)
                    .collect(Collectors.toSet());
            for (Enregistreur.Micro micro : enregistreur.micros(e.getAppelId())) {
                if (connus.add(micro.piste())) {
                    SonEntity son = SonEntity.builder().id(UUID.randomUUID()).enregistrementId(e.getId())
                            .piste(micro.piste()).nom(micro.nom()).etat(SonEntity.Etat.EN_COURS).build();
                    son.setCapture(enregistreur.garderLeSon(e.getAppelId(), micro.piste(), son.cle()));
                    sons.save(son);
                }
            }
        } catch (ServiceIndisponibleException ex) {
            // La vidéo, elle, continue ; la prochaine vérification réessaie.
            log.warn("Enregistrement {} : un son n'a pas pu être gardé à part.", e.getId());
        }
    }

    @Scheduled(fixedDelayString = "${sodepa.visio.delai-captures-ms:30000}", initialDelay = 45_000)
    @SchedulerLock(name = "visioCaptures", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    public void verifier() {
        TransactionTemplate seule = new TransactionTemplate(transactions);
        for (UUID salle : depot.sallesInachevees()) {
            try {
                seule.executeWithoutResult(t -> suivre(salle));
            } catch (RuntimeException e) {
                log.warn("Enregistrements de la salle {} non vérifiés : {}", salle, e.getMessage());
            }
        }
    }

    // ---- Après la réunion ---------------------------------------------------------------------------------

    /** Les enregistrements d'une réunion où je suis invité, du premier au dernier. */
    @Transactional(readOnly = true)
    public List<Enregistrement> lister(UUID reunionId) {
        invite(reunionId);
        return depot.findByReunionIdOrderByLanceLeAsc(reunionId).stream().map(Enregistrements::vue).toList();
    }

    /** De quoi lire la vidéo pendant quelques heures, dans une page qui ne peut pas présenter ma session. */
    @Transactional
    public String lireVideo(UUID reunionId, UUID id) {
        UUID document = enregistrement(reunionId, id).getVideoDocumentId();
        ouvrir(document);
        return jetons.pour(document);
    }

    /** La retranscription, dans sa dernière version corrigée. */
    @Transactional
    public Fichier lireTexte(UUID reunionId, UUID id) {
        return ouvrir(enregistrement(reunionId, id).getTexteDocumentId());
    }

    /** Recommence une retranscription qui a échoué. */
    @Transactional
    public Enregistrement retranscrire(UUID reunionId, UUID id) {
        organisateur(reunionId);
        EnregistrementEntity e = enregistrement(reunionId, id);
        if (e.getTexte() != Texte.ECHEC) {
            throw new ConflitMetierException("Cette retranscription n'est pas à refaire.");
        }
        e.setTexte(Texte.ATTENTE);
        e.setTexteEssais(0);
        e.setTextePrisLe(null);
        prevenir(reunionId);
        return vue(e);
    }

    private Fichier ouvrir(UUID document) {
        if (document == null) {
            throw new ConflitMetierException("Ce fichier n'est pas encore prêt.");
        }
        return archives.ouvrir(document).orElseThrow(
                () -> new RessourceIntrouvableException("La GED ne garde plus ce fichier."));
    }

    // ---- Règles et outils ---------------------------------------------------------------------------------

    private UUID invite(UUID reunionId) {
        UUID moi = discussions.moi();
        if (!reunions.existsById(reunionId)
                || participants.findByDiscussionIdAndUtilisateurId(reunionId, moi).isEmpty()) {
            throw new RessourceIntrouvableException("Cette réunion n'existe pas ou vous n'y êtes pas invité.");
        }
        return moi;
    }

    private UUID organisateur(UUID reunionId) {
        UUID moi = invite(reunionId);
        ReunionEntity reunion = reunions.findById(reunionId).orElseThrow();
        if (!reunion.getOrganisateurId().equals(moi)) {
            throw new AccesRefuseException("Seul l'organisateur s'occupe de l'enregistrement.");
        }
        return moi;
    }

    private EnregistrementEntity enregistrement(UUID reunionId, UUID id) {
        invite(reunionId);
        return depot.findById(id).filter(e -> e.getReunionId().equals(reunionId))
                .orElseThrow(() -> new RessourceIntrouvableException("Cet enregistrement n'existe pas."));
    }

    private void annoncerEchec(EnregistrementEntity e) {
        ReunionEntity reunion = reunions.findById(e.getReunionId()).orElseThrow();
        annonces.enregistrementEchoue(reunion, sujet(reunion));
        prevenir(e.getReunionId());
    }

    private String sujet(ReunionEntity reunion) {
        return discussionsDepot.findById(reunion.getDiscussionId()).map(DiscussionEntity::getNom).orElse("");
    }

    private void prevenir(UUID reunionId) {
        discussionsDepot.findById(reunionId).ifPresent(
                d -> lecture.membres(d).forEach(c -> signaux.prevenir(Sujet.REUNIONS, c)));
    }

    private static Enregistrement vue(EnregistrementEntity e) {
        return new Enregistrement(e.getId(), e.getLanceLe(), e.getDureeSecondes(), e.getEtat(), e.getTexte(),
                e.getVideoDocumentId(), e.getTexteDocumentId());
    }
}
