package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.application.GedDossierService.CreateDossierCommand;
import com.sodepa.erp.ged.core.application.GedTypeDocumentService;
import com.sodepa.erp.ged.core.application.GedTypeDocumentService.UpsertTypeDocumentCommand;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CreateCorrespondantRequest;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;

/**
 * Règles de création des opérations du socle GED soumises au circuit
 * ({@link SodepaGedOperationsSousCircuit}). Elles vivent chez l'hôte : le
 * socle reste indépendant des contrôles de doublon de SODEPA ; il ne porte
 * que le motif dans ses commandes.
 *
 * <ul>
 *   <li>Dossier : son code forme le chemin du plan de classement, il se
 *   saisit ; unique par tenant en base, doublon certain.</li>
 *   <li>Type de document : son code nomme le type dans les modules et le
 *   chrono, il se saisit ; unique en base, doublon certain. Les autres
 *   contrôles sont ceux du socle, joués sans rien écrire.</li>
 *   <li>Correspondant : même raison sociale dans le tenant, doublon
 *   certain — le socle refuse déjà de la créer deux fois.</li>
 *   <li>Proposition d'élimination : un document déjà dans un bordereau
 *   proposé est refusé ; la même sélection en attente est un doublon certain.</li>
 * </ul>
 */
@Configuration
public class SodepaGedReglesCreation {

    public static final String DOSSIER = "GED_DOSSIER";
    public static final String TYPE_DOCUMENT = "GED_TYPE_DOCUMENT";
    public static final String CORRESPONDANT = "GEC_CORRESPONDANT";
    public static final String ELIMINATION = "GED_ELIMINATION";

    private static final Pattern CODE_DOSSIER = Pattern.compile("^[A-Z0-9_-]{2,80}$");
    private static final Set<String> TYPES_CORRESPONDANT = Set.of(
            "PERSONNE_MORALE", "ADMINISTRATION", "PERSONNE_PHYSIQUE", "PARTENAIRE", "FOURNISSEUR", "AUTRE");

    private final JdbcTemplate jdbc;
    private final GedIdentityPort identite;
    private final GedProperties proprietes;
    private final GedTypeDocumentService types;

    public SodepaGedReglesCreation(JdbcTemplate jdbc, GedIdentityPort identite, GedProperties proprietes,
                                   @Lazy GedTypeDocumentService types) {
        this.jdbc = jdbc;
        this.identite = identite;
        this.proprietes = proprietes;
        this.types = types;
    }

    @Bean
    public RegleSimple<CreateDossierCommand> regleCreationDossierGed() {
        return new RegleSimple<>(DOSSIER, CreateDossierCommand.class,
                (f, c) -> {
                    if (vide(f.code())) {
                        c.refuser("code", "CHAMP_OBLIGATOIRE", "Le code du dossier est obligatoire.");
                    } else if (!CODE_DOSSIER.matcher(f.code().trim().toUpperCase(Locale.ROOT)).matches()) {
                        c.refuser("code", "CODE_INVALIDE", "Code dossier invalide (2 à 80 caractères A-Z, 0-9, _, -).");
                    }
                    if (vide(f.nom())) {
                        c.refuser("nom", "CHAMP_OBLIGATOIRE", "Le nom du dossier est obligatoire.");
                    } else if (f.nom().length() > 200) {
                        c.refuser("nom", "VALEUR_INVALIDE", "Le nom du dossier dépasse 200 caractères.");
                    }
                    if (f.parentId() != null && !existe("ged_dossier", f.parentId())) {
                        c.refuser("parentId", "DOSSIER_INTROUVABLE", "Le dossier parent n'existe pas.");
                    }
                },
                f -> vide(f.code()) ? null
                        : CleDoublon.certaine("code", "code de dossier", CleMetier.de(tenant(), f.code())),
                cle -> jdbc.query("SELECT CAST(id AS varchar), code || ' — ' || nom FROM ged_dossier "
                                + "WHERE sodepa_cle(tenant_id) || '|' || sodepa_cle(code) = ?",
                        (rs, i) -> new Object[]{rs.getString(1), rs.getString(2)}, cle));
    }

    @Bean
    public RegleSimple<UpsertTypeDocumentCommand> regleCreationTypeDocumentGed() {
        return new RegleSimple<>(TYPE_DOCUMENT, UpsertTypeDocumentCommand.class,
                (f, c) -> {
                    try {
                        types.controlerCreation(f);
                    } catch (RuntimeException e) {
                        c.refuser(champDuDefaut(e.getMessage()), "TYPE_INVALIDE", e.getMessage());
                    }
                    if (f.workflowDefId() != null && !existe("workflows_definitions", f.workflowDefId())) {
                        c.refuser("workflowDefId", "CIRCUIT_INTROUVABLE", "Le circuit associé n'existe pas.");
                    }
                },
                f -> vide(f.code()) ? null
                        : CleDoublon.certaine("code", "code de type de document", CleMetier.de(f.code())),
                cle -> jdbc.query("SELECT CAST(id AS varchar), code || ' — ' || libelle FROM ged_type_document "
                                + "WHERE sodepa_cle(code) = ?",
                        (rs, i) -> new Object[]{rs.getString(1), rs.getString(2)}, cle));
    }

    @Bean
    public RegleSimple<CreateCorrespondantRequest> regleCreationCorrespondantGec() {
        return new RegleSimple<>(CORRESPONDANT, CreateCorrespondantRequest.class,
                (f, c) -> {
                    if (vide(f.typeCorrespondant())) {
                        c.refuser("typeCorrespondant", "CHAMP_OBLIGATOIRE", "Le type de correspondant est obligatoire.");
                    } else if (!TYPES_CORRESPONDANT.contains(f.typeCorrespondant().trim().toUpperCase(Locale.ROOT))) {
                        c.refuser("typeCorrespondant", "TYPE_INCONNU", "Type de correspondant non supporté.");
                    }
                    if (vide(f.raisonSociale())) {
                        c.refuser("raisonSociale", "CHAMP_OBLIGATOIRE", "La raison sociale ou le nom est obligatoire.");
                    }
                },
                f -> vide(f.raisonSociale()) ? null
                        : CleDoublon.certaine("raisonSociale", "raison sociale du correspondant",
                        CleMetier.de(tenant(), f.raisonSociale())),
                cle -> jdbc.query("SELECT CAST(id AS varchar), raison_sociale FROM gec_correspondant "
                                + "WHERE sodepa_cle(tenant_id) || '|' || sodepa_cle(raison_sociale) = ?",
                        (rs, i) -> new Object[]{rs.getString(1), rs.getString(2)}, cle));
    }

    /** Formulaire : la liste des documents proposés (premier argument de l'opération). */
    @Bean
    @SuppressWarnings({"unchecked", "rawtypes"})
    public RegleSimple<List> regleCreationEliminationGed() {
        return new RegleSimple<>(ELIMINATION, List.class,
                (f, c) -> {
                    List<UUID> ids = documents(f);
                    if (ids.isEmpty()) {
                        c.refuser("documentIds", "CHAMP_OBLIGATOIRE", "Sélectionnez au moins un document.");
                        return;
                    }
                    if (ids.size() > 100) {
                        c.refuser("documentIds", "TROP_DE_DOCUMENTS", "Un bordereau d'élimination est limité à 100 documents.");
                    }
                    for (UUID id : ids) {
                        if (!existe("ged_document", id)) {
                            c.refuser("documentIds", "DOCUMENT_INTROUVABLE", "Document GED introuvable : " + id);
                        } else if (Boolean.TRUE.equals(jdbc.queryForObject(
                                "SELECT EXISTS (SELECT 1 FROM ged_bordereau_elimination_item i "
                                        + "JOIN ged_bordereau_elimination b ON b.id = i.bordereau_id "
                                        + "WHERE i.document_id = ? AND b.statut = 'PROPOSE')", Boolean.class, id))) {
                            c.refuser("documentIds", "DOCUMENT_DEJA_PROPOSE",
                                    "Le document " + id + " figure déjà dans un bordereau proposé.");
                        }
                    }
                },
                f -> {
                    List<UUID> ids = documents(f);
                    return ids.isEmpty() ? null : CleDoublon.certaine("documentIds", "même sélection de documents",
                            CleMetier.de(ids.stream().map(UUID::toString).sorted().distinct().toArray()));
                },
                cle -> List.of());
    }

    @SuppressWarnings("rawtypes")
    private static List<UUID> documents(List f) {
        if (f == null) {
            return List.of();
        }
        return ((List<?>) f).stream().filter(java.util.Objects::nonNull)
                .map(o -> o instanceof UUID u ? u : UUID.fromString(o.toString())).distinct().toList();
    }

    /** Tenant de la personne connectée, comme le socle le résout. */
    private String tenant() {
        GedProperties.MultiTenant mt = proprietes.getMultiTenant();
        if (!mt.isEnabled()) {
            return mt.getDefaultTenantId();
        }
        return identite.getCurrentActor()
                .map(GedIdentityPort.GedActor::tenantId)
                .filter(t -> t != null && !t.isBlank())
                .orElse(mt.getDefaultTenantId());
    }

    private boolean existe(String table, UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM " + table + " WHERE id = ?)", Boolean.class, id));
    }

    /** Champ du formulaire que vise un refus du socle, d'après son message. */
    private static String champDuDefaut(String message) {
        String m = message == null ? "" : message.toLowerCase(Locale.ROOT);
        if (m.contains("code")) {
            return "code";
        }
        if (m.contains("libellé")) {
            return "libelle";
        }
        if (m.contains("famille")) {
            return "famille";
        }
        if (m.contains("dua")) {
            return "duaAnnees";
        }
        if (m.contains("chrono") || m.contains("motif")) {
            return "patternChrono";
        }
        if (m.contains("schéma") || m.contains("schema") || m.contains("métadonn")) {
            return "metadataSchema";
        }
        return "";
    }
}
