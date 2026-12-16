package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedFileSecurityValidator;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort.GedStoredObject;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Range dans la GED ce qu'une réunion laisse : sa vidéo et sa retranscription.
 *
 * <p>Le dépôt se fait après la réunion, sans utilisateur connecté, au nom de
 * l'organisateur. Le document est confidentiel : seuls l'organisateur et les
 * personnes nommées l'ouvrent, par des règles d'accès posées avec lui.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SodepaGedReunionsBridge {

    static final String TYPE_VIDEO = "ENREGISTREMENT_REUNION";
    static final String TYPE_TEXTE = "RETRANSCRIPTION_REUNION";
    private static final String CIBLE = "ENREGISTREMENT_REUNION";
    private static final String UNITE = "GEN";

    private final GedTypeDocumentRepository types;
    private final GedDocumentRepository documents;
    private final GedDocumentVersionRepository versions;
    private final GedDocumentLienRepository liens;
    private final GedAclRepository acces;
    private final GedChronoService chronos;
    private final GedAuditChainService audit;
    private final GedBinaryStoragePort stockage;
    private final GedDocumentCoreService noyau;
    private final GedIdentityPort identite;
    private final GedProperties proprietes;
    private final ApplicationEventPublisher evenements;
    private final PlatformTransactionManager transactions;

    public enum Nature {
        VIDEO(TYPE_VIDEO, "video/mp4", "mp4"),
        RETRANSCRIPTION(TYPE_TEXTE,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx");

        private final String type;
        private final String mime;
        private final String extension;

        Nature(String type, String mime, String extension) {
            this.type = type;
            this.mime = mime;
            this.extension = extension;
        }
    }

    /**
     * @param enregistrement auquel la pièce se rattache ; il n'en a qu'une de chaque nature
     * @param lecteurs       comptes qui l'ouvrent et la téléchargent, en plus de l'organisateur qui la modifie
     */
    public record Piece(Nature nature, String titre, String description, UUID enregistrement, UUID reunion,
                        UUID organisateur, Set<UUID> lecteurs) {
    }

    /** Un document et sa version courante, prêts à être lus. */
    public record Lecture(String nomFichier, String mime, long taille, String bucket, String cle, String version) {
    }

    /** Range cette pièce, ou rend celle qui l'a déjà été : le dépôt peut être repris après une coupure. */
    public UUID ranger(Piece piece, InputStream contenu, long taille) {
        Optional<UUID> deja = dejaRangee(piece);
        if (deja.isPresent()) {
            return deja.get();
        }
        GedTypeDocumentEntity type = types.findByCodeIgnoreCase(piece.nature().type)
                .orElseThrow(() -> new IllegalStateException("Type GED absent : " + piece.nature().type));
        String tenant = proprietes.getMultiTenant().getDefaultTenantId();
        UUID document = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        String fichier = GedFileSecurityValidator.sanitizeFilename(piece.nature().name().toLowerCase(Locale.ROOT)
                + "_" + LocalDate.now() + "." + piece.nature().extension);
        // Hors transaction : déposer plusieurs Go garderait la base en attente.
        GedStoredObject objet = stockage.storeLargeWorkingVersion(proprietes.getStorage().getBucketTravail(),
                tenant + "/" + LocalDate.now().getYear() + "/" + type.getCode() + "/" + document + "/v0.1_" + version
                        + "_" + fichier, contenu, taille, piece.nature().mime);
        try {
            new TransactionTemplate(transactions).executeWithoutResult(
                    t -> inscrire(piece, type, tenant, document, version, fichier, objet));
        } catch (RuntimeException e) {
            oublier(objet);
            throw e;
        }
        return document;
    }

    private Optional<UUID> dejaRangee(Piece piece) {
        return new TransactionTemplate(transactions).execute(t ->
                liens.findByTypeCibleAndCibleId(CIBLE, piece.enregistrement().toString()).stream()
                        .filter(l -> piece.nature().name().equals(l.getRoleLien()))
                        .map(l -> l.getDocument().getId()).findFirst());
    }

    private void oublier(GedStoredObject objet) {
        try {
            stockage.deleteObjectIfUnlocked(objet.bucket(), objet.objectKey(), objet.versionId());
        } catch (RuntimeException e) {
            log.warn("[GED-REUNIONS] Fichier sans document laissé dans le stockage : {}", objet.objectKey());
        }
    }

    private void inscrire(Piece piece, GedTypeDocumentEntity type, String tenant, UUID id, UUID version,
                          String fichier, GedStoredObject objet) {
        Instant maintenant = Instant.now();
        LocalDate aujourdhui = LocalDate.now();
        String auteur = piece.organisateur().toString();
        boolean video = piece.nature() == Nature.VIDEO;
        String chrono = chronos.nextChrono(tenant, type, UNITE, aujourdhui);
        GedDocumentEntity document = documents.save(GedDocumentEntity.builder().id(id).tenantId(tenant)
                .numeroChrono(chrono).titre(abrege(piece.titre(), 300)).description(piece.description())
                .typeDocument(type).statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.CONFIDENTIEL).versionCouranteId(version)
                .uniteEmettriceCode(UNITE).auteurId(auteur)
                .dateFinDua(aujourdhui.plusYears(Math.max(0, type.getDuaAnnees()))).legalHold(false)
                .creeLe(maintenant).build());
        versions.save(GedDocumentVersionEntity.builder().id(version).document(document).numeroMajeur(0)
                .numeroMineur(1).numeroAffiche("v0.1").bucketS3(objet.bucket()).s3ObjectKey(objet.objectKey())
                .s3VersionId(objet.versionId()).nomFichier(fichier).mimeType(piece.nature().mime)
                .tailleOctets(objet.sizeBytes()).sha256Hash(objet.sha256Hex()).estPdfa(false).estSignePades(false)
                .estWormVerrouille(false).statutOcr(video ? "NON_REQUIS" : "EN_ATTENTE").auteurId(auteur)
                .commentaireVersion(video ? "Enregistrée pendant la réunion"
                        : "Retranscription automatique, à relire")
                .creeLe(maintenant).build());
        lier(document, CIBLE, piece.enregistrement(), piece.nature(), maintenant);
        lier(document, "REUNION", piece.reunion(), piece.nature(), maintenant);
        accorder(id, piece.organisateur(), GedAclRight.WRITE, auteur, maintenant);
        piece.lecteurs().stream().filter(l -> !l.equals(piece.organisateur()))
                .forEach(l -> accorder(id, l, GedAclRight.DOWNLOAD, auteur, maintenant));
        audit.record(tenant, id, version, "DOCUMENT_CREATED", auteur, auteur, UNITE,
                ConfidentialityLevel.CONFIDENTIEL, DocumentLifecycleStatus.BROUILLON, false, true, null,
                Map.of("chrono", chrono, "typeCode", type.getCode(), "sha256", objet.sha256Hex(),
                        "reunion", piece.reunion().toString()));
        evenements.publishEvent(new GedDocumentIndexEvent(id, version, tenant, !video, false));
    }

    private void lier(GedDocumentEntity document, String type, UUID cible, Nature role, Instant maintenant) {
        liens.save(GedDocumentLienEntity.builder().id(UUID.randomUUID()).document(document).typeCible(type)
                .cibleId(cible.toString()).roleLien(role.name()).creeLe(maintenant).build());
    }

    private void accorder(UUID document, UUID compte, GedAclRight droit, String par, Instant maintenant) {
        acces.save(GedAclEntity.builder().id(UUID.randomUUID()).cibleType(GedAclTargetType.DOCUMENT)
                .cibleId(document).principalType(GedPrincipalType.USER).principalId(compte.toString()).droit(droit)
                .deny(false).accordePar(par).creeLe(maintenant).build());
    }

    /**
     * Ouvre la version courante à la personne connectée, si les règles d'accès du document l'y autorisent. Vide
     * quand la GED ne le garde plus.
     */
    @Transactional
    public Optional<Lecture> ouvrir(UUID document, String adresseIp) {
        GedActor acteur = identite.requireCurrentActor();
        GedDocumentEntity trouve = documents.findByTenantIdAndId(noyau.resolveTenantForActor(acteur), document)
                .orElse(null);
        if (trouve == null) {
            return Optional.empty();
        }
        noyau.enforceDocumentRight(acteur, trouve, GedAclRight.DOWNLOAD, "DOCUMENT_DOWNLOAD_DENIED", adresseIp);
        Optional<Lecture> lecture = courante(trouve);
        if (lecture.isPresent()) {
            audit.record(trouve.getTenantId(), document, trouve.getVersionCouranteId(), "DOCUMENT_DOWNLOADED",
                    acteur.userId(), acteur.username(), trouve.getUniteEmettriceCode(),
                    trouve.getNiveauConfidentialite(), trouve.getStatutCycleVie(), false, true, adresseIp,
                    Map.of("depuis", "REUNION"));
        }
        return lecture;
    }

    /** La version courante, sans contrôle : réservé à qui a déjà passé {@link #ouvrir}. */
    @Transactional(readOnly = true)
    public Optional<Lecture> relire(UUID document) {
        return documents.findByTenantIdAndId(proprietes.getMultiTenant().getDefaultTenantId(), document)
                .flatMap(this::courante);
    }

    private Optional<Lecture> courante(GedDocumentEntity document) {
        if (document.getStatutCycleVie() == DocumentLifecycleStatus.DETRUIT) {
            return Optional.empty();
        }
        return versions.findByDocumentIdAndId(document.getId(), document.getVersionCouranteId())
                .map(v -> new Lecture(v.getNomFichier(), v.getMimeType(), v.getTailleOctets(), v.getBucketS3(),
                        v.getS3ObjectKey(), v.getS3VersionId()));
    }

    public InputStream flux(Lecture lecture) {
        return stockage.openStream(lecture.bucket(), lecture.cle(), lecture.version());
    }

    public InputStream flux(Lecture lecture, long debut, long longueur) {
        return stockage.openRange(lecture.bucket(), lecture.cle(), lecture.version(), debut, longueur);
    }

    private static String abrege(String texte, int max) {
        return texte.length() <= max ? texte : texte.substring(0, max - 1) + "…";
    }
}
