package com.sodepa.erp.budgetaire.depense.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.UUID;

/**
 * Pièces jointes des dépenses, archivées dans la GED (CT-BUD-06).
 *
 * <p>
 * Une pièce est un PDF ou une photo : beaucoup d'unités envoient une pro forma
 * photographiée. Le format se lit dans le contenu, jamais dans le nom du
 * fichier. L'appelant a contrôlé les droits et relie la pièce à son objet.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class PiecesDepense {

    private static final long TAILLE_MAX = 10L * 1024 * 1024;
    /** Conservation des pièces de commande : dix ans (§ 8 de la spécification). */
    private static final int CONSERVATION_ANNEES = 10;

    private final GedService ged;
    private final DocumentGedRepository documentRepository;

    /**
     * @param categorie   type de pièce, tel que la GED le classe
     * @param description ce que dit la GED de la pièce, avec le numéro de son dossier
     */
    public DocumentGedEntity archiver(MultipartFile fichier, String typeEntite, UUID entiteId, String categorie,
                                      String description) {
        if (fichier == null || fichier.isEmpty()) {
            throw new RequeteInvalideException("PIECE_OBLIGATOIRE", "Joignez la pièce.");
        }
        if (fichier.getSize() > TAILLE_MAX) {
            throw new RequeteInvalideException("PIECE_TROP_VOLUMINEUSE", "Une pièce ne dépasse pas 10 Mo.");
        }
        return ged.archiverPieceMetier(fichier, extension(fichier), typeEntite, entiteId, categorie, description,
                "budget;" + categorie.toLowerCase(Locale.ROOT), CONSERVATION_ANNEES);
    }

    /** Contenu d'une pièce, relu dans la GED ; son type vient du contenu, pas de ce qu'a déclaré l'auteur. */
    public FichierExport lire(UUID documentId) {
        DocumentGedEntity document = documentRepository.findById(documentId)
                .orElseThrow(() -> new RessourceIntrouvableException("Cette pièce n'existe pas."));
        byte[] contenu = ged.lireContenu(document);
        String type = switch (extension(contenu)) {
            case "pdf" -> "application/pdf";
            case "png" -> "image/png";
            case "jpg" -> "image/jpeg";
            case null, default -> "application/octet-stream";
        };
        return new FichierExport(document.getNomFichier(), type, contenu);
    }

    private static String extension(MultipartFile fichier) {
        String extension;
        try (InputStream flux = fichier.getInputStream()) {
            extension = extension(flux.readNBytes(8));
        } catch (IOException e) {
            throw new RequeteInvalideException("PIECE_ILLISIBLE", "Le fichier joint est illisible : renvoyez-le.");
        }
        if (extension == null) {
            throw new RequeteInvalideException("PIECE_FORMAT", "Joignez la pièce au format PDF, JPG ou PNG.");
        }
        return extension;
    }

    private static String extension(byte[] debut) {
        if (commencePar(debut, '%', 'P', 'D', 'F')) {
            return "pdf";
        }
        if (commencePar(debut, 0x89, 'P', 'N', 'G')) {
            return "png";
        }
        return commencePar(debut, 0xFF, 0xD8, 0xFF) ? "jpg" : null;
    }

    private static boolean commencePar(byte[] contenu, int... signature) {
        if (contenu.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((contenu[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
