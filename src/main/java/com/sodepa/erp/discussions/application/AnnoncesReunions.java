package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.infrastructure.InviteExterneEntity;
import com.sodepa.erp.discussions.infrastructure.ParticipantEntity;
import com.sodepa.erp.discussions.infrastructure.ParticipantRepository;
import com.sodepa.erp.discussions.infrastructure.ReunionEntity;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.notification.presentation.dto.DispatchNotificationRequest;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Ce que les invités reçoivent au sujet d'une réunion : une notification dans
 * l'ERP et un e-mail, ou l'e-mail seul pour un invité externe, avec son lien.
 * L'e-mail porte un fichier d'agenda, que Outlook, Google ou un téléphone
 * ajoute, déplace ou retire.
 */
@Component
class AnnoncesReunions {

    /** Le type que porte la notification : l'écran s'en sert pour ouvrir la réunion. */
    static final String REFERENCE = "REUNION";

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Douala");
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter JOUR_COURT = DateTimeFormatter.ofPattern("dd/MM 'à' HH'h'mm", Locale.FRENCH);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH'h'mm", Locale.FRENCH);
    private static final List<CanalNotification> TOUS = List.of(CanalNotification.IN_APP, CanalNotification.EMAIL);

    private final NotificationService notifications;
    private final UserRepository comptes;
    private final ParticipantRepository participants;
    private final String adresseErp;
    private final String adresseExterne;

    AnnoncesReunions(NotificationService notifications, UserRepository comptes, ParticipantRepository participants,
                     @Value("${sodepa.adresse-erp:http://localhost:4200}") String adresseErp,
                     @Value("${sodepa.adresse-externe:${sodepa.adresse-erp:http://localhost:4200}}")
                     String adresseExterne) {
        this.notifications = notifications;
        this.comptes = comptes;
        this.participants = participants;
        this.adresseErp = sansBarre(adresseErp);
        this.adresseExterne = sansBarre(adresseExterne);
    }

    /** À qui une annonce s'adresse. {@code compte} est vide pour un invité externe. */
    record Invites(Set<UUID> comptes, List<InviteExterneEntity> externes) {
    }

    private record Destinataire(UUID compte, String nom, String email, String lien) {
        boolean externe() {
            return compte == null;
        }
    }

    void invitation(ReunionEntity reunion, String sujet, Invites invites) {
        annoncer("REUNION_INVITATION", reunion, invites, "Invitation : " + sujet + ", le " + court(reunion.getDebut()),
                nom(reunion.getOrganisateurId()) + " vous invite à une réunion.", sujet, reunion.getDescription(), true);
    }

    void modification(ReunionEntity reunion, String sujet, Invites invites, boolean deplacee) {
        String objet = (deplacee ? "Réunion déplacée : " : "Réunion modifiée : ") + sujet + ", le "
                + court(reunion.getDebut());
        String annonce = deplacee ? "La réunion change d'horaire." : "Le sujet ou la description de la réunion a changé.";
        // Un invité externe n'a pas de réponse à donner : il demande à entrer le moment venu.
        annoncer("REUNION_MODIFICATION", reunion, new Invites(invites.comptes(), List.of()), objet,
                deplacee ? annonce + " Indiquez de nouveau si vous y serez." : annonce, sujet,
                reunion.getDescription(), true);
        annoncer("REUNION_MODIFICATION", reunion, new Invites(Set.of(), invites.externes()), objet, annonce, sujet,
                reunion.getDescription(), true);
    }

    void annulation(ReunionEntity reunion, String sujet, Invites invites) {
        String motif = reunion.getMotifAnnulation();
        annoncer("REUNION_ANNULATION", reunion, invites, "Réunion annulée : " + sujet,
                nom(reunion.getOrganisateurId()) + " a annulé la réunion.", sujet,
                motif == null ? null : "Motif : " + motif, false);
    }

    void retrait(ReunionEntity reunion, String sujet, Invites retires) {
        annoncer("REUNION_ANNULATION", reunion, retires, "Vous n'êtes plus invité : " + sujet,
                "Votre présence à cette réunion n'est plus demandée.", sujet, null, false);
    }

    void rappel(ReunionEntity reunion, String sujet, Invites attendus) {
        destinataires(reunion, attendus).forEach(d -> envoyer("REUNION_RAPPEL", reunion, d,
                "Bientôt : " + sujet + ", à " + HEURE.format(local(reunion.getDebut())),
                texte("La réunion commence bientôt.", reunion, sujet, null) + acces(d), TOUS, null));
    }

    void enregistrementPret(ReunionEntity reunion, String sujet) {
        dansErp("REUNION_ENREGISTREMENT", reunion, membres(reunion), "Enregistrement disponible : " + sujet,
                "L'enregistrement de la réunion peut être revu.", sujet);
    }

    void retranscriptionPrete(ReunionEntity reunion, String sujet) {
        dansErp("REUNION_RETRANSCRIPTION", reunion, membres(reunion), "Retranscription disponible : " + sujet,
                "Les paroles de la réunion sont disponibles en texte, à relire.", sujet);
    }

    void enregistrementEchoue(ReunionEntity reunion, String sujet) {
        dansErp("REUNION_ENREGISTREMENT", reunion, Set.of(reunion.getOrganisateurId()),
                "Enregistrement manqué : " + sujet, "La réunion n'a pas pu être enregistrée.", sujet);
    }

    void retranscriptionEchouee(ReunionEntity reunion, String sujet) {
        dansErp("REUNION_RETRANSCRIPTION", reunion, Set.of(reunion.getOrganisateurId()),
                "Retranscription manquée : " + sujet,
                "L'enregistrement n'a pas pu être mis en texte. Vous pouvez relancer depuis la réunion.", sujet);
    }

    private Set<UUID> membres(ReunionEntity reunion) {
        return participants.findByDiscussionIdOrderByDateAjoutAscIdAsc(reunion.getDiscussionId()).stream()
                .map(ParticipantEntity::getUtilisateurId).collect(Collectors.toSet());
    }

    private void dansErp(String evenement, ReunionEntity reunion, Set<UUID> comptes, String objet, String annonce,
                         String sujet) {
        destinataires(reunion, new Invites(comptes, List.of())).forEach(d -> envoyer(evenement, reunion, d, objet,
                texte(annonce, reunion, sujet, null), List.of(CanalNotification.IN_APP), null));
    }

    /** Dit à l'organisateur, dans l'ERP seulement, qu'un invité ne viendra pas. */
    void refus(ReunionEntity reunion, String sujet, UUID invite) {
        dansErp("REUNION_REFUS", reunion, Set.of(reunion.getOrganisateurId()),
                nom(invite) + " ne viendra pas : " + sujet, nom(invite) + " a refusé l'invitation.", sujet);
    }

    private void annoncer(String evenement, ReunionEntity reunion, Invites invites, String objet, String annonce,
                          String sujet, String precision, boolean maintenue) {
        UtilisateurEntity organisateur = comptes.findById(reunion.getOrganisateurId()).orElseThrow();
        String corps = texte(annonce, reunion, sujet, precision);
        destinataires(reunion, invites).forEach(d -> envoyer(evenement, reunion, d, objet,
                maintenue ? corps + acces(d) : corps, TOUS,
                FichierAgenda.de(reunion, sujet, LectureDiscussions.nom(organisateur), organisateur.getEmail(),
                        d.lien(), maintenue)));
    }

    private Stream<Destinataire> destinataires(ReunionEntity reunion, Invites invites) {
        Stream<Destinataire> internes = comptes.findAllById(invites.comptes()).stream()
                .filter(UtilisateurEntity::isActif).map(c -> new Destinataire(c.getId(), LectureDiscussions.nom(c),
                        c.getEmail(), adresseErp + "/discussions/reunions?r=" + reunion.getDiscussionId()));
        return Stream.concat(internes, invites.externes().stream()
                .map(e -> new Destinataire(null, e.getNom(), e.getEmail(), lien(e))));
    }

    private void envoyer(String evenement, ReunionEntity reunion, Destinataire d, String objet, String corps,
                         Collection<CanalNotification> canaux, String agenda) {
        notifications.dispatchMultiChannel(new DispatchNotificationRequest(d.compte(), d.nom(), d.email(), null, null,
                objet, corps, evenement, REFERENCE, reunion.getDiscussionId().toString(),
                d.externe() ? List.of(CanalNotification.EMAIL) : List.copyOf(canaux), null, null), agenda);
    }

    /** Le lien personnel d'un invité externe. Le secret suit un « # » : le navigateur ne l'envoie à aucun serveur. */
    String lien(InviteExterneEntity externe) {
        return adresseExterne + "/invitation#" + externe.getJeton();
    }

    private static String acces(Destinataire d) {
        return d.externe()
                ? "\n\nRejoindre la réunion depuis un navigateur, sans rien installer : " + d.lien()
                        + "\n\nCe lien vous est personnel. Il s'ouvre un quart d'heure avant le début ;"
                        + " l'organisateur vous fait alors entrer."
                : "\n\nRépondre ou rejoindre la réunion : " + d.lien();
    }

    private static String texte(String annonce, ReunionEntity reunion, String sujet, String precision) {
        ZonedDateTime debut = local(reunion.getDebut());
        ZonedDateTime fin = local(reunion.getFin());
        String horaire = debut.toLocalDate().equals(fin.toLocalDate())
                ? "le " + JOUR.format(debut) + ", de " + HEURE.format(debut) + " à " + HEURE.format(fin)
                : "du " + JOUR.format(debut) + " à " + HEURE.format(debut) + " au " + JOUR.format(fin) + " à "
                        + HEURE.format(fin);
        return annonce + "\n\n« " + sujet + " », " + horaire + " (heure de Douala)."
                + (precision == null ? "" : "\n\n" + precision);
    }

    private String nom(UUID compte) {
        return comptes.findById(compte).map(LectureDiscussions::nom).orElse("");
    }

    private static String sansBarre(String adresse) {
        return adresse.replaceAll("/+$", "");
    }

    private static String court(Instant instant) {
        return JOUR_COURT.format(local(instant));
    }

    private static ZonedDateTime local(Instant instant) {
        return instant.atZone(FUSEAU);
    }
}
