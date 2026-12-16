package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.VuesDiscussions.Entree;
import com.sodepa.erp.discussions.application.VuesDiscussions.EtatExterne;
import com.sodepa.erp.discussions.application.VuesDiscussions.Invitation;
import com.sodepa.erp.discussions.application.VuesDiscussions.PhaseInvitation;
import com.sodepa.erp.discussions.infrastructure.AppelEntity;
import com.sodepa.erp.discussions.infrastructure.AppelRepository;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity.Type;
import com.sodepa.erp.discussions.infrastructure.DiscussionRepository;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity;
import com.sodepa.erp.discussions.infrastructure.EnregistrementRepository;
import com.sodepa.erp.discussions.infrastructure.InviteExterneEntity;
import com.sodepa.erp.discussions.infrastructure.InviteExterneRepository;
import com.sodepa.erp.discussions.infrastructure.ReunionEntity;
import com.sodepa.erp.discussions.infrastructure.ReunionRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Les personnes sans compte invitées à une réunion.
 *
 * <p>Leur lien n'ouvre que la salle d'appel, et pas à lui seul : elles demandent
 * à entrer, l'organisateur accepte. Il ne sert plus une heure après la fin
 * prévue, ni une fois la réunion annulée ou l'invitation retirée.</p>
 */
@Service
@RequiredArgsConstructor
public class InvitesExternes {

    static final int EXTERNES_MAX = 50;
    /** Une réunion déborde : le lien sert encore ce temps après la fin prévue. */
    static final Duration DEBORDEMENT = Duration.ofHours(1);
    /** La page de l'invité donne signe de vie toutes les quelques secondes, toutes les minutes si son onglet est caché. */
    static final Duration ABSENCE = Duration.ofSeconds(75);
    private static final Duration SIGNE_DE_VIE = Duration.ofSeconds(8);
    private static final int NOM_MAX = 100;
    private static final int EMAIL_MAX = 180;
    private static final String HORS_EMAIL = "\\s\\p{Cntrl}@<>\"',;:";
    private static final Pattern EMAIL =
            Pattern.compile("[^" + HORS_EMAIL + "]+@[^" + HORS_EMAIL + "]+\\.[^" + HORS_EMAIL + ".]+");
    private static final SecureRandom HASARD = new SecureRandom();

    private final InviteExterneRepository externes;
    private final ReunionRepository reunions;
    private final DiscussionRepository discussions;
    private final AppelRepository appels;
    private final LectureDiscussions lecture;
    private final EnregistrementRepository enregistrements;
    private final Visio visio;
    private final SignauxTempsReel signaux;

    /** Une personne à inviter, telle que l'organisateur la saisit. */
    public record Saisie(String nom, String email) {
    }

    /** Ce qu'un changement de la liste fait à chacun. */
    record Changement(List<InviteExterneEntity> ajoutes, List<InviteExterneEntity> restants,
                      List<InviteExterneEntity> retires) {
    }

    // ---- Côté organisateur : l'appelant a vérifié qu'il l'est ---------------------------------------------

    /** Le nom de chaque personne saisie, par e-mail ; une même adresse ne compte qu'une fois. */
    static Map<String, String> valides(List<Saisie> saisies) {
        Map<String, String> parEmail = new LinkedHashMap<>();
        for (Saisie saisie : saisies == null ? List.<Saisie>of() : saisies) {
            String nom = saisie.nom() == null ? "" : saisie.nom().replaceAll("\\p{Cntrl}+", " ").strip();
            String email = saisie.email() == null ? "" : saisie.email().strip().toLowerCase(Locale.ROOT);
            if (nom.isEmpty() || nom.length() > NOM_MAX) {
                throw new RequeteInvalideException(
                        "Indiquez le nom de chaque invité externe, en " + NOM_MAX + " caractères au plus.");
            }
            if (email.length() > EMAIL_MAX || !EMAIL.matcher(email).matches()) {
                throw new RequeteInvalideException("L'adresse e-mail de " + nom + " n'est pas valable.");
            }
            parEmail.put(email, nom);
        }
        if (parEmail.size() > EXTERNES_MAX) {
            throw new RequeteInvalideException("Invitez au plus " + EXTERNES_MAX + " personnes externes.");
        }
        return parEmail;
    }

    /** Ajuste la liste des invités externes ; qui y reste garde son lien. */
    Changement definir(UUID reunionId, Map<String, String> voulus) {
        Changement changement = new Changement(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        Map<String, String> nouveaux = new LinkedHashMap<>(voulus);
        for (InviteExterneEntity present : de(reunionId)) {
            String nom = nouveaux.remove(present.getEmail());
            if (nom == null) {
                changement.retires().add(present);
                faireSortir(present);
                externes.delete(present);
            } else {
                present.setNom(nom);
                changement.restants().add(present);
            }
        }
        nouveaux.forEach((email, nom) -> changement.ajoutes().add(externes.save(InviteExterneEntity.builder()
                .id(UUID.randomUUID()).reunionId(reunionId).nom(nom).email(email).jeton(nouveauJeton()).build())));
        externes.flush();
        return changement;
    }

    /** La réunion change d'horaire : ce qui a été décidé pour l'ancien ne vaut plus. */
    void oublierLesDecisions(UUID reunionId) {
        de(reunionId).forEach(e -> {
            e.setDemandeLe(null);
            e.setVuLe(null);
            e.setAdmisLe(null);
            e.setRefuseLe(null);
        });
    }

    /** Laisse entrer cette personne, ou non. Déjà entrée, elle sort aussitôt de la salle. */
    void decider(ReunionEntity reunion, UUID externeId, boolean admis) {
        InviteExterneEntity externe = externes.findById(externeId)
                .filter(e -> e.getReunionId().equals(reunion.getDiscussionId()))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette personne n'est plus invitée."));
        Instant maintenant = Instant.now();
        externe.setAdmisLe(admis ? maintenant : null);
        externe.setRefuseLe(admis ? null : maintenant);
        if (!admis) {
            faireSortir(externe);
        }
        externes.flush();
        signaux.prevenir(Sujet.REUNIONS, reunion.getOrganisateurId());
    }

    List<InviteExterneEntity> de(UUID reunionId) {
        return externes.findByReunionIdInOrderByNomAscIdAsc(List.of(reunionId));
    }

    static EtatExterne etat(InviteExterneEntity externe, Instant maintenant) {
        if (externe.getAdmisLe() != null) {
            return EtatExterne.ADMIS;
        }
        if (externe.getRefuseLe() != null) {
            return EtatExterne.REFUSE;
        }
        return externe.getDemandeLe() != null && present(externe, maintenant) ? EtatExterne.ATTENTE
                : EtatExterne.INVITE;
    }

    private static boolean present(InviteExterneEntity externe, Instant maintenant) {
        return externe.getVuLe() != null && externe.getVuLe().isAfter(maintenant.minus(ABSENCE));
    }

    private void faireSortir(InviteExterneEntity externe) {
        appels.findByDiscussionIdAndFinIsNull(externe.getReunionId()).ifPresent(appel -> MesDiscussions.aLaFin(
                TransactionSynchronization.STATUS_COMMITTED, () -> visio.faireSortir(appel.getId(), externe.getId())));
    }

    private static String nouveauJeton() {
        byte[] octets = new byte[32];
        HASARD.nextBytes(octets);
        // Des lettres et des chiffres seulement : un lien d'e-mail perd volontiers son « - » final.
        return HexFormat.of().formatHex(octets);
    }

    // ---- Côté invité : seul son lien fait foi ---------------------------------------------------------------

    /** Où en est mon invitation. Pendant que j'attends, dit aussi que je suis toujours là. */
    @Transactional
    public Invitation consulter(String jeton) {
        InviteExterneEntity externe = parJeton(jeton);
        ReunionEntity reunion = reunion(externe);
        PhaseInvitation phase = phase(externe, reunion, appel(reunion).isPresent());
        if (phase == PhaseInvitation.ATTENTE) {
            donnerSigneDeVie(externe, reunion);
        }
        return vue(externe, reunion, phase);
    }

    /** Je demande à entrer ; l'organisateur le voit aussitôt. */
    @Transactional
    public Invitation demander(String jeton) {
        InviteExterneEntity externe = parJeton(jeton);
        ReunionEntity reunion = reunion(externe);
        PhaseInvitation phase = phase(externe, reunion, appel(reunion).isPresent());
        if (phase == PhaseInvitation.A_DEMANDER) {
            externe.setDemandeLe(Instant.now());
            donnerSigneDeVie(externe, reunion);
            phase = PhaseInvitation.ATTENTE;
        }
        return vue(externe, reunion, phase);
    }

    /** Admis, j'entre dans la salle. Elle doit être ouverte : un invité externe ne lance pas la réunion. */
    @Transactional(readOnly = true)
    public Entree entrer(String jeton) {
        InviteExterneEntity externe = parJeton(jeton);
        ReunionEntity reunion = reunion(externe);
        AppelEntity appel = appel(reunion).orElse(null);
        if (appel == null || phase(externe, reunion, true) != PhaseInvitation.PRET) {
            throw new ConflitMetierException("Vous ne pouvez pas encore entrer dans la réunion.");
        }
        return new Entree(appel.getId(), reunion.getDiscussionId(), Type.REUNION, sujet(reunion), appel.isVideo(),
                visio.adresse(), visio.jeton(appel.getId(), externe.getId(), externe.getNom(), true),
                false, enregistrements.existsByAppelIdAndEtat(appel.getId(), EnregistrementEntity.Etat.EN_COURS));
    }

    private void donnerSigneDeVie(InviteExterneEntity externe, ReunionEntity reunion) {
        Instant maintenant = Instant.now();
        boolean arrive = !present(externe, maintenant);
        if (arrive || externe.getVuLe().isBefore(maintenant.minus(SIGNE_DE_VIE))) {
            externe.setVuLe(maintenant);
        }
        if (arrive) {
            externes.flush();
            signaux.prevenir(Sujet.REUNIONS, reunion.getOrganisateurId());
        }
    }

    private InviteExterneEntity parJeton(String jeton) {
        return Optional.ofNullable(jeton).flatMap(externes::findByJeton)
                .orElseThrow(() -> new RessourceIntrouvableException("Ce lien n'est pas valable, ou ne l'est plus."));
    }

    private ReunionEntity reunion(InviteExterneEntity externe) {
        return reunions.findById(externe.getReunionId()).orElseThrow();
    }

    private Optional<AppelEntity> appel(ReunionEntity reunion) {
        return appels.findByDiscussionIdAndFinIsNull(reunion.getDiscussionId());
    }

    private static PhaseInvitation phase(InviteExterneEntity externe, ReunionEntity reunion, boolean ouverte) {
        Instant maintenant = Instant.now();
        if (reunion.getAnnuleeLe() != null) {
            return PhaseInvitation.ANNULEE;
        }
        if (maintenant.isAfter(reunion.getFin().plus(DEBORDEMENT))) {
            return PhaseInvitation.TERMINEE;
        }
        if (externe.getRefuseLe() != null) {
            return PhaseInvitation.REFUSE;
        }
        if (externe.getAdmisLe() != null) {
            return ouverte ? PhaseInvitation.PRET : PhaseInvitation.ADMIS;
        }
        if (!ouverte && maintenant.isBefore(reunion.getDebut().minus(MesReunions.RAPPEL))) {
            return PhaseInvitation.TROP_TOT;
        }
        return externe.getDemandeLe() == null ? PhaseInvitation.A_DEMANDER : PhaseInvitation.ATTENTE;
    }

    private Invitation vue(InviteExterneEntity externe, ReunionEntity reunion, PhaseInvitation phase) {
        UUID organisateur = reunion.getOrganisateurId();
        return new Invitation(externe.getNom(), sujet(reunion),
                lecture.noms(List.of(organisateur)).getOrDefault(organisateur, ""), reunion.getDebut(),
                reunion.getFin(), phase);
    }

    private String sujet(ReunionEntity reunion) {
        return discussions.findById(reunion.getDiscussionId()).orElseThrow().getNom();
    }
}
