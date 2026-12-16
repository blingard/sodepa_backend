package com.sodepa.erp.discussions.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.discussions.application.ArchivesReunions.Dossier;
import com.sodepa.erp.discussions.application.Transcripteur.Phrase;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity;
import com.sodepa.erp.discussions.infrastructure.DiscussionRepository;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity.Etat;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity.Texte;
import com.sodepa.erp.discussions.infrastructure.EnregistrementRepository;
import com.sodepa.erp.discussions.infrastructure.ReunionEntity;
import com.sodepa.erp.discussions.infrastructure.ReunionRepository;
import com.sodepa.erp.discussions.infrastructure.SonEntity;
import com.sodepa.erp.discussions.infrastructure.SonRepository;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Ce qui suit un enregistrement : ranger la vidéo dans la GED, puis mettre les
 * paroles en texte. Ces travaux durent de quelques secondes à quelques heures :
 * ils tournent à part, un de chaque sorte à la fois, et reprennent après un arrêt
 * du serveur.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TravauxEnregistrements {

    /** Sans signe pendant ce temps, qui tenait le travail est arrêté : un autre le reprend. C'est aussi l'attente entre deux essais. */
    static final Duration PEREMPTION = Duration.ofMinutes(5);
    static final int ESSAIS_VIDEO = 10;
    static final int ESSAIS_TEXTE = 3;

    private static final ObjectMapper JSON = new ObjectMapper();

    private final EnregistrementRepository depot;
    private final SonRepository sons;
    private final ReunionRepository reunions;
    private final DiscussionRepository discussions;
    private final LectureDiscussions lecture;
    private final DepotEnregistrements fichiers;
    private final ArchivesReunions archives;
    private final Transcripteur transcripteur;
    private final AnnoncesReunions annonces;
    private final SignauxTempsReel signaux;
    private final PlatformTransactionManager transactions;

    private volatile UUID videoEnMain;
    private volatile UUID texteEnMain;

    /** Confie à chaque ouvrier libre le prochain travail, et redit que les occupés sont toujours là. */
    @Scheduled(fixedDelayString = "${sodepa.visio.delai-travaux-ms:15000}", initialDelay = 60_000)
    public void avancer() {
        if (videoEnMain != null) {
            dans(() -> depot.garderVideo(videoEnMain, Instant.now()));
        } else {
            videoEnMain = prendre(depot::videosARanger, (id, t) -> depot.prendreVideo(id, t, t.minus(PEREMPTION)));
            lancer("enregistrement-video", videoEnMain, this::rangerVideo, () -> videoEnMain = null);
        }
        if (texteEnMain != null) {
            dans(() -> depot.garderTexte(texteEnMain, Instant.now()));
        } else {
            texteEnMain = prendre(depot::textesAFaire, (id, t) -> depot.prendreTexte(id, t, t.minus(PEREMPTION)));
            lancer("enregistrement-texte", texteEnMain, this::retranscrire, () -> texteEnMain = null);
        }
    }

    private UUID prendre(Function<Instant, List<UUID>> candidats, BiFunction<UUID, Instant, Integer> prise) {
        Instant maintenant = Instant.now();
        for (UUID id : candidats.apply(maintenant.minus(PEREMPTION))) {
            Integer pris = new TransactionTemplate(transactions).execute(t -> prise.apply(id, maintenant));
            if (pris != null && pris == 1) {
                return id;
            }
        }
        return null;
    }

    private static void lancer(String nom, UUID id, Consumer<UUID> travail, Runnable fini) {
        if (id != null) {
            Thread.ofVirtual().name(nom).start(() -> {
                try {
                    travail.accept(id);
                } finally {
                    fini.run();
                }
            });
        }
    }

    // ---- La vidéo -----------------------------------------------------------------------------------------

    void rangerVideo(UUID id) {
        EnregistrementEntity e = depot.findById(id).orElseThrow();
        try {
            UUID document;
            try (InputStream video = fichiers.ouvrir(e.cleVideo())) {
                document = archives.rangerVideo(dossier(e), video, fichiers.taille(e.cleVideo()));
            }
            changer(id, x -> {
                x.setVideoDocumentId(document);
                x.setEtat(Etat.PRET);
            });
            fichiers.supprimer(e.cleVideo());
            annoncer(e, annonces::enregistrementPret);
        } catch (IOException | RuntimeException ex) {
            log.error("Enregistrement {} : vidéo non rangée, essai {} sur {}.", id, e.getVideoEssais(), ESSAIS_VIDEO,
                    ex);
            if (e.getVideoEssais() >= ESSAIS_VIDEO) {
                changer(id, x -> x.setEtat(Etat.ECHEC));
                annoncer(e, (reunion, sujet) -> annonces.enregistrementEchoue(reunion, sujet));
            }
        }
    }

    // ---- Le texte -----------------------------------------------------------------------------------------

    void retranscrire(UUID id) {
        EnregistrementEntity e = depot.findById(id).orElseThrow();
        try {
            List<Retranscription.Intervention> interventions = new ArrayList<>();
            List<SonEntity> gardes = sons.findByEnregistrementId(id).stream()
                    .filter(s -> s.getEtat() == SonEntity.Etat.PRET).toList();
            for (SonEntity son : gardes) {
                long decalage = Duration.between(e.getDebut(), son.getDebut()).toMillis();
                phrases(son).forEach(p -> interventions.add(new Retranscription.Intervention(
                        decalage + p.debut(), decalage + p.fin(), son.getNom(), p.texte())));
            }
            Dossier dossier = dossier(e);
            UUID document = archives.rangerTexte(dossier,
                    Retranscription.docx(dossier.sujet(), e.getDebut(), interventions));
            changer(id, x -> {
                x.setTexteDocumentId(document);
                x.setTexte(Texte.PRET);
            });
            gardes.forEach(son -> {
                fichiers.supprimer(son.cle());
                // Le texte n'est plus que dans la GED, sous ses droits.
                son.setPhrases(null);
            });
            dans(() -> sons.saveAll(gardes));
            annoncer(e, annonces::retranscriptionPrete);
        } catch (ServiceIndisponibleException ex) {
            log.info("Enregistrement {} : service de retranscription injoignable, nouvel essai plus tard.", id);
            changer(id, x -> x.setTexteEssais(x.getTexteEssais() - 1));
        } catch (IOException | RuntimeException ex) {
            log.error("Enregistrement {} : retranscription manquée, essai {} sur {}.", id, e.getTexteEssais(),
                    ESSAIS_TEXTE, ex);
            if (e.getTexteEssais() >= ESSAIS_TEXTE) {
                changer(id, x -> x.setTexte(Texte.ECHEC));
                annoncer(e, annonces::retranscriptionEchouee);
            }
        }
    }

    /** Un son déjà reconnu ne l'est pas deux fois : après un arrêt, le travail reprend où il en était. */
    private List<Phrase> phrases(SonEntity son) throws IOException {
        if (son.getPhrases() == null) {
            List<Phrase> reconnues;
            try (InputStream flux = fichiers.ouvrir(son.cle())) {
                reconnues = transcripteur.transcrire(flux);
            }
            son.setPhrases(ecrire(reconnues));
            dans(() -> sons.save(son));
            return reconnues;
        }
        return JSON.readValue(son.getPhrases(), new TypeReference<>() {
        });
    }

    private static String ecrire(List<Phrase> phrases) {
        try {
            return JSON.writeValueAsString(phrases);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ---- Outils -------------------------------------------------------------------------------------------

    private Dossier dossier(EnregistrementEntity e) {
        return new TransactionTemplate(transactions).execute(t -> {
            ReunionEntity reunion = reunions.findById(e.getReunionId()).orElseThrow();
            DiscussionEntity discussion = discussions.findById(e.getReunionId()).orElseThrow();
            Set<UUID> invites = new HashSet<>(lecture.membres(discussion));
            invites.remove(reunion.getOrganisateurId());
            return new Dossier(e.getId(), e.getReunionId(), discussion.getNom(), e.getDebut(),
                    reunion.getOrganisateurId(), invites);
        });
    }

    private void annoncer(EnregistrementEntity e, java.util.function.BiConsumer<ReunionEntity, String> annonce) {
        dans(() -> {
            ReunionEntity reunion = reunions.findById(e.getReunionId()).orElseThrow();
            DiscussionEntity discussion = discussions.findById(e.getReunionId()).orElseThrow();
            annonce.accept(reunion, discussion.getNom());
            lecture.membres(discussion).forEach(c -> signaux.prevenir(Sujet.REUNIONS, c));
        });
    }

    private void changer(UUID id, Consumer<EnregistrementEntity> changement) {
        dans(() -> depot.findById(id).ifPresent(changement));
    }

    private void dans(Runnable action) {
        new TransactionTemplate(transactions).executeWithoutResult(t -> action.run());
    }
}
