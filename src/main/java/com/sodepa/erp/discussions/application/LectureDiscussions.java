package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.VuesDiscussions.Appel;
import com.sodepa.erp.discussions.application.VuesDiscussions.Contenu;
import com.sodepa.erp.discussions.application.VuesDiscussions.Fichier;
import com.sodepa.erp.discussions.application.VuesDiscussions.Message;
import com.sodepa.erp.discussions.application.VuesDiscussions.Page;
import com.sodepa.erp.discussions.infrastructure.AppelEntity;
import com.sodepa.erp.discussions.infrastructure.AppelRepository;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity;
import com.sodepa.erp.discussions.infrastructure.FichierEntity;
import com.sodepa.erp.discussions.infrastructure.FichierRepository;
import com.sodepa.erp.discussions.infrastructure.MessageEntity;
import com.sodepa.erp.discussions.infrastructure.MessageRepository;
import com.sodepa.erp.discussions.infrastructure.ParticipantEntity;
import com.sodepa.erp.discussions.infrastructure.ParticipantRepository;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Met en forme ce que contiennent les discussions, pour leurs participants
 * comme pour une consultation sur motif. <strong>Ne vérifie aucun accès</strong> :
 * l'appelant l'a fait.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class LectureDiscussions {

    static final int TAILLE_PAGE_MAX = 100;

    private final MessageRepository messages;
    private final FichierRepository fichiers;
    private final AppelRepository appels;
    private final ParticipantRepository participants;
    private final UserRepository comptes;
    private final UnitesDesComptes unites;
    private final MinioService stockage;

    /** @param depuis les messages jusqu'à ce numéro ne sont pas montrés */
    Page page(UUID discussion, long depuis, Long avant, int taille, UUID lecteur) {
        int nombre = Math.clamp(taille, 1, TAILLE_PAGE_MAX);
        List<MessageEntity> lus = messages
                .findByDiscussionIdAndNumeroGreaterThanAndNumeroLessThanOrderByNumeroDesc(
                        discussion, depuis, avant == null ? Long.MAX_VALUE : avant, Limit.of(nombre + 1));
        boolean encore = lus.size() > nombre;
        return new Page(vues(lus.subList(0, Math.min(nombre, lus.size())).reversed(), lecteur), encore);
    }

    List<Message> vues(List<MessageEntity> lus, UUID lecteur) {
        Map<UUID, String> noms = noms(lus.stream().map(MessageEntity::getAuteurId).toList());
        Map<UUID, List<Fichier>> joints = lus.isEmpty() ? Map.of()
                : fichiers.findByMessageIdInOrderByNomAsc(lus.stream().map(MessageEntity::getId).toList()).stream()
                .collect(Collectors.groupingBy(FichierEntity::getMessageId, Collectors.mapping(
                        f -> new Fichier(f.getId(), f.getNom(), f.getType(), f.getTaille()), Collectors.toList())));
        Map<UUID, Appel> traces = appels.findAllById(lus.stream().map(MessageEntity::getAppelId)
                .filter(Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(AppelEntity::getId, LectureDiscussions::vue));
        return lus.stream().map(m -> new Message(m.getId(), m.getNumero(), m.getAuteurId(),
                noms.getOrDefault(m.getAuteurId(), ""), m.getAuteurId().equals(lecteur), m.getTexte(),
                m.getDateEnvoi(), m.getModifieLe(), m.getSupprimeLe() != null,
                joints.getOrDefault(m.getId(), List.of()),
                m.getAppelId() == null ? null : traces.get(m.getAppelId()))).toList();
    }

    private static Appel vue(AppelEntity a) {
        boolean repondu = a.getReponduLe() != null;
        return new Appel(a.isVideo(), a.getFin() == null, repondu, a.getFin() == null || !repondu ? null
                : Duration.between(a.getReponduLe(), a.getFin()).toSeconds());
    }

    /** Le contenu d'un fichier de cette discussion, joint à un message visible. */
    Contenu fichier(UUID discussion, long depuis, UUID fichierId) {
        FichierEntity fichier = fichiers.findById(fichierId)
                .filter(f -> messages.findById(f.getMessageId())
                        .filter(m -> m.getDiscussionId().equals(discussion) && m.getNumero() > depuis).isPresent())
                .orElseThrow(() -> new RessourceIntrouvableException("Ce fichier n'existe pas ou n'existe plus."));
        try {
            return new Contenu(fichier.getNom(), fichier.getType(), fichier.getTaille(),
                    stockage.downloadFile(fichier.getObjet()));
        } catch (Exception e) {
            log.warn("Fichier de discussion {} illisible : {}", fichierId, e.getMessage());
            throw new ServiceIndisponibleException("STOCKAGE_INDISPONIBLE",
                    "Le fichier est momentanément indisponible. Réessayez plus tard.");
        }
    }

    Map<UUID, String> noms(Collection<UUID> ids) {
        return comptes.findAllById(new HashSet<>(ids)).stream()
                .collect(Collectors.toMap(UtilisateurEntity::getId, LectureDiscussions::nom));
    }

    static String nom(UtilisateurEntity compte) {
        return (Objects.toString(compte.getPrenom(), "") + " " + Objects.toString(compte.getNom(), "")).trim();
    }

    /** Le nom de chaque discussion vue par ce compte : pour une discussion privée, celui de l'autre. */
    Map<UUID, String> titres(Collection<DiscussionEntity> discussions, UUID lecteur) {
        Set<UUID> privees = ids(discussions, DiscussionEntity.Type.PRIVEE);
        Map<UUID, List<UUID>> membres = privees.isEmpty() ? Map.of()
                : participants.findByDiscussionIdIn(privees).stream().collect(Collectors.groupingBy(
                ParticipantEntity::getDiscussionId,
                Collectors.mapping(ParticipantEntity::getUtilisateurId, Collectors.toList())));
        Map<UUID, String> noms = noms(membres.values().stream().flatMap(List::stream).toList());
        Map<UUID, String> intitules = unites.intitules(ids(discussions, DiscussionEntity.Type.UNITE));
        Map<UUID, String> titres = new HashMap<>();
        for (DiscussionEntity d : discussions) {
            titres.put(d.getId(), switch (d.getType()) {
                case GROUPE, REUNION -> Objects.toString(d.getNom(), "");
                case UNITE -> intitules.getOrDefault(d.getId(), "");
                case PRIVEE -> membres.getOrDefault(d.getId(), List.of()).stream()
                        .filter(id -> !id.equals(lecteur)).map(id -> noms.getOrDefault(id, "")).sorted()
                        .collect(Collectors.joining(", "));
            });
        }
        return titres;
    }

    private static Set<UUID> ids(Collection<DiscussionEntity> discussions, DiscussionEntity.Type type) {
        return discussions.stream().filter(d -> d.getType() == type).map(DiscussionEntity::getId)
                .collect(Collectors.toSet());
    }

    /** Comptes qui participent aujourd'hui à cette discussion. */
    Set<UUID> membres(DiscussionEntity discussion) {
        return discussion.getType() == DiscussionEntity.Type.UNITE ? unites.membres(discussion.getId())
                : participants.findByDiscussionIdOrderByDateAjoutAscIdAsc(discussion.getId()).stream()
                .map(ParticipantEntity::getUtilisateurId).collect(Collectors.toSet());
    }
}
