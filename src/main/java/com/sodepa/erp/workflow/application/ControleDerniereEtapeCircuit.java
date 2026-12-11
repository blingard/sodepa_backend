package com.sodepa.erp.workflow.application;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.infrastructure.entities.TypeEtapeWorkflow;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeActeurDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Refuse, à l'enregistrement d'un circuit, une dernière étape dont un valideur
 * ne pourrait pas appliquer la décision.
 * <p>
 * Depuis que le workflow applique la décision sous l'identité réelle du
 * dernier valideur, celui-ci doit détenir la permission de décision de l'objet
 * (voir {@link PermissionsDeDecision}). Sans elle, le circuit va jusqu'au bout
 * puis la décision est refusée : la demande reste bloquée. Mieux vaut le dire
 * à celui qui configure le circuit, par un 400.
 * </p>
 * <p>
 * Seuls les acteurs désignés nommément (utilisateur, employé) ou par poste
 * sont contrôlés. Un acteur désigné par une règle (hiérarchie, unité) n'est
 * connu qu'à l'exécution : il n'est pas contrôlé ici. Un poste convient si sa
 * fonction porte la permission (permissions propres ou profils rattachés), ou
 * si l'un de ses titulaires actifs la détient.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class ControleDerniereEtapeCircuit {

    private final UserManagementEnginePort userManagementEngine;
    private final AffectationPosteRepository affectationPosteRepository;
    private final ProfilPosteRepository profilPosteRepository;

    /**
     * @throws RequeteInvalideException code {@code VALIDEUR_FINAL_SANS_PERMISSION}
     *                                  si un acteur de la dernière étape ne peut pas décider
     */
    public void verifier(WorkflowDefinitionEntity circuit) {
        Optional<MakerCheckerEntityName> objet = objetDuCircuit(circuit);
        if (objet.isEmpty()) {
            return;
        }
        Optional<Permissions> permission = PermissionsDeDecision.pour(objet.get());
        if (permission.isEmpty()) {
            return;
        }
        Optional<WorkflowEtapeDefinitionEntity> derniere = circuit.getEtapes().stream()
                .filter(WorkflowEtapeDefinitionEntity::isActif)
                .filter(e -> e.getOrdre() != null)
                .max(Comparator.comparing(WorkflowEtapeDefinitionEntity::getOrdre));
        if (derniere.isEmpty() || derniere.get().getTypeEtape() == TypeEtapeWorkflow.CONTROLE_AUTO) {
            return;
        }

        List<String> sansPermission = new ArrayList<>();
        for (WorkflowEtapeActeurDefinitionEntity acteur : derniere.get().getActeurs()) {
            if (!acteur.isActif()) {
                continue;
            }
            String refus = refus(acteur, permission.get());
            if (refus != null) {
                sansPermission.add(refus);
            }
        }
        if (!sansPermission.isEmpty()) {
            throw new RequeteInvalideException("VALIDEUR_FINAL_SANS_PERMISSION", String.format(
                    "La dernière étape « %s » ne pourrait pas aboutir : %s ne détien%s pas la permission %s, "
                            + "exigée pour décider un objet %s. Donnez-la au valideur, ou placez-le à une étape antérieure.",
                    derniere.get().getIntitule(), String.join(", ", sansPermission),
                    sansPermission.size() > 1 ? "nent" : "t", permission.get().name(), objet.get().name()));
        }
    }

    /**
     * Objet décidé par le circuit : son métier porte le nom de l'objet, ou,
     * à défaut, son code ({@code WF-METIER-X}, {@code WF-X} ou {@code X}),
     * comme dans la recherche du circuit à la soumission.
     */
    static Optional<MakerCheckerEntityName> objetDuCircuit(WorkflowDefinitionEntity circuit) {
        if (circuit.getMetier() != null) {
            String codeMetier = circuit.getMetier().getCode();
            Optional<MakerCheckerEntityName> parMetier = enObjet(codeMetier != null && codeMetier.startsWith("METIER_")
                    ? codeMetier.substring("METIER_".length()) : codeMetier);
            if (parMetier.isPresent()) {
                return parMetier;
            }
        }
        String code = circuit.getCode();
        if (code == null) {
            return Optional.empty();
        }
        for (String prefixe : List.of("WF-METIER-", "WF-")) {
            if (code.startsWith(prefixe)) {
                return enObjet(code.substring(prefixe.length()));
            }
        }
        return enObjet(code);
    }

    private static Optional<MakerCheckerEntityName> enObjet(String nom) {
        if (nom == null || nom.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(MakerCheckerEntityName.valueOf(nom.trim().toUpperCase()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Libellé de l'acteur s'il ne peut pas décider ; {@code null} s'il le peut ou n'est connu qu'à l'exécution. */
    private String refus(WorkflowEtapeActeurDefinitionEntity acteur, Permissions permission) {
        UtilisateurEntity utilisateur = acteur.getUtilisateur() != null ? acteur.getUtilisateur()
                : acteur.getEmploye() != null ? acteur.getEmploye().getUtilisateur() : null;
        if (utilisateur != null) {
            return userManagementEngine.resolveEffectivePermissions(utilisateur.getId()).contains(permission)
                    ? null : utilisateur.getUsername();
        }
        PosteEntity poste = acteur.getPoste();
        if (poste != null) {
            return posteDecide(poste, permission) ? null : "le poste " + poste.getCodePoste();
        }
        return null;
    }

    private boolean posteDecide(PosteEntity poste, Permissions permission) {
        if (poste.getPermissions() != null && poste.getPermissions().contains(permission)) {
            return true;
        }
        for (ProfilPosteEntity rattachement : profilPosteRepository.findByPosteId(poste.getId())) {
            if (rattachement.getProfil() != null && rattachement.getProfil().isActif()
                    && rattachement.getProfil().getPermissions().contains(permission)) {
                return true;
            }
        }
        for (AffectationPosteEntity titulaire : affectationPosteRepository.findByPosteIdAndStatut(poste.getId(), StatutAffectation.ACTIF)) {
            if (titulaire.compte() != null
                    && userManagementEngine.resolveEffectivePermissions(titulaire.compte().getId()).contains(permission)) {
                return true;
            }
        }
        return false;
    }
}
