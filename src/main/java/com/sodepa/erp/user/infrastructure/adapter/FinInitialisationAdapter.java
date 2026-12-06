package com.sodepa.erp.user.infrastructure.adapter;

import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.application.outputs.FinInitialisationOutput;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Fin du démarrage d'une base : désactive les comptes racines (RG-HAB-011).
 * <p>
 * Les racines {@code admin_maker} et {@code admin_checker} détiennent toutes les
 * habilitations ; elles servent à construire l'organigramme, recruter et
 * affecter les premiers employés. Les laisser actives laisserait deux comptes
 * tout-puissants en production. Les désactiver trop tôt enfermerait dehors :
 * plus personne ne pourrait créer de compte ni affecter un poste, deux
 * écritures en maker-checker, qui demandent un initiateur et un valideur
 * distincts.
 * </p>
 * <p>
 * L'action est donc explicite, réservée aux racines, et ne réussit que si, pour
 * chaque circuit indispensable, deux employés actifs et distincts peuvent par
 * leur poste l'un soumettre et l'autre valider. Elle remplace le déclenchement
 * qui suivait la validation de toute création de compte : il faisait de chaque
 * nouveau compte le titulaire du poste DG, sans garde.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FinInitialisationAdapter {

    /**
     * Circuits qu'il faut pouvoir faire tourner après les racines : un initiateur
     * et un valideur distincts pour chacun.
     */
    static final List<Circuit> CIRCUITS_INDISPENSABLES = List.of(
            new Circuit("Création des comptes", Permissions.INIT_CREATE_USER, Permissions.VALIDATE_OR_REJECT_USER),
            new Circuit("Modification des comptes", Permissions.INIT_UPDATE_USER, Permissions.VALIDATE_OR_REJECT_USER),
            new Circuit("Affectation aux postes", Permissions.CREATE_AFFECTATION, Permissions.VALIDATE_AFFECTATION)
    );

    record Circuit(String libelle, Permissions soumission, Permissions validation) {}

    private final UserRepository userRepository;
    private final UtilsService utilsService;
    private final UserManagementEnginePort userManagementEnginePort;
    private final KeycloakProvisioningPort keycloakProvisioningPort;

    @Transactional
    public FinInitialisationOutput terminer() {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        UUID appelant = utilsService.getCurrentUserIdOrNull();
        boolean racine = appelant != null && userRepository.findById(appelant).map(UtilisateurEntity::estCompteRacine).orElse(false);
        if (!racine) {
            throw new AccesRefuseException("Seuls les comptes racines terminent l'initialisation.");
        }

        List<UtilisateurEntity> racinesActives = UtilisateurEntity.COMPTES_RACINES.stream()
                .map(userRepository::findByUsername)
                .flatMap(Optional::stream)
                .filter(UtilisateurEntity::isActif)
                .sorted(Comparator.comparing(UtilisateurEntity::getUsername))
                .toList();

        List<String> manquants = circuitsSansRelais();
        if (!manquants.isEmpty()) {
            throw new ConflitMetierException("RELAIS_INCOMPLET",
                    "Les comptes racines restent actifs : aucun couple d'employés distincts ne peut encore soumettre et valider "
                            + String.join(", ", manquants).toLowerCase(Locale.ROOT) + ".",
                    Map.of("circuitsSansRelais", manquants));
        }

        List<String> desactives = new ArrayList<>();
        for (UtilisateurEntity compte : racinesActives) {
            compte.setActif(false);
            userRepository.save(compte);
            userManagementEnginePort.evictAuthCache(compte.getId());
            try {
                keycloakProvisioningPort.setUserActive(compte.getUsername(), false);
            } catch (Exception e) {
                log.warn("Désactivation Keycloak de '{}' impossible : {}", compte.getUsername(), e.getMessage());
            }
            desactives.add(compte.getUsername());
        }
        log.info("Initialisation terminée : comptes racines désactivés {}.", desactives);
        return new FinInitialisationOutput(desactives);
    }

    /** Libellés des circuits qu'aucun couple d'employés actifs distincts ne peut faire tourner. */
    private List<String> circuitsSansRelais() {
        Map<UUID, Set<Permissions>> droits = new HashMap<>();
        for (UtilisateurEntity employe : userRepository.findByNatureCompteAndActifTrue(NatureCompte.EMPLOYE)) {
            droits.put(employe.getId(), userManagementEnginePort.resolveEffectivePermissions(employe.getId()));
        }
        List<String> manquants = new ArrayList<>();
        for (Circuit circuit : CIRCUITS_INDISPENSABLES) {
            boolean relais = droits.entrySet().stream()
                    .filter(i -> i.getValue().contains(circuit.soumission()))
                    .anyMatch(i -> droits.entrySet().stream()
                            .anyMatch(v -> !v.getKey().equals(i.getKey()) && v.getValue().contains(circuit.validation())));
            if (!relais) {
                manquants.add(circuit.libelle());
            }
        }
        return manquants;
    }
}
