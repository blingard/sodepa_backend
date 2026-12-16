package com.sodepa.erp.discussions.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Un fichier joint à un message ; son contenu est dans MinIO. */
@Entity
@Table(name = "discussions_fichiers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FichierEntity {

    @Id
    private UUID id;

    @Column(name = "message_id", nullable = false)
    private UUID messageId;

    @Column(nullable = false)
    private String nom;

    @Column(length = 150)
    private String type;

    @Column(nullable = false)
    private long taille;

    /** Nom de l'objet dans MinIO. */
    @Column(nullable = false, length = 300)
    private String objet;
}
