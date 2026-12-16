package com.sodepa.erp.messagerie.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Ce que le classement d'un mail demande à la GEC et à la GED : rendre le
 * mail en PDF, savoir si un fichier y serait accepté, enregistrer un courrier
 * arrivé ou un document. Les droits sont ceux de la GEC et de la GED, vérifiés
 * par elles.
 */
public interface ClassementDocumentaire {

    record Fichier(String nom, byte[] contenu) {
    }

    /** Un courrier arrivé par courriel. */
    record Courrier(String titre, String description, UUID dossierId, UUID correspondantId, String expediteur,
                    String uniteDestinataireCode, String priorite, String niveauConfidentialite,
                    String referenceExterne, LocalDate dateCourrier, LocalDate dateReception, Fichier principal,
                    List<Fichier> annexes) {
    }

    /** Un document de la GED, ses annexes liées à lui. */
    record Document(String titre, String description, UUID dossierId, UUID typeDocumentId, String typeDocumentCode,
                    String niveauConfidentialite, String uniteEmettriceCode, Map<String, Object> metadonnees,
                    Fichier principal, List<Fichier> annexes) {
    }

    /** Ce qui a été créé : le courrier (ou le document) et son numéro. */
    record Classe(UUID id, UUID documentId, String numero) {
    }

    /** Le PDF d'une page HTML autonome (images intégrées, aucune ressource distante). */
    byte[] pdf(String html);

    /** Pourquoi la GED refuserait ce fichier ; vide s'il est accepté. */
    Optional<String> refus(Fichier fichier);

    Classe courrier(Courrier courrier, String adresseIp);

    Classe document(Document document, String adresseIp);
}
