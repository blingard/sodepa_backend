package com.sodepa.erp.messagerie.infrastructure;

import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedFileSecurityValidator;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.courrier.application.GecCourrierService;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.CourrierSens;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.spi.GedPdfConversionPort;
import com.sodepa.erp.messagerie.application.ClassementDocumentaire;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Le classement d'un mail, fait par la GEC (courrier arrivé) ou la GED (document). */
@Component
@RequiredArgsConstructor
public class ClassementGedGec implements ClassementDocumentaire {

    /** Lien d'une annexe vers le document principal d'un mail classé en GED. */
    static final String CIBLE_DOCUMENT = "GED_DOCUMENT";
    static final String ROLE_PIECE = "PIECE_JOINTE_COURRIEL";

    private final GecCourrierService courriers;
    private final GedDocumentCoreService documents;
    private final GedPdfConversionPort conversion;
    private final GedProperties proprietes;

    @Override
    public byte[] pdf(String html) {
        try {
            return conversion.convertToPdfA2b("courriel.html", "text/html",
                    html.getBytes(StandardCharsets.UTF_8)).pdfBytes();
        } catch (ResponseStatusException e) {
            throw new ServiceIndisponibleException("CONVERSION_PDF_INDISPONIBLE",
                    "Le mail n'a pas pu être mis en PDF : le service de conversion ne répond pas.");
        }
    }

    @Override
    public Optional<String> refus(Fichier fichier) {
        try {
            GedFileSecurityValidator.validateAndBuffer(fichier.nom(), new ByteArrayInputStream(fichier.contenu()),
                    proprietes.getStorage().getMaxFileSizeMb());
            return Optional.empty();
        } catch (GedValidationException e) {
            return Optional.of(e.getMessage());
        }
    }

    @Override
    @Transactional
    public Classe courrier(Courrier c, String adresseIp) {
        GecDtos.CourrierDetailResponse detail = courriers.enregistrerCourrier(
                new GecCourrierService.RegisterCourrierCommand(
                        CourrierSens.ARRIVEE, c.titre(), c.description(), c.dossierId(), c.correspondantId(),
                        null, c.uniteDestinataireCode(), "EMAIL", c.priorite(),
                        niveau(c.niveauConfidentialite()), c.referenceExterne(), c.dateCourrier(),
                        c.dateReception(), null, null, true, false, c.principal().nom(),
                        c.principal().contenu(),
                        c.annexes().stream()
                                .map(a -> new GecCourrierService.AnnexUpload(a.nom(), a.contenu()))
                                .toList(),
                        c.expediteur()),
                adresseIp);
        return new Classe(detail.courrier().id(), detail.courrier().documentId(), detail.courrier().numeroRegistre());
    }

    @Override
    @Transactional
    public Classe document(Document d, String adresseIp) {
        GedDocumentCoreService.DocumentCreationResult principal = documents.creerDocument(
                commande(d, d.titre(), null, null, "Classement d'un courriel"),
                d.principal().nom(), new ByteArrayInputStream(d.principal().contenu()), adresseIp);
        UUID id = principal.document().getId();
        int i = 1;
        for (Fichier annexe : d.annexes()) {
            String titre = d.titre() + " — " + annexe.nom();
            documents.creerDocument(
                    commande(d, titre.length() > 300 ? titre.substring(0, 300) : titre, CIBLE_DOCUMENT,
                            id.toString(), "Pièce " + i++ + " du courriel " + principal.document().getNumeroChrono()),
                    annexe.nom(), new ByteArrayInputStream(annexe.contenu()), adresseIp);
        }
        return new Classe(id, id, principal.document().getNumeroChrono());
    }

    private static GedDocumentCoreService.CreateDocumentCommand commande(Document d, String titre, String cible,
                                                                         String cibleId, String commentaire) {
        return new GedDocumentCoreService.CreateDocumentCommand(d.typeDocumentId(), d.typeDocumentCode(),
                d.dossierId(), titre, d.description(), d.uniteEmettriceCode(), niveau(d.niveauConfidentialite()),
                d.metadonnees(), cible, cibleId, cible == null ? null : ROLE_PIECE, commentaire);
    }

    private static ConfidentialityLevel niveau(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        try {
            return ConfidentialityLevel.valueOf(valeur.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new RequeteInvalideException("CONFIDENTIALITE_INVALIDE",
                    "Niveau de confidentialité inconnu : " + valeur);
        }
    }

}
