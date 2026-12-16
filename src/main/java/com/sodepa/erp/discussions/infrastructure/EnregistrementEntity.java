package com.sodepa.erp.discussions.infrastructure;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;
import java.util.UUID;

/**
 * L'enregistrement d'une réunion. Filmé par le serveur vidéo, puis rangé dans la
 * GED ; sa retranscription suit son propre chemin, plus long.
 */
@Entity
// La vidéo et le texte avancent en même temps : aucun des deux ne doit défaire l'autre.
@DynamicUpdate
@Table(name = "discussions_enregistrements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EnregistrementEntity {

    /** {@code A_RANGER} : filmé, pas encore dans la GED. */
    public enum Etat {EN_COURS, A_RANGER, PRET, ECHEC}

    /** {@code AUCUN} : pas de service de retranscription quand la réunion a fini. */
    public enum Texte {AUCUN, ATTENTE, PRET, ECHEC}

    @Id
    private UUID id;

    @Column(name = "reunion_id", nullable = false)
    private UUID reunionId;

    @Column(name = "appel_id", nullable = false)
    private UUID appelId;

    @Column(name = "lance_par", nullable = false)
    private UUID lancePar;

    @Column(name = "lance_le", nullable = false)
    private Instant lanceLe;

    /** Son identifiant chez le serveur vidéo. */
    @Column(nullable = false, length = 64)
    private String capture;

    /** Première image : l'instant zéro de la vidéo et de la retranscription. */
    private Instant debut;

    @Column(name = "duree_secondes")
    private Long dureeSecondes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Etat etat;

    @Column(name = "video_document_id")
    private UUID videoDocumentId;

    /** Dernier signe de qui range la vidéo ; trop ancien, un autre reprend. */
    @Column(name = "video_pris_le")
    private Instant videoPrisLe;

    /** Essais de capture tant qu'elle est en cours, puis essais de rangement. */
    @Column(name = "video_essais", nullable = false)
    private int videoEssais;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Texte texte;

    @Column(name = "texte_document_id")
    private UUID texteDocumentId;

    /** Dernier signe de qui retranscrit ; trop ancien, un autre reprend. */
    @Column(name = "texte_pris_le")
    private Instant textePrisLe;

    @Column(name = "texte_essais", nullable = false)
    private int texteEssais;

    /** Où le serveur vidéo dépose l'image, en attendant la GED. */
    public String cleVideo() {
        return id + "/video.mp4";
    }
}
