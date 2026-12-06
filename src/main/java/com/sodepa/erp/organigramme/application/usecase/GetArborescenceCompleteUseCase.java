package com.sodepa.erp.organigramme.application.usecase;

import com.sodepa.erp.organigramme.application.outputs.ArborescenceNoeudOutput;
import com.sodepa.erp.organigramme.application.ports.OrganigrammePort;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Arborescence complète de l'organigramme.
 * <p>
 * Seul cas d'utilisation de l'organigramme qui contrôle lui-même la permission :
 * l'adaptateur met l'arbre en cache ({@code organigramme-tree}), et une réponse
 * servie par le cache n'exécute pas sa méthode, donc pas son contrôle.
 */
@Service
@RequiredArgsConstructor
public class GetArborescenceCompleteUseCase {

    private final OrganigrammePort organigrammePort;
    private final UtilsService utilsService;

    public List<ArborescenceNoeudOutput> execute() {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        return organigrammePort.getArborescenceComplete();
    }
}
