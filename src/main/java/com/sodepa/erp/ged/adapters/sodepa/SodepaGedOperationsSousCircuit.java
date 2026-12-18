package com.sodepa.erp.ged.adapters.sodepa;

import static com.sodepa.erp.workflow.application.operations.RegleOperation.creation;
import static com.sodepa.erp.workflow.application.operations.RegleOperation.de;
import static com.sodepa.erp.workflow.application.operations.RegleOperation.surObjet;

import com.sodepa.erp.ged.core.application.GedAclService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.application.GedLifecycleService;
import com.sodepa.erp.ged.core.application.GedRetentionService;
import com.sodepa.erp.ged.core.application.GedTypeDocumentService;
import com.sodepa.erp.ged.core.courrier.application.GecCorrespondantService;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.operations.OperationsDeclarees;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Opérations du socle GED soumises au moteur de workflow de SODEPA.
 *
 * <p>Déclarées ici, et non sur les méthodes : le socle reste indépendant de
 * l'hôte. Le droit demandé est celui que la méthode vérifie déjà.</p>
 */
@Component
public class SodepaGedOperationsSousCircuit implements OperationsDeclarees {

    @Override
    public List<Declaration> declarations() {
        return List.of(
                new Declaration(GedAclService.class, "upsertAcl",
                        de("GED_DROITS", "Attribution de droits sur un document ou un dossier", Permissions.MANAGE_GED_ACL)),
                new Declaration(GedAclService.class, "revokeAcl",
                        surObjet("GED_RETRAIT_DROITS", "Retrait de droits sur un document ou un dossier", Permissions.MANAGE_GED_ACL, 0)),
                new Declaration(GedDocumentCoreService.class, "restaurerVersion",
                        surObjet("GED_RESTAURATION_VERSION", "Restauration d'une ancienne version", Permissions.ARCHIVE_DOCUMENT_GED, 0)),
                new Declaration(GedDocumentCoreService.class, "publierExterne",
                        surObjet("GED_PUBLICATION", "Publication externe d'un document", Permissions.PUBLISH_PUBLIC_GED, 0)),
                new Declaration(GedDocumentCoreService.class, "retirerPublicationExterne",
                        surObjet("GED_RETRAIT_PUBLICATION", "Retrait d'une publication externe", Permissions.PUBLISH_PUBLIC_GED, 0)),
                new Declaration(GedDossierService.class, "createDossier",
                        creation("GED_CREATION_DOSSIER", "Création d'un dossier documentaire", Permissions.MANAGE_GED_DOSSIERS,
                                SodepaGedReglesCreation.DOSSIER, 0)),
                new Declaration(GedDossierService.class, "updateDossier",
                        surObjet("GED_MODIFICATION_DOSSIER", "Modification d'un dossier documentaire", Permissions.MANAGE_GED_DOSSIERS, 0)),
                new Declaration(GedLifecycleService.class, "archiverProbantWorm",
                        surObjet("GED_ARCHIVAGE_PROBANT", "Archivage probant d'un document", Permissions.ARCHIVE_DOCUMENT_GED, 0)),
                new Declaration(GedLifecycleService.class, "marquerObsolete",
                        surObjet("GED_OBSOLETE", "Document déclaré obsolète", Permissions.ARCHIVE_DOCUMENT_GED, 0)),
                new Declaration(GedRetentionService.class, "setLegalHold",
                        surObjet("GED_GEL_JURIDIQUE", "Gel juridique d'un document", Permissions.DELETE_DOCUMENT_GED, 0)),
                new Declaration(GedRetentionService.class, "proposerElimination",
                        creation("GED_PROPOSITION_ELIMINATION", "Proposition d'élimination de documents", Permissions.DELETE_DOCUMENT_GED,
                                SodepaGedReglesCreation.ELIMINATION, 0)),
                new Declaration(GedTypeDocumentService.class, "createType",
                        creation("GED_CREATION_TYPE", "Création d'un type de document", Permissions.ADMIN_GED_TYPES,
                                SodepaGedReglesCreation.TYPE_DOCUMENT, 0)),
                new Declaration(GedTypeDocumentService.class, "updateType",
                        surObjet("GED_MODIFICATION_TYPE", "Modification d'un type de document", Permissions.ADMIN_GED_TYPES, 0)),
                new Declaration(GecCorrespondantService.class, "create",
                        creation("GEC_CREATION_CORRESPONDANT", "Création d'un correspondant", Permissions.MANAGE_GEC_COURRIER,
                                SodepaGedReglesCreation.CORRESPONDANT, 0)),
                new Declaration(GecCorrespondantService.class, "update",
                        surObjet("GEC_MODIFICATION_CORRESPONDANT", "Modification d'un correspondant", Permissions.MANAGE_GEC_COURRIER, 0)),
                new Declaration(GecCorrespondantService.class, "setActif",
                        surObjet("GEC_STATUT_CORRESPONDANT", "Activation ou désactivation d'un correspondant", Permissions.MANAGE_GEC_COURRIER, 0)));
    }
}
