package com.sodepa.erp.ged.core.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Instantané binaire versionné (majeur/mineur) d'un document logique stocké dans MinIO / S3.
 */
@Entity
@Table(name = "ged_document_version", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ged_version_doc_maj_min", columnNames = {"document_id", "numero_majeur", "numero_mineur"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedDocumentVersionEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false)
    private GedDocumentEntity document;

    @Column(name = "numero_majeur", nullable = false)
    private int numeroMajeur;

    @Column(name = "numero_mineur", nullable = false)
    private int numeroMineur;

    @Column(name = "numero_affiche", nullable = false, length = 30)
    private String numeroAffiche;

    @Column(name = "bucket_s3", nullable = false, length = 100)
    private String bucketS3;

    @Column(name = "s3_object_key", nullable = false, length = 600)
    private String s3ObjectKey;

    @Column(name = "s3_version_id", length = 200)
    private String s3VersionId;

    @Column(name = "nom_fichier", nullable = false, length = 255)
    private String nomFichier;

    @Column(name = "mime_type", nullable = false, length = 120)
    private String mimeType;

    @Column(name = "taille_octets", nullable = false)
    private long tailleOctets;

    @Column(name = "sha256_hash", nullable = false, length = 64)
    private String sha256Hash;

    @Column(name = "est_pdfa", nullable = false)
    @Builder.Default
    private boolean estPdfa = false;

    @Column(name = "est_signe_pades", nullable = false)
    @Builder.Default
    private boolean estSignePades = false;

    @Column(name = "est_worm_verrouille", nullable = false)
    @Builder.Default
    private boolean estWormVerrouille = false;

    @Column(name = "statut_ocr", nullable = false, length = 30)
    @Builder.Default
    private String statutOcr = "NON_REQUIS";

    @Column(name = "texte_extrait_ref", length = 500)
    private String texteExtraitRef;

    @Column(name = "texte_extrait", columnDefinition = "text")
    private String texteExtrait;

    @Column(name = "ocr_erreur", length = 500)
    private String ocrErreur;

    @Column(name = "ocr_traite_le")
    private Instant ocrTraiteLe;

    @Column(name = "auteur_id", nullable = false, length = 64)
    private String auteurId;

    @Column(name = "commentaire_version", length = 500)
    private String commentaireVersion;

    @Column(name = "code_verification", unique = true, length = 64)
    private String codeVerification;

    @Column(name = "signataire_nom", length = 200)
    private String signataireNom;

    @Column(name = "signe_le")
    private Instant signeLe;

    @Column(name = "signature_certificat_sujet", length = 500)
    private String signatureCertificatSujet;

    @Column(name = "signature_empreinte_sha256", length = 64)
    private String signatureEmpreinteSha256;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;
}
