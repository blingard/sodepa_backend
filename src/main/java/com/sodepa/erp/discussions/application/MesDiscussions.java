package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.VuesDiscussions.Apercu;
import com.sodepa.erp.discussions.application.VuesDiscussions.Contenu;
import com.sodepa.erp.discussions.application.VuesDiscussions.Detail;
import com.sodepa.erp.discussions.application.VuesDiscussions.Message;
import com.sodepa.erp.discussions.application.VuesDiscussions.Page;
import com.sodepa.erp.discussions.application.VuesDiscussions.Personne;
import com.sodepa.erp.discussions.application.VuesDiscussions.Resume;
import com.sodepa.erp.discussions.infrastructure.AppelRepository;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity.Type;
import com.sodepa.erp.discussions.infrastructure.DiscussionRepository;
import com.sodepa.erp.discussions.infrastructure.FichierEntity;
import com.sodepa.erp.discussions.infrastructure.FichierRepository;
import com.sodepa.erp.discussions.infrastructure.MessageEntity;
import com.sodepa.erp.discussions.infrastructure.MessageRepository;
import com.sodepa.erp.discussions.infrastructure.ParticipantEntity;
import com.sodepa.erp.discussions.infrastructure.ParticipantRepository;
import com.sodepa.erp.share.FileUploadSecurityValidator;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Les discussions de la personne connectée : à deux, en groupe, et le canal de
 * chaque unité où elle occupe un poste.
 *
 * <p>L'accès se vérifie à chaque appel. Une discussion à laquelle on ne
 * participe pas est « introuvable », qu'elle existe ou non.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MesDiscussions {

    static final int TEXTE_MAX = 8000;
    static final int NOM_MAX = 100;
    static final int PARTICIPANTS_MAX = 200;
    static final int FICHIERS_MAX = 10;
    private static final int APERCU_MAX = 120;

    private final EntityManager em;
    private final DiscussionRepository discussions;
    private final ParticipantRepository participants;
    private final MessageRepository messages;
    private final FichierRepository fichiers;
    private final AppelRepository appels;
    private final Visio visio;
    private final LectureDiscussions lecture;
    private final UnitesDesComptes unites;
    private final UserRepository comptes;
    private final MinioService stockage;
    private final SignauxTempsReel signaux;
    private final UtilsService utilsService;

    /** Une discussion que je peux ouvrir, et à partir d'où je la vois. */
    private record Acces(DiscussionEntity discussion, long visibleDepuis, boolean gestionnaire) {
    }

    // ---- Lecture --------------------------------------------------------------------------------------------

    /** Mes discussions, la plus récemment animée d'abord. */
    @Transactional(readOnly = true)
    public List<Resume> lister() {
        UUID moi = moi();
        Map<UUID, ParticipantEntity> miennes = participants.findByUtilisateurId(moi).stream()
                .collect(Collectors.toMap(ParticipantEntity::getDiscussionId, Function.identity()));
        Map<UUID, String> mesUnites = unites.duCompte(moi);
        Map<UUID, DiscussionEntity> connues = ouvertes(miennes.keySet(), mesUnites.keySet());
        Map<UUID, Long> nonLus = nonLus(moi, connues.keySet());
        Map<UUID, MessageEntity> derniers = connues.isEmpty() ? Map.of()
                : messages.derniers(connues.keySet()).stream()
                .collect(Collectors.toMap(MessageEntity::getDiscussionId, Function.identity()));
        Map<UUID, String> auteurs = lecture.noms(derniers.values().stream().map(MessageEntity::getAuteurId).toList());
        Map<UUID, String> titres = lecture.titres(connues.values(), moi);

        List<Resume> liste = new ArrayList<>();
        connues.values().stream()
                // Une réunion n'encombre pas la liste tant que personne n'y a écrit ni appelé.
                .filter(d -> d.getType() != Type.REUNION || d.getDernierMessageLe() != null)
                .sorted(Comparator.comparing((DiscussionEntity d) -> d.getDernierMessageLe() == null
                        ? d.getDateCreation() : d.getDernierMessageLe()).reversed())
                .forEach(d -> {
                    MessageEntity dernier = derniers.get(d.getId());
                    ParticipantEntity p = miennes.get(d.getId());
                    boolean visible = dernier != null
                            && (d.getType() == Type.UNITE || dernier.getNumero() > p.getVisibleDepuis());
                    liste.add(new Resume(d.getId(), d.getType(), titres.get(d.getId()),
                            nonLus.getOrDefault(d.getId(), 0L),
                            visible ? apercu(dernier, auteurs, moi) : null));
                });
        // Le canal d'une unité existe dès qu'on y occupe un poste, avant même son premier message.
        mesUnites.entrySet().stream().filter(u -> !connues.containsKey(u.getKey()))
                .sorted(Map.Entry.comparingByValue())
                .forEach(u -> liste.add(new Resume(u.getKey(), Type.UNITE, u.getValue(), 0, null)));
        return liste;
    }

    /** Nombre de messages que je n'ai pas lus, toutes discussions confondues. */
    @Transactional(readOnly = true)
    public long nonLus() {
        UUID moi = moi();
        Set<UUID> miennes = participants.findByUtilisateurId(moi).stream()
                .map(ParticipantEntity::getDiscussionId).collect(Collectors.toSet());
        if (miennes.isEmpty()) {
            return 0;
        }
        return nonLus(moi, ouvertes(miennes, unites.duCompte(moi).keySet()).keySet()).values().stream()
                .mapToLong(Long::longValue).sum();
    }

    @Transactional(readOnly = true)
    public Detail detail(UUID id) {
        UUID moi = moi();
        Acces acces = acces(id, moi);
        return detail(acces, moi);
    }

    /** @param avant numéro du plus ancien message déjà affiché ; vide pour les plus récents */
    @Transactional(readOnly = true)
    public Page messages(UUID id, Long avant, int taille) {
        UUID moi = moi();
        Acces acces = acces(id, moi);
        return lecture.page(id, acces.visibleDepuis(), avant, taille, moi);
    }

    @Transactional(readOnly = true)
    public Contenu fichier(UUID id, UUID fichierId) {
        return lecture.fichier(id, acces(id, moi()).visibleDepuis(), fichierId);
    }

    // ---- Discussions ----------------------------------------------------------------------------------------

    /** Ouvre la discussion avec cette personne ; la même à chaque fois. */
    @Transactional
    public Detail ouvrirPrivee(UUID autre) {
        UUID moi = moi();
        if (moi.equals(autre)) {
            throw new RequeteInvalideException("Choisissez une autre personne que vous.");
        }
        actifs(Set.of(autre));
        String cle = moi.toString().compareTo(autre.toString()) < 0 ? moi + ":" + autre : autre + ":" + moi;
        Instant maintenant = Instant.now();
        discussions.creerPriveeSiAbsente(UUID.randomUUID(), cle, moi, maintenant);
        DiscussionEntity discussion = discussions.findByClePrivee(cle).orElseThrow();
        for (UUID compte : List.of(moi, autre)) {
            participants.ajouterSiAbsent(UUID.randomUUID(), discussion.getId(), compte, 0, 0, maintenant);
        }
        return detail(new Acces(discussion, 0, false), moi);
    }

    @Transactional
    public Detail creerGroupe(String nom, Collection<UUID> invites) {
        return detail(new Acces(creer(Type.GROUPE, nomValide(nom), invites), 0, true), moi());
    }

    /** Crée un groupe, dont je deviens gestionnaire, ou la discussion d'une réunion, dont les invités se choisissent ailleurs. */
    DiscussionEntity creer(Type type, String nom, Collection<UUID> invites) {
        UUID moi = moi();
        Set<UUID> autres = new HashSet<>(invites == null ? List.of() : invites);
        autres.remove(moi);
        // Une réunion peut n'avoir que des invités externes.
        if (autres.isEmpty() && type == Type.GROUPE) {
            throw new RequeteInvalideException("Choisissez au moins une personne.");
        }
        verifierNombre(autres.size() + 1);
        actifs(autres);
        Instant maintenant = Instant.now();
        DiscussionEntity groupe = discussions.save(DiscussionEntity.builder().id(UUID.randomUUID()).type(type)
                .nom(nom).creePar(moi).dateCreation(maintenant).build());
        participants.save(ParticipantEntity.builder().id(UUID.randomUUID()).discussionId(groupe.getId())
                .utilisateurId(moi).gestionnaire(type == Type.GROUPE).dateAjout(maintenant).build());
        autres.forEach(a -> participants.save(ParticipantEntity.builder().id(UUID.randomUUID())
                .discussionId(groupe.getId()).utilisateurId(a).dateAjout(maintenant).build()));
        prevenir(groupe);
        return groupe;
    }

    @Transactional
    public Detail renommer(UUID id, String nom) {
        UUID moi = moi();
        Acces acces = groupeGere(id, moi);
        acces.discussion().setNom(nomValide(nom));
        prevenir(acces.discussion());
        return detail(acces, moi);
    }

    /** Les personnes ajoutées ne voient que les messages à venir. */
    @Transactional
    public Detail ajouter(UUID id, Collection<UUID> nouveaux) {
        UUID moi = moi();
        Acces acces = groupeGere(id, moi);
        inviter(verrouiller(id), nouveaux);
        return detail(acces, moi);
    }

    /** Ajoute ces personnes à une discussion retenue, et rend celles qui n'y étaient pas. */
    Set<UUID> inviter(DiscussionEntity groupe, Collection<UUID> nouveaux) {
        Set<UUID> presents = lecture.membres(groupe);
        Set<UUID> aAjouter = new HashSet<>(nouveaux == null ? List.of() : nouveaux);
        aAjouter.removeAll(presents);
        verifierNombre(presents.size() + aAjouter.size());
        actifs(aAjouter);
        long numero = groupe.getDernierNumero();
        aAjouter.forEach(a -> participants.ajouterSiAbsent(UUID.randomUUID(), groupe.getId(), a, numero, numero,
                Instant.now()));
        prevenir(groupe);
        return aAjouter;
    }

    /** Retire une personne du groupe, ou s'en retire. Un groupe garde toujours un gestionnaire. */
    @Transactional
    public void retirer(UUID id, UUID compte) {
        UUID moi = moi();
        DiscussionEntity groupe = compte.equals(moi) ? groupe(acces(id, moi)).discussion()
                : groupeGere(id, moi).discussion();
        exclure(verrouiller(id), compte);
    }

    /** Retire cette personne d'une discussion retenue, et de son appel en cours. */
    void exclure(DiscussionEntity groupe, UUID compte) {
        UUID id = groupe.getId();
        ParticipantEntity parti = participants.findByDiscussionIdAndUtilisateurId(id, compte)
                .orElseThrow(() -> new RessourceIntrouvableException("Cette personne ne fait pas partie du groupe."));
        Set<UUID> aPrevenir = lecture.membres(groupe);
        participants.delete(parti);
        participants.flush();
        List<ParticipantEntity> restants = participants.findByDiscussionIdOrderByDateAjoutAscIdAsc(id);
        if (groupe.getType() == Type.GROUPE && !restants.isEmpty()
                && restants.stream().noneMatch(ParticipantEntity::isGestionnaire)) {
            restants.getFirst().setGestionnaire(true);
        }
        aPrevenir.forEach(c -> signaux.prevenir(Sujet.DISCUSSIONS, c));
        appels.findByDiscussionIdAndFinIsNull(id).ifPresent(a -> {
            signaux.prevenir(Sujet.APPELS, compte);
            aLaFin(TransactionSynchronization.STATUS_COMMITTED, () -> visio.faireSortir(a.getId(), compte));
        });
    }

    /** Les discussions auxquelles je participe aujourd'hui et qui ont au moins une ligne. */
    Map<UUID, DiscussionEntity> miennes() {
        UUID moi = moi();
        return ouvertes(participants.findByUtilisateurId(moi).stream().map(ParticipantEntity::getDiscussionId)
                .collect(Collectors.toSet()), unites.duCompte(moi).keySet());
    }

    // ---- Messages -------------------------------------------------------------------------------------------

    @Transactional
    public Message envoyer(UUID id, String texte, List<MultipartFile> joints) {
        UUID moi = moi();
        acces(id, moi);
        List<MultipartFile> recus = joints == null ? List.of() : joints.stream().filter(f -> !f.isEmpty()).toList();
        if (recus.size() > FICHIERS_MAX) {
            throw new RequeteInvalideException("Un message porte au plus " + FICHIERS_MAX + " fichiers.");
        }
        String propre = texteValide(texte, !recus.isEmpty());
        UUID messageId = UUID.randomUUID();
        // Les fichiers partent avant le verrou : un envoi lent ne retient pas les autres messages.
        List<FichierEntity> deposes = recus.stream().map(f -> deposer(id, messageId, f)).toList();

        MessageEntity message = publier(retenir(id), moi, MessageEntity.builder().id(messageId).texte(propre).build(),
                deposes);
        return lecture.vues(List.of(message), moi).getFirst();
    }

    /**
     * Vérifie que je participe à cette discussion et la retient le temps de la
     * transaction ; la ligne d'un canal d'unité naît avec son premier message.
     */
    DiscussionEntity retenir(UUID id) {
        UUID moi = moi();
        if (acces(id, moi).discussion().getType() == Type.UNITE) {
            discussions.creerCanalSiAbsent(id, moi, Instant.now());
        }
        return verrouiller(id);
    }

    /** Ajoute ce message à une discussion retenue, et prévient ses membres. */
    MessageEntity publier(DiscussionEntity discussion, UUID moi, MessageEntity message, List<FichierEntity> deposes) {
        UUID id = discussion.getId();
        long numero = discussion.getDernierNumero() + 1;
        Instant maintenant = Instant.now();
        discussion.setDernierNumero(numero);
        discussion.setDernierMessageLe(maintenant);
        message.setDiscussionId(id);
        message.setNumero(numero);
        message.setAuteurId(moi);
        message.setDateEnvoi(maintenant);
        MessageEntity enregistre = messages.save(message);
        fichiers.saveAll(deposes);

        Set<UUID> membres = lecture.membres(discussion);
        if (discussion.getType() == Type.UNITE) {
            // Qui arrive dans l'unité lit tout, mais ne compte comme non lu que ce qui suit son arrivée.
            membres.forEach(c -> participants.ajouterSiAbsent(UUID.randomUUID(), id, c, 0, numero - 1, maintenant));
        }
        messages.flush();
        participants.avancerLecture(id, moi, numero);
        membres.forEach(c -> signaux.prevenir(Sujet.DISCUSSIONS, c));
        return enregistre;
    }

    @Transactional
    public Message modifier(UUID id, UUID messageId, String texte) {
        UUID moi = moi();
        Acces acces = acces(id, moi);
        MessageEntity message = monMessage(id, messageId, moi);
        boolean avecFichiers = !fichiers.findByMessageIdInOrderByNomAsc(List.of(messageId)).isEmpty();
        message.setTexte(texteValide(texte, avecFichiers));
        message.setModifieLe(Instant.now());
        prevenir(acces.discussion());
        return lecture.vues(List.of(message), moi).getFirst();
    }

    /** Efface le texte et les fichiers pour tout le monde ; la place du message reste. */
    @Transactional
    public void supprimer(UUID id, UUID messageId) {
        UUID moi = moi();
        Acces acces = acces(id, moi);
        MessageEntity message = monMessage(id, messageId, moi);
        message.setTexte(null);
        message.setSupprimeLe(Instant.now());
        List<FichierEntity> joints = fichiers.findByMessageIdInOrderByNomAsc(List.of(messageId));
        fichiers.deleteAll(joints);
        aLaFin(TransactionSynchronization.STATUS_COMMITTED, () -> joints.forEach(f -> effacer(f.getObjet())));
        prevenir(acces.discussion());
    }

    /** J'ai lu jusqu'à ce numéro. */
    @Transactional
    public void marquerLu(UUID id, long numero) {
        UUID moi = moi();
        Acces acces = acces(id, moi);
        if (participants.avancerLecture(id, moi, Math.min(numero, acces.discussion().getDernierNumero())) > 0) {
            signaux.prevenir(Sujet.DISCUSSIONS, moi);
        }
    }

    // ---- Règles ---------------------------------------------------------------------------------------------

    UUID moi() {
        return UUID.fromString(utilsService.getCurrentUserData().userId());
    }

    /**
     * Retient la discussion le temps de la transaction et la relit : déjà
     * chargée, elle garderait sinon le numéro d'avant l'attente du verrou.
     */
    private DiscussionEntity verrouiller(UUID id) {
        DiscussionEntity discussion = discussions.findById(id).orElseThrow(MesDiscussions::introuvable);
        em.refresh(discussion, LockModeType.PESSIMISTIC_WRITE);
        return discussion;
    }

    private Acces acces(UUID id, UUID moi) {
        DiscussionEntity discussion = discussions.findById(id).orElse(null);
        if (discussion == null || discussion.getType() == Type.UNITE) {
            if (!unites.duCompte(moi).containsKey(id)) {
                throw introuvable();
            }
            return new Acces(discussion != null ? discussion : DiscussionEntity.builder().id(id).type(Type.UNITE)
                    .dateCreation(Instant.now()).build(), 0, false);
        }
        ParticipantEntity participant = participants.findByDiscussionIdAndUtilisateurId(id, moi)
                .orElseThrow(MesDiscussions::introuvable);
        return new Acces(discussion, participant.getVisibleDepuis(), participant.isGestionnaire());
    }

    private static RessourceIntrouvableException introuvable() {
        return new RessourceIntrouvableException("Cette discussion n'existe pas ou vous n'en faites pas partie.");
    }

    private static Acces groupe(Acces acces) {
        if (acces.discussion().getType() != Type.GROUPE) {
            throw new ConflitMetierException("Seuls les participants d'un groupe se choisissent.");
        }
        return acces;
    }

    private Acces groupeGere(UUID id, UUID moi) {
        Acces acces = groupe(acces(id, moi));
        if (!acces.gestionnaire()) {
            throw new AccesRefuseException("Seul un gestionnaire du groupe peut faire cela.");
        }
        return acces;
    }

    private MessageEntity monMessage(UUID id, UUID messageId, UUID moi) {
        MessageEntity message = messages.findById(messageId).filter(m -> m.getDiscussionId().equals(id))
                .orElseThrow(() -> new RessourceIntrouvableException("Ce message n'existe pas."));
        if (!message.getAuteurId().equals(moi)) {
            throw new AccesRefuseException("Seul l'auteur d'un message peut le modifier ou le supprimer.");
        }
        if (message.getAppelId() != null) {
            throw new ConflitMetierException("La trace d'un appel ne se modifie pas et ne se supprime pas.");
        }
        if (message.getSupprimeLe() != null) {
            throw new ConflitMetierException("Ce message est déjà supprimé.");
        }
        return message;
    }

    private void actifs(Set<UUID> ids) {
        long trouves = comptes.findAllById(ids).stream().filter(UtilisateurEntity::isActif).count();
        if (trouves != ids.size()) {
            throw new RequeteInvalideException("Une des personnes choisies n'a pas de compte actif.");
        }
    }

    private static void verifierNombre(int nombre) {
        if (nombre > PARTICIPANTS_MAX) {
            throw new RequeteInvalideException("Invitez au plus " + (PARTICIPANTS_MAX - 1) + " personnes.");
        }
    }

    private static String nomValide(String nom) {
        String propre = nom == null ? "" : nom.strip();
        if (propre.isEmpty() || propre.length() > NOM_MAX) {
            throw new RequeteInvalideException("Donnez au groupe un nom de " + NOM_MAX + " caractères au plus.");
        }
        return propre;
    }

    private static String texteValide(String texte, boolean avecFichiers) {
        // PostgreSQL refuse le caractère nul dans un texte.
        String propre = texte == null ? "" : texte.replace("\0", "").strip();
        if (propre.length() > TEXTE_MAX) {
            throw new RequeteInvalideException("Un message compte au plus " + TEXTE_MAX + " caractères.");
        }
        if (propre.isEmpty()) {
            if (!avecFichiers) {
                throw new RequeteInvalideException("Écrivez un message ou joignez un fichier.");
            }
            return null;
        }
        return propre;
    }

    // ---- Outils ---------------------------------------------------------------------------------------------

    /** Les discussions auxquelles j'ai accès aujourd'hui : une lecture retenue ne suffit pas pour un canal d'unité. */
    private Map<UUID, DiscussionEntity> ouvertes(Set<UUID> participations, Set<UUID> mesUnites) {
        Set<UUID> ids = new HashSet<>(participations);
        ids.addAll(mesUnites);
        return discussions.findAllById(ids).stream()
                .filter(d -> d.getType() != Type.UNITE || mesUnites.contains(d.getId()))
                .collect(Collectors.toMap(DiscussionEntity::getId, Function.identity()));
    }

    private Map<UUID, Long> nonLus(UUID moi, Set<UUID> ids) {
        return ids.isEmpty() ? Map.of() : messages.nonLus(moi, ids).stream()
                .collect(Collectors.toMap(MessageRepository.NonLus::getDiscussionId, MessageRepository.NonLus::getNombre));
    }

    private static Apercu apercu(MessageEntity m, Map<UUID, String> auteurs, UUID moi) {
        String texte = m.getTexte();
        if (texte != null && texte.length() > APERCU_MAX) {
            // Un emoji tient sur deux caractères : le couper en deux rendrait la réponse illisible.
            int fin = Character.isHighSurrogate(texte.charAt(APERCU_MAX - 1)) ? APERCU_MAX - 1 : APERCU_MAX;
            texte = texte.substring(0, fin) + "…";
        }
        return new Apercu(auteurs.getOrDefault(m.getAuteurId(), ""), m.getAuteurId().equals(moi), texte,
                m.getSupprimeLe() != null, m.getAppelId() != null, m.getDateEnvoi());
    }

    private Detail detail(Acces acces, UUID moi) {
        DiscussionEntity d = acces.discussion();
        Set<UUID> gestionnaires = d.getType() != Type.GROUPE ? Set.of()
                : participants.findByDiscussionIdOrderByDateAjoutAscIdAsc(d.getId()).stream()
                .filter(ParticipantEntity::isGestionnaire).map(ParticipantEntity::getUtilisateurId)
                .collect(Collectors.toSet());
        List<Personne> personnes = lecture.noms(lecture.membres(d)).entrySet().stream()
                .map(e -> new Personne(e.getKey(), e.getValue(), gestionnaires.contains(e.getKey())))
                .sorted(Comparator.comparing(Personne::nom, String.CASE_INSENSITIVE_ORDER)).toList();
        return new Detail(d.getId(), d.getType(), lecture.titres(List.of(d), moi).get(d.getId()),
                acces.gestionnaire(), personnes);
    }

    private void prevenir(DiscussionEntity discussion) {
        lecture.membres(discussion).forEach(c -> signaux.prevenir(Sujet.DISCUSSIONS, c));
    }

    /** Dépose le fichier dans MinIO ; il en repart si le message n'est finalement pas enregistré. */
    private FichierEntity deposer(UUID discussion, UUID message, MultipartFile fichier) {
        UUID id = UUID.randomUUID();
        String nom = nomDeFichier(fichier.getOriginalFilename());
        String extension = nom.substring(nom.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String type;
        try {
            type = FileUploadSecurityValidator.validateAndDetectContentType(fichier, extension);
        } catch (IllegalArgumentException e) {
            throw new RequeteInvalideException("FICHIER_REFUSE", "« " + nom + " » : " + e.getMessage());
        }
        String objet = "discussions/" + discussion + "/" + id + "." + extension;
        aLaFin(TransactionSynchronization.STATUS_ROLLED_BACK, () -> effacer(objet));
        try {
            stockage.uploadFile(fichier, objet);
        } catch (RuntimeException e) {
            log.warn("Fichier de discussion non déposé : {}", e.getMessage());
            throw new ServiceIndisponibleException("STOCKAGE_INDISPONIBLE",
                    "Le fichier n'a pas pu être enregistré. Réessayez plus tard.");
        }
        return FichierEntity.builder().id(id).messageId(message).nom(nom).type(type).taille(fichier.getSize())
                .objet(objet).build();
    }

    /** Le nom seul, sans chemin ni caractère de contrôle. */
    static String nomDeFichier(String recu) {
        String nom = recu == null ? "" : recu.substring(Math.max(recu.lastIndexOf('/'), recu.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "").strip();
        if (nom.isEmpty()) {
            return "fichier";
        }
        // La fin porte l'extension : c'est le début qui s'abrège.
        return nom.length() <= 255 ? nom : nom.substring(nom.length() - 255);
    }

    private void effacer(String objet) {
        try {
            stockage.deleteFile(objet);
        } catch (Exception e) {
            log.warn("Fichier de discussion {} non effacé du stockage : {}", objet, e.getMessage());
        }
    }

    static void aLaFin(int statut, Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int fin) {
                    if (fin == statut) {
                        action.run();
                    }
                }
            });
        }
    }
}
