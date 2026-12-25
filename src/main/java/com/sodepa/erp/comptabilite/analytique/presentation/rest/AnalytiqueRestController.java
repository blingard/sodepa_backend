package com.sodepa.erp.comptabilite.analytique.presentation.rest;

import com.sodepa.erp.comptabilite.analytique.application.usecase.AnalytiqueUseCase;
import com.sodepa.erp.comptabilite.analytique.infrastructure.entities.AxeAnalytiqueEntity;
import com.sodepa.erp.comptabilite.analytique.infrastructure.entities.SectionAnalytiqueEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.LigneEcritureEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST exposant les API de configuration et d'imputation de la comptabilité analytique.
 */
@RestController
@RequestMapping("/api/comptabilite/analytique")
@RequiredArgsConstructor
public class AnalytiqueRestController {

    /**
     * Cas d'usage de la comptabilité analytique multi-axes.
     */
    private final AnalytiqueUseCase analytiqueUseCase;

    /**
     * Crée un nouvel axe analytique.
     * 
     * @param request le DTO contenant le code et l'intitulé de l'axe
     * @return la réponse HTTP contenant l'axe analytique créé ou un message d'erreur
     */
    /** Contrôle une création d'axe sans rien écrire : refus et doublon probable (même intitulé). */
    @PostMapping("/axes/verifier-creation")
    @PreAuthorize("hasAuthority('MANAGE_ANALYTIQUE')")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationAxe(
            @RequestBody AnalytiqueUseCase.AxeRequest request) {
        return analytiqueUseCase.verifierCreationAxe(request);
    }

    /** Contrôle une création de section sans rien écrire : refus et doublon probable (même intitulé dans l'axe). */
    @PostMapping("/axes/{axeId}/sections/verifier-creation")
    @PreAuthorize("hasAuthority('MANAGE_ANALYTIQUE')")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationSection(
            @PathVariable UUID axeId, @RequestBody AnalytiqueUseCase.SectionRequest request) {
        return analytiqueUseCase.verifierCreationSection(axeId, request);
    }

    @PostMapping("/axes")
    @PreAuthorize("hasAuthority('MANAGE_ANALYTIQUE')")
    public ResponseEntity<?> createAxe(@Valid @RequestBody AnalytiqueUseCase.AxeRequest request) {
        try {
            AxeAnalytiqueEntity axe = analytiqueUseCase.creerAxe(request);
            return ResponseEntity.ok(axe);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Liste tous les axes analytiques configurés dans le système.
     * 
     * @return la liste des axes analytiques
     */
    @GetMapping("/axes")
    @PreAuthorize("hasAuthority('VIEW_ANALYTIQUE')")
    public ResponseEntity<List<AxeAnalytiqueEntity>> listerAxes() {
        return ResponseEntity.ok(analytiqueUseCase.listerAxes());
    }

    /**
     * Active ou désactive un axe analytique.
     * 
     * @param id l'identifiant unique de l'axe
     * @param actif l'état d'activation (true/false)
     * @return la réponse HTTP contenant l'axe mis à jour ou une erreur
     */
    @PutMapping("/axes/{id}/statut")
    @PreAuthorize("hasAuthority('MANAGE_ANALYTIQUE')")
    public ResponseEntity<?> modifierStatutAxe(@PathVariable UUID id, @RequestParam boolean actif) {
        try {
            AxeAnalytiqueEntity axe = analytiqueUseCase.modifierStatutAxe(id, actif);
            return ResponseEntity.ok(axe);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Crée une nouvelle section analytique rattachée à un axe.
     * 
     * @param axeId l'identifiant unique de l'axe analytique parent
     * @param request le DTO contenant le code et l'intitulé de la section
     * @return la section analytique créée ou une erreur
     */
    @PostMapping("/axes/{axeId}/sections")
    @PreAuthorize("hasAuthority('MANAGE_ANALYTIQUE')")
    public ResponseEntity<?> creerSection(@PathVariable UUID axeId, @Valid @RequestBody AnalytiqueUseCase.SectionRequest request) {
        try {
            request.setAxeId(axeId);
            SectionAnalytiqueEntity section = analytiqueUseCase.creerSection(axeId, request);
            return ResponseEntity.ok(section);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Liste toutes les sections analytiques rattachées à un axe.
     * 
     * @param axeId l'identifiant unique de l'axe
     * @return la liste des sections rattachées
     */
    @GetMapping("/axes/{axeId}/sections")
    @PreAuthorize("hasAuthority('VIEW_ANALYTIQUE')")
    public ResponseEntity<List<SectionAnalytiqueEntity>> listerSectionsParAxe(@PathVariable UUID axeId) {
        return ResponseEntity.ok(analytiqueUseCase.listerSectionsParAxe(axeId));
    }

    /**
     * Active ou désactive une section analytique spécifique.
     * 
     * @param id l'identifiant unique de la section
     * @param actif l'état d'activation (true/false)
     * @return la section analytique mise à jour ou une erreur
     */
    @PutMapping("/sections/{id}/statut")
    @PreAuthorize("hasAuthority('MANAGE_ANALYTIQUE')")
    public ResponseEntity<?> modifierStatutSection(@PathVariable UUID id, @RequestParam boolean actif) {
        try {
            SectionAnalytiqueEntity section = analytiqueUseCase.modifierStatutSection(id, actif);
            return ResponseEntity.ok(section);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Ventile une charge ou un produit sur différentes sections analytiques.
     * 
     * @param ligneId l'identifiant unique de la ligne d'écriture comptable d'origine
     * @param request la liste des pourcentages de répartition par section
     * @return la ligne d'écriture ventilée ou une erreur
     */
    @PostMapping("/lignes/{ligneId}/ventiler")
    @PreAuthorize("hasAuthority('MANAGE_ANALYTIQUE')")
    public ResponseEntity<?> ventilerLigne(@PathVariable UUID ligneId, @Valid @RequestBody List<AnalytiqueUseCase.VentilationRequest> request) {
        try {
            LigneEcritureEntity ligne = analytiqueUseCase.ventilerLigne(ligneId, request);
            return ResponseEntity.ok(ligne);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
