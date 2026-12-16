package com.sodepa.erp.organigramme.infrastructure.adapter.circuit;

import com.sodepa.erp.organigramme.application.inputs.AffecterCollaborateurInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.adapter.circuit.EmployeReferencesCircuit;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Affectation d'un collaborateur à un poste par une étape de circuit : effectif
 * budgété, poste unique de titulaire et unité de l'employé sont ceux du module.
 */
@Component
@RequiredArgsConstructor
public class AffectationPosteCreateurCircuit
        implements CreateurEntite<AffectationPosteCreateurCircuit.CreationAffectationPosteCircuit> {

    public record CreationAffectationPosteCircuit(
            @NotNull UUID employeId,
            @NotNull UUID posteId,
            @NotNull TypeAffectation typeAffectation,
            @NotNull LocalDate dateDebut,
            LocalDate dateFin,
            @Size(max = 150) String referenceDecision
    ) {
    }

    private final OrganigrammeAdapter organigrammeAdapter;
    private final EmployeRepository employeRepository;
    private final PosteRepository posteRepository;

    @Override
    public String type() {
        return "AFFECTATION_POSTE";
    }

    @Override
    public Class<CreationAffectationPosteCircuit> formulaire() {
        return CreationAffectationPosteCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "employeId", ReferenceCible.parId(EmployeReferencesCircuit.TYPE),
                "posteId", ReferenceCible.parId(PostesReferencesCircuit.TYPE));
    }

    /** Employé ou poste peuvent naître dans le même circuit : les règles sont alors celles de la création. */
    @Override
    public void verifier(CreationAffectationPosteCircuit f) {
        if (f.dateFin() != null && f.dateFin().isBefore(f.dateDebut())) {
            throw new RequeteInvalideException("PERIODE_INVALIDE",
                    "La date de fin de l'affectation précède sa date de début.");
        }
        if (!employeRepository.existsById(f.employeId()) || !posteRepository.existsById(f.posteId())) {
            return;
        }
        organigrammeAdapter.controlerAffectation(entree(f));
    }

    @Override
    public String creer(CreationAffectationPosteCircuit f, ContexteCreation contexte) {
        return organigrammeAdapter.affecterDepuisCircuit(entree(f)).toString();
    }

    private static AffecterCollaborateurInput entree(CreationAffectationPosteCircuit f) {
        return new AffecterCollaborateurInput(f.employeId(), f.posteId(), f.typeAffectation(), f.dateDebut(),
                f.dateFin(), f.referenceDecision());
    }
}
