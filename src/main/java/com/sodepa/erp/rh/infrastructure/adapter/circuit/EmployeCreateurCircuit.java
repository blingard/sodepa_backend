package com.sodepa.erp.rh.infrastructure.adapter.circuit;

import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationEmploye;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.UnitesReferencesCircuit;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.rh.infrastructure.entities.Sexe;
import com.sodepa.erp.rh.infrastructure.entities.SituationMatrimoniale;
import com.sodepa.erp.rh.infrastructure.entities.TypeContrat;
import com.sodepa.erp.rh.presentation.requests.CreerEmployeRequest;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import com.sodepa.erp.workflow.application.creation.LibelleChamp;

/**
 * Recrutement d'un employé par une étape de circuit : la création est la
 * finalisation d'un recrutement approuvé (compte neuf, Keycloak, boîte
 * professionnelle, dossier et contrat). Matricule et numéro de contrat sont
 * attribués par le module.
 */
@Component
@RequiredArgsConstructor
public class EmployeCreateurCircuit
        implements CreateurEntite<EmployeCreateurCircuit.CreationEmployeCircuit> {

    public record CreationEmployeCircuit(
            @NotBlank @Size(max = 100) String nom,
            @NotBlank @Size(max = 100) String prenom,
            @NotNull Sexe sexe,
            @NotNull LocalDate dateNaissance,
            @Size(max = 100) String lieuNaissance,
            @NotNull SituationMatrimoniale situationMatrimoniale,
            @LibelleChamp("Nombre d'enfants à charge") Integer nombreEnfantsACharge,
            @Email @Size(max = 150) String email,
            @Size(max = 50) String telephone,
            @Size(max = 255) String adresse,
            @Size(max = 50) String numeroCnps,
            @Size(max = 50) String compteBancaireRib,
            @Size(max = 100) String banqueNom,
            @NotNull TypeContrat typeContrat,
            @NotNull LocalDate dateEmbauche,
            LocalDate dateFinEssai,
            LocalDate dateFinContrat,
            @NotNull UUID uniteOrganisationnelleId,
            @NotNull Integer categorie,
            @NotBlank @Size(max = 2) String echelon
    ) {
    }

    private final RhService rhService;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final RegleCreationEmploye regleEmploye;

    @Override
    public String type() {
        return "EMPLOYE";
    }

    @Override
    public Class<CreationEmployeCircuit> formulaire() {
        return CreationEmployeCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "uniteOrganisationnelleId", ReferenceCible.parId(UnitesReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API : e-mail du compte, échelon, unité, employé de
     * même identité. L'unité peut naître dans le même circuit : sans elle, le
     * reste du recrutement est déjà contrôlé. Le matricule est attribué à la création.
     */
    @Override
    public RegleDeCreation<CreationEmployeCircuit> regle() {
        return regleEmploye.pour(f -> requete(f,
                uniteRepository.existsById(f.uniteOrganisationnelleId()) ? f.uniteOrganisationnelleId() : null));
    }

    @Override
    public String creer(CreationEmployeCircuit f, ContexteCreation contexte) {
        return rhService.creerEmployeDepuisCircuit(
                requete(f, f.uniteOrganisationnelleId()), contexte.instanceId(), contexte.checkerId()).toString();
    }

    private static CreerEmployeRequest requete(CreationEmployeCircuit f, UUID uniteId) {
        return CreerEmployeRequest.builder()
                .nom(f.nom())
                .prenom(f.prenom())
                .sexe(f.sexe())
                .dateNaissance(f.dateNaissance())
                .lieuNaissance(f.lieuNaissance())
                .situationMatrimoniale(f.situationMatrimoniale())
                .nombreEnfantsACharge(f.nombreEnfantsACharge() != null ? f.nombreEnfantsACharge() : 0)
                .email(f.email())
                .telephone(f.telephone())
                .adresse(f.adresse())
                .numeroCnps(f.numeroCnps())
                .compteBancaireRib(f.compteBancaireRib())
                .banqueNom(f.banqueNom())
                .typeContrat(f.typeContrat())
                .dateEmbauche(f.dateEmbauche())
                .dateFinEssai(f.dateFinEssai())
                .dateFinContrat(f.dateFinContrat())
                .uniteOrganisationnelleId(uniteId)
                .categorie(f.categorie())
                .echelon(f.echelon().trim())
                .build();
    }
}
