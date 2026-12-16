package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.VuesDiscussions.Consultation;
import com.sodepa.erp.discussions.application.VuesDiscussions.Contenu;
import com.sodepa.erp.discussions.application.VuesDiscussions.DiscussionConsultable;
import com.sodepa.erp.discussions.application.VuesDiscussions.Page;
import com.sodepa.erp.discussions.infrastructure.ConsultationEntity;
import com.sodepa.erp.discussions.infrastructure.ConsultationRepository;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity;
import com.sodepa.erp.discussions.infrastructure.DiscussionRepository;
import com.sodepa.erp.discussions.infrastructure.MessageRepository;
import com.sodepa.erp.discussions.infrastructure.ParticipantEntity;
import com.sodepa.erp.discussions.infrastructure.ParticipantRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ouvrir une discussion sans y participer : réservé à
 * {@code DISCUSSIONS_CONSULTER}, avec un motif, pour une heure. Le motif, la
 * personne et la date se gardent, et ne se modifient ni ne s'effacent.
 */
@Service
@RequiredArgsConstructor
public class ConsultationsSurMotif {

    static final Duration DUREE = Duration.ofHours(1);
    static final int MOTIF_MIN = 10;
    static final int MOTIF_MAX = 500;

    private final DiscussionRepository discussions;
    private final ParticipantRepository participants;
    private final ConsultationRepository consultations;
    private final MessageRepository messages;
    private final LectureDiscussions lecture;
    private final UnitesDesComptes unites;
    private final UtilsService utilsService;

    /** Les discussions d'une personne, même quittées si elle y a écrit, sans rien de leur contenu. */
    @Transactional(readOnly = true)
    public List<DiscussionConsultable> discussionsDe(UUID compte) {
        utilsService.hasPermission(Permissions.DISCUSSIONS_CONSULTER);
        Set<UUID> ids = participants.findByUtilisateurId(compte).stream().map(ParticipantEntity::getDiscussionId)
                .collect(Collectors.toCollection(HashSet::new));
        ids.addAll(unites.duCompte(compte).keySet());
        ids.addAll(messages.discussionsOuAEcrit(compte));
        List<DiscussionEntity> trouvees = discussions.findAllById(ids).stream()
                .filter(d -> d.getDernierNumero() > 0)
                .sorted(Comparator.comparing(DiscussionEntity::getDernierMessageLe).reversed()).toList();
        Map<UUID, String> titres = lecture.titres(trouvees, compte);
        return trouvees.stream().map(d -> new DiscussionConsultable(d.getId(), d.getType(), titres.get(d.getId()),
                lecture.noms(lecture.membres(d)).values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(),
                d.getDernierNumero(), d.getDernierMessageLe())).toList();
    }

    @Transactional
    public Consultation ouvrir(UUID discussionId, String motif) {
        utilsService.hasPermission(Permissions.DISCUSSIONS_CONSULTER);
        String propre = motif == null ? "" : motif.strip();
        if (propre.length() < MOTIF_MIN || propre.length() > MOTIF_MAX) {
            throw new RequeteInvalideException("Donnez un motif de " + MOTIF_MIN + " à " + MOTIF_MAX + " caractères.");
        }
        if (!discussions.existsById(discussionId)) {
            throw new RessourceIntrouvableException("Cette discussion n'existe pas.");
        }
        Instant maintenant = Instant.now();
        return vues(List.of(consultations.save(ConsultationEntity.builder().id(UUID.randomUUID())
                .discussionId(discussionId).consultePar(moi()).motif(propre).dateOuverture(maintenant)
                .expireLe(maintenant.plus(DUREE)).build()))).getFirst();
    }

    @Transactional(readOnly = true)
    public Page messages(UUID consultationId, Long avant, int taille) {
        return lecture.page(enCours(consultationId).getDiscussionId(), 0, avant, taille, null);
    }

    @Transactional(readOnly = true)
    public Contenu fichier(UUID consultationId, UUID fichierId) {
        return lecture.fichier(enCours(consultationId).getDiscussionId(), 0, fichierId);
    }

    /** Les deux cents dernières consultations : qui, quand, quelle discussion, pourquoi. */
    @Transactional(readOnly = true)
    public List<Consultation> journal() {
        utilsService.hasPermission(Permissions.DISCUSSIONS_CONSULTER);
        return vues(consultations.findTop200ByOrderByDateOuvertureDesc());
    }

    private ConsultationEntity enCours(UUID id) {
        utilsService.hasPermission(Permissions.DISCUSSIONS_CONSULTER);
        UUID moi = moi();
        ConsultationEntity consultation = consultations.findById(id).filter(c -> c.getConsultePar().equals(moi))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette consultation n'existe pas."));
        if (consultation.getExpireLe().isBefore(Instant.now())) {
            throw new AccesRefuseException("Cette consultation est terminée : rouvrez la discussion avec un motif.");
        }
        return consultation;
    }

    private List<Consultation> vues(List<ConsultationEntity> liste) {
        Map<UUID, String> titres = lecture.titres(discussions.findAllById(liste.stream()
                .map(ConsultationEntity::getDiscussionId).collect(Collectors.toSet())), null);
        Map<UUID, String> noms = lecture.noms(liste.stream().map(ConsultationEntity::getConsultePar).toList());
        return liste.stream().map(c -> new Consultation(c.getId(), c.getDiscussionId(),
                titres.getOrDefault(c.getDiscussionId(), ""), noms.getOrDefault(c.getConsultePar(), ""), c.getMotif(),
                c.getDateOuverture(), c.getExpireLe())).toList();
    }

    private UUID moi() {
        return UUID.fromString(utilsService.getCurrentUserData().userId());
    }
}
