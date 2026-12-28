package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.PiecesDepense;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.BonCommandeEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.BonCommandeRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.creation.FichierEnMemoire;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Édition et archivage du bon d'engagement et du bon de commande (US-BUD-210).
 *
 * <p>
 * La première édition d'un bon signé est archivée dans la GED ; les suivantes
 * rendent ce même document, pour que l'original ne change plus. Un bon non
 * signé ne donne qu'un aperçu marqué « projet », qui n'est pas archivé.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EditionEngagementAdapter {

    private final EngagementRepository engagementRepository;
    private final BonCommandeRepository bonCommandeRepository;
    private final DossierEngagement dossiers;
    private final PdfEngagement pdf;
    private final PiecesDepense pieces;
    private final UtilsService utilsService;

    @Transactional
    public FichierExport editer(UUID engagementId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        EngagementEntity be = dossiers.aModifier(engagementId);
        if (be.getSigneLe() == null) {
            return new FichierExport(be.getNumero() + "-projet.pdf", "application/pdf",
                    pdf.bonEngagement(dossiers.detail(be), true));
        }
        return original(be.getDocumentId(), be.getNumero(), () -> pdf.bonEngagement(dossiers.detail(be), false),
                contenu -> {
                    be.setDocumentId(archiver(be, be.getNumero(), "BON_ENGAGEMENT", contenu));
                    engagementRepository.saveAndFlush(be);
                });
    }

    @Transactional
    public FichierExport editerCommande(UUID engagementId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        EngagementEntity be = dossiers.aModifier(engagementId);
        BonCommandeEntity commande = bonCommandeRepository.findByEngagementId(be.getId())
                .orElseThrow(() -> new RessourceIntrouvableException("Le bon " + be.getNumero()
                        + " n'a pas de bon de commande."));
        return original(commande.getDocumentId(), commande.getNumero(), () -> pdf.bonCommande(dossiers.detail(be)),
                contenu -> {
                    commande.setDocumentId(archiver(be, commande.getNumero(), "BON_COMMANDE", contenu));
                    bonCommandeRepository.saveAndFlush(commande);
                });
    }

    /** Document archivé ; édité et archivé s'il ne l'est pas, réédité si le stockage ne le rend pas. */
    private FichierExport original(UUID documentId, String numero, Supplier<byte[]> edition, Consumer<byte[]> archivage) {
        if (documentId != null) {
            try {
                return pieces.lire(documentId);
            } catch (ServiceIndisponibleException e) {
                log.warn("{} réédité : son original n'est pas disponible dans le stockage.", numero);
                return new FichierExport(numero + ".pdf", "application/pdf", edition.get());
            }
        }
        byte[] contenu = edition.get();
        archivage.accept(contenu);
        return new FichierExport(numero + ".pdf", "application/pdf", contenu);
    }

    private UUID archiver(EngagementEntity be, String numero, String categorie, byte[] contenu) {
        return pieces.archiver(new FichierEnMemoire("document", numero + ".pdf", "application/pdf", contenu),
                EtablissementEngagement.TYPE_GED, be.getId(), categorie, "Original édité de " + numero).getId();
    }
}
