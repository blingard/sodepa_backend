package com.sodepa.erp.budgetaire.campagne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ObjetPiece;
import com.sodepa.erp.budgetaire.campagne.application.outputs.PieceCampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.PieceCampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.PieceCampagneRepository;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.PiecesDepense;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.workflow.application.creation.FichierEnMemoire;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Pièces de la campagne : dépôt dans la GED, liste et lecture. */
@Component
@RequiredArgsConstructor
public class PiecesCampagne {

    private static final String TYPE_GED = "BUDGET_CAMPAGNE";

    private final PieceCampagneRepository pieceRepository;
    private final PiecesDepense pieces;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** @param description ce que la GED dit de la pièce, avec l'année de la campagne */
    public PieceCampagneEntity deposer(UUID exerciceId, ObjetPiece objet, UUID objetId, MultipartFile fichier,
                                       String description) {
        DocumentGedEntity document = pieces.archiver(fichier, TYPE_GED, objetId, objet.name(), description);
        return pieceRepository.save(PieceCampagneEntity.builder().id(UUID.randomUUID()).exerciceId(exerciceId)
                .objet(objet).objetId(objetId).nom(document.getNomFichier()).documentId(document.getId())
                .deposeePar(utilsService.getCurrentUserData().userId()).deposeeLe(horloge.instant()).build());
    }

    /** Acte que l'ERP édite et que le DG vient de signer. */
    UUID archiverActe(UUID objetId, String nom, byte[] pdf, String description) {
        return pieces.archiver(new FichierEnMemoire("document", nom, "application/pdf", pdf), TYPE_GED, objetId,
                "ACTE", description).getId();
    }

    public Map<UUID, List<PieceCampagneOutput>> parObjet(Collection<UUID> objetIds) {
        List<PieceCampagneEntity> deposees = objetIds.isEmpty() ? List.of()
                : pieceRepository.findByObjetIdInOrderByDeposeeLe(objetIds);
        NomsActeurs noms = circuit.noms(deposees.stream().map(PieceCampagneEntity::getDeposeePar));
        return deposees.stream().collect(Collectors.groupingBy(PieceCampagneEntity::getObjetId,
                Collectors.mapping(p -> new PieceCampagneOutput(p.getId(), p.getNom(), noms.de(p.getDeposeePar()),
                        p.getDeposeeLe()), Collectors.toList())));
    }

    public PieceCampagneEntity trouver(UUID exerciceId, UUID pieceId) {
        return pieceRepository.findById(pieceId).filter(p -> p.getExerciceId().equals(exerciceId))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette pièce n'existe pas."));
    }

    public FichierExport lire(UUID documentId) {
        return pieces.lire(documentId);
    }
}
