package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.infrastructure.DiscussionEntity;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity;
import com.sodepa.erp.discussions.infrastructure.ParticipantEntity;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Ce que les écrans des discussions reçoivent. */
public final class VuesDiscussions {

    private VuesDiscussions() {
    }

    /** Une discussion dans ma liste. {@code dernier} est vide si elle n'a pas encore de message que je voie. */
    public record Resume(UUID id, DiscussionEntity.Type type, String nom, long nonLus, Apercu dernier) {
    }

    /** {@code texte} est vide pour un message supprimé, un appel ou de seuls fichiers. */
    public record Apercu(String auteur, boolean deMoi, String texte, boolean supprime, boolean appel,
                         Instant envoyeLe) {
    }

    public record Detail(UUID id, DiscussionEntity.Type type, String nom, boolean gestionnaire,
                         List<Personne> participants) {
    }

    public record Personne(UUID id, String nom, boolean gestionnaire) {
    }

    /** Messages du plus ancien au plus récent ; {@code encore} : il en existe de plus anciens. */
    public record Page(List<Message> messages, boolean encore) {
    }

    public record Message(UUID id, long numero, UUID auteurId, String auteur, boolean deMoi, String texte,
                          Instant envoyeLe, Instant modifieLe, boolean supprime, List<Fichier> fichiers,
                          Appel appel) {
    }

    /** {@code dureeSecondes} compte depuis la réponse ; vide pour un appel en cours ou sans réponse. */
    public record Appel(boolean video, boolean enCours, boolean repondu, Long dureeSecondes) {
    }

    /** Un appel que je peux rejoindre. {@code depuisSecondes} est compté par le serveur : les horloges diffèrent. */
    public record AppelEnCours(UUID id, UUID discussionId, String discussion, DiscussionEntity.Type type,
                               boolean video, String lancePar, boolean deMoi, long depuisSecondes) {
    }

    /**
     * De quoi entrer dans l'appel : l'adresse du serveur vidéo et un jeton à mon nom.
     *
     * @param peutEnregistrer j'organise cette réunion
     * @param enregistree     elle est enregistrée en ce moment : à me dire avant d'entrer
     */
    public record Entree(UUID appelId, UUID discussionId, DiscussionEntity.Type type, String discussion,
                         boolean video, String adresse, String jeton, boolean peutEnregistrer, boolean enregistree) {
    }

    /** {@code videoDocumentId} et {@code texteDocumentId} sont leurs documents dans la GED, une fois rangés. */
    public record Enregistrement(UUID id, Instant lanceLe, Long dureeSecondes, EnregistrementEntity.Etat etat,
                                 EnregistrementEntity.Texte texte, UUID videoDocumentId, UUID texteDocumentId) {
    }

    /** Une réunion planifiée ; son identifiant est celui de sa discussion. */
    public record Reunion(UUID id, String sujet, String description, Instant debut, Instant fin, String organisateur,
                          boolean jOrganise, ParticipantEntity.Reponse maReponse, Instant annuleeLe,
                          String motifAnnulation, List<Invite> invites, List<InviteExterne> externes) {
    }

    /** Une personne sans compte ; son e-mail, son état et son lien ne vont qu'à l'organisateur. */
    public record InviteExterne(UUID id, String nom, String email, EtatExterne etat, String lien) {
    }

    /** {@code ATTENTE} : sa page est ouverte et demande à entrer. {@code INVITE} : pas encore là, ou repartie. */
    public enum EtatExterne {
        INVITE, ATTENTE, ADMIS, REFUSE
    }

    /** Ce que voit un invité externe de son invitation. */
    public record Invitation(String nom, String sujet, String organisateur, Instant debut, Instant fin,
                             PhaseInvitation phase) {
    }

    /** {@code ADMIS} : accepté, mais la salle n'est pas ouverte. {@code PRET} : accepté, et elle l'est. */
    public enum PhaseInvitation {
        TROP_TOT, A_DEMANDER, ATTENTE, ADMIS, PRET, REFUSE, ANNULEE, TERMINEE
    }

    /** Un invité, sans l'organisateur ; {@code reponse} est vide tant qu'il n'a pas répondu. */
    public record Invite(UUID id, String nom, ParticipantEntity.Reponse reponse) {
    }

    public record Fichier(UUID id, String nom, String type, long taille) {
    }

    /** Un fichier à télécharger ; à fermer par qui le lit. */
    public record Contenu(String nom, String type, long taille, InputStream flux) {
    }

    /** Une discussion d'une personne, pour qui peut la consulter : rien de son contenu. */
    public record DiscussionConsultable(UUID id, DiscussionEntity.Type type, String nom, List<String> participants,
                                        long messages, Instant dernierMessageLe) {
    }

    public record Consultation(UUID id, UUID discussionId, String discussion, String consultePar, String motif,
                               Instant dateOuverture, Instant expireLe) {
    }
}
