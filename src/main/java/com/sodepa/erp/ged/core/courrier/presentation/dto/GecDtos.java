package com.sodepa.erp.ged.core.courrier.presentation.dto;

import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecBordereauEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCorrespondantEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecImputationEntity;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.CourrierSens;
import com.sodepa.erp.ged.core.domain.ImputationActionType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Objets de transfert REST de l'extension Service Courrier (GEC).
 */
public final class GecDtos {

    private GecDtos() {
    }

    public enum GecBannetteType {
        A_ENREGISTRER,
        A_IMPUTER,
        MES_IMPUTATIONS,
        EN_ATTENTE_SIGNATURE,
        A_EXPEDIER,
        EN_RETARD,
        TOUS
    }

    // --- Correspondants ---

    /** {@code motifDoublon} : motif d'une création maintenue malgré une ressemblance signalée par l'hôte. */
    public record CreateCorrespondantRequest(
            @NotBlank @Size(max = 30) String typeCorrespondant,
            @NotBlank @Size(max = 250) String raisonSociale,
            @Size(max = 200) String contactNom,
            @Email @Size(max = 150) String email,
            @Size(max = 50) String telephone,
            @Size(max = 500) String adresse,
            @Size(max = 1000) String motifDoublon
    ) {
        public CreateCorrespondantRequest(String typeCorrespondant, String raisonSociale, String contactNom,
                                          String email, String telephone, String adresse) {
            this(typeCorrespondant, raisonSociale, contactNom, email, telephone, adresse, null);
        }
    }

    public record UpdateCorrespondantRequest(
            @NotBlank @Size(max = 30) String typeCorrespondant,
            @NotBlank @Size(max = 250) String raisonSociale,
            @Size(max = 200) String contactNom,
            @Email @Size(max = 150) String email,
            @Size(max = 50) String telephone,
            @Size(max = 500) String adresse,
            Boolean actif
    ) {
    }

    public record CorrespondantResponse(
            UUID id,
            String tenantId,
            String typeCorrespondant,
            String raisonSociale,
            String contactNom,
            String email,
            String telephone,
            String adresse,
            boolean actif,
            Instant creeLe
    ) {
        public static CorrespondantResponse from(GecCorrespondantEntity entity) {
            return new CorrespondantResponse(
                    entity.getId(),
                    entity.getTenantId(),
                    entity.getTypeCorrespondant(),
                    entity.getRaisonSociale(),
                    entity.getContactNom(),
                    entity.getEmail(),
                    entity.getTelephone(),
                    entity.getAdresse(),
                    entity.isActif(),
                    entity.getCreeLe()
            );
        }
    }

    // --- Courriers & Bannettes ---

    public record CourrierPieceAnnexeResponse(
            UUID lienId,
            UUID documentId,
            String numeroChrono,
            String titre,
            String roleLien,
            Instant creeLe
    ) {
    }

    public record CourrierSummaryResponse(
            UUID id,
            UUID documentId,
            String numeroChrono,
            String numeroRegistre,
            CourrierSens sens,
            String titre,
            String description,
            String typeDocumentCode,
            String uniteEmettriceCode,
            String statutCycleVie,
            ConfidentialityLevel niveauConfidentialite,
            String canal,
            String priorite,
            UUID correspondantId,
            String correspondantRaisonSociale,
            String referenceExterne,
            LocalDate dateCourrier,
            LocalDate dateReceptionEnvoi,
            LocalDate dateEcheanceSla,
            String statutTraitement,
            UUID courrierLieId,
            int nombreImputations,
            int imputationsOuvertes,
            boolean enRetardSla,
            long joursRestantsSla,
            Instant creeLe
    ) {
        public static CourrierSummaryResponse from(
                GecCourrierEntity c,
                int totalImputations,
                int openImputations,
                LocalDate referenceDate
        ) {
            boolean closed = "TRAITE".equals(c.getStatutTraitement())
                    || "EXPEDIE".equals(c.getStatutTraitement())
                    || "CLOTURE".equals(c.getStatutTraitement())
                    || "ARCHIVE".equals(c.getStatutTraitement());
            boolean overdue = !closed && c.getDateEcheanceSla() != null && c.getDateEcheanceSla().isBefore(referenceDate);
            long daysRemaining = c.getDateEcheanceSla() != null
                    ? java.time.temporal.ChronoUnit.DAYS.between(referenceDate, c.getDateEcheanceSla())
                    : 0L;
            return new CourrierSummaryResponse(
                    c.getId(),
                    c.getDocument().getId(),
                    c.getDocument().getNumeroChrono(),
                    c.getNumeroRegistre(),
                    c.getSens(),
                    c.getDocument().getTitre(),
                    c.getDocument().getDescription(),
                    c.getDocument().getTypeDocument().getCode(),
                    c.getDocument().getUniteEmettriceCode(),
                    c.getDocument().getStatutCycleVie().name(),
                    c.getDocument().getNiveauConfidentialite(),
                    c.getCanal(),
                    c.getPriorite(),
                    c.getCorrespondant() != null ? c.getCorrespondant().getId() : null,
                    c.getCorrespondant() != null ? c.getCorrespondant().getRaisonSociale() : null,
                    c.getReferenceExterne(),
                    c.getDateCourrier(),
                    c.getDateReceptionEnvoi(),
                    c.getDateEcheanceSla(),
                    c.getStatutTraitement(),
                    c.getCourrierLieId(),
                    totalImputations,
                    openImputations,
                    overdue,
                    daysRemaining,
                    c.getDocument().getCreeLe()
            );
        }
    }

    public record CourrierDetailResponse(
            CourrierSummaryResponse courrier,
            List<ImputationNodeResponse> imputations,
            List<CourrierPieceAnnexeResponse> annexes,
            CourrierSummaryResponse courrierLie
    ) {
    }

    public record CourrierBannetteListResponse(
            GecBannetteType bannetteActive,
            List<CourrierSummaryResponse> items,
            Map<GecBannetteType, Long> compteurs
    ) {
    }

    public record UpdateCourrierStatutRequest(
            @NotBlank @Size(max = 40) String statutTraitement
    ) {
    }

    // --- Imputations arborescentes ---

    public record CreateImputationRequest(
            UUID parentImputationId,
            @NotBlank @Size(max = 50) String uniteDestinataireCode,
            @Size(max = 80) String posteDestinataireCode,
            @NotNull ImputationActionType typeAction,
            @Size(max = 1000) String instruction,
            LocalDate dateEcheance
    ) {
    }

    public record UpdateImputationStatutRequest(
            @NotBlank @Size(max = 30) String statut
    ) {
    }

    public record ImputationNodeResponse(
            UUID id,
            UUID courrierId,
            UUID parentImputationId,
            String emetteurId,
            String uniteDestinataireCode,
            String posteDestinataireCode,
            ImputationActionType typeAction,
            String instruction,
            LocalDate dateEcheance,
            String statut,
            Instant creeLe,
            Instant traiteeLe,
            List<ImputationNodeResponse> sousImputations
    ) {
        public static ImputationNodeResponse from(GecImputationEntity entity, List<ImputationNodeResponse> children) {
            return new ImputationNodeResponse(
                    entity.getId(),
                    entity.getCourrier().getId(),
                    entity.getParentImputation() != null ? entity.getParentImputation().getId() : null,
                    entity.getEmetteurId(),
                    entity.getUniteDestinataireCode(),
                    entity.getPosteDestinataireCode(),
                    entity.getTypeAction(),
                    entity.getInstruction(),
                    entity.getDateEcheance(),
                    entity.getStatut(),
                    entity.getCreeLe(),
                    entity.getTraiteeLe(),
                    children
            );
        }
    }

    // --- Bordereaux PDF ---

    public record GenerateBordereauRequest(
            @NotBlank @Size(max = 30) String typeBordereau,
            @Size(max = 50) String uniteDestinataireCode,
            @NotEmpty List<UUID> courrierIds
    ) {
    }

    public record UpdateBordereauRemiseRequest(
            @NotBlank @Size(max = 30) String statutRemise
    ) {
    }

    public record BordereauCourrierItemResponse(
            UUID courrierId,
            String numeroRegistre,
            String titre,
            CourrierSens sens,
            String priorite,
            String correspondantRaisonSociale
    ) {
    }

    public record BordereauResponse(
            UUID id,
            String numeroBordereau,
            String typeBordereau,
            String uniteDestinataireCode,
            UUID documentPdfId,
            String statutRemise,
            String creePar,
            Instant genereLe,
            List<BordereauCourrierItemResponse> courriers
    ) {
        public static BordereauResponse from(GecBordereauEntity entity, List<BordereauCourrierItemResponse> items) {
            return new BordereauResponse(
                    entity.getId(),
                    entity.getNumeroBordereau(),
                    entity.getTypeBordereau(),
                    entity.getUniteDestinataireCode(),
                    entity.getDocumentPdfId(),
                    entity.getStatutRemise(),
                    entity.getCreePar(),
                    entity.getGenereLe(),
                    items
            );
        }
    }

    // --- KPIs SLA & ClickHouse ---

    public record CourrierSlaKpiRow(
            String uniteCode,
            String sens,
            String statutSla,
            long total,
            double avgImputationHeures,
            double avgTraitementHeures
    ) {
    }

    public record CourrierKpiDashboardResponse(
            String analyticsSource,
            long totalCourriers,
            long courriersOuverts,
            long courriersEnRetard,
            long courriersClotures,
            double tauxRespectSlaPct,
            List<CourrierSlaKpiRow> breakdown
    ) {
    }
}
