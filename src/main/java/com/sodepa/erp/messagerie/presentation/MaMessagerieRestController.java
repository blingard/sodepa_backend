package com.sodepa.erp.messagerie.presentation;

import com.sodepa.erp.messagerie.application.ClassementMail;
import com.sodepa.erp.messagerie.application.LectureMime;
import com.sodepa.erp.messagerie.application.MaMessagerie;
import com.sodepa.erp.messagerie.application.MesDossiers;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * La boîte de la personne connectée.
 *
 * <p>Ces routes sont ouvertes à toute personne connectée, sans permission :
 * la boîte est celle du compte du jeton, jamais une boîte désignée par la
 * requête. Elles figurent pour cela dans {@code routes-publiques.txt}.</p>
 */
@RestController
@RequestMapping("/api/v1/messagerie/moi")
@RequiredArgsConstructor
@Tag(name = "Messagerie — ma boîte")
public class MaMessagerieRestController {

    /**
     * Types qu'un navigateur pourrait exécuter ou afficher comme une page :
     * une pièce jointe n'est jamais servie sous ces types, seulement en
     * téléchargement d'octets.
     */
    private static final Set<String> TYPES_ACTIFS = Set.of("text/html", "application/xhtml+xml", "image/svg+xml",
            "text/xml", "application/xml", "text/javascript", "application/javascript");

    private final MaMessagerie messagerie;
    private final MesDossiers dossiers;
    private final ClassementMail classement;

    // ---- Boîte et messages ----------------------------------------------------------------------------------

    @GetMapping
    @Operation(summary = "Mon adresse et mon nombre de messages non lus")
    public MaMessagerie.Resume resume() {
        return messagerie.resume();
    }

    /*
     * Chaque route ci-dessous porte sur ma boîte, ou, avec « boite », sur une
     * boîte partagée d'un poste que j'occupe aujourd'hui : l'accès se vérifie
     * à chaque appel. L'identifiant de la boîte reste dans l'adresse appelée,
     * donc dans le journal d'audit, avec l'auteur réel.
     */

    @GetMapping("/boites")
    @Operation(summary = "Les boîtes que j'ouvre : la mienne, puis les boîtes partagées de mes postes")
    public List<MaMessagerie.BoiteOuverte> boites() {
        return messagerie.mesBoites();
    }

    @GetMapping("/messages")
    @Operation(summary = "Les messages d'un de mes dossiers, du plus récent au plus ancien")
    public MaMessagerie.Page messages(@RequestParam(required = false) UUID boite,
                                      @RequestParam(defaultValue = "RECEPTION") String dossier,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "30") int taille) {
        return messagerie.messages(boite, dossier, page, taille);
    }

    @GetMapping("/messages/{uid}")
    @Operation(summary = "Lire un de mes messages (HTML nettoyé, images distantes bloquées par défaut)")
    public MaMessagerie.Detail message(@PathVariable long uid, @RequestParam(required = false) UUID boite,
                                       @RequestParam(defaultValue = "RECEPTION") String dossier,
                                       @RequestParam(defaultValue = "false") boolean imagesDistantes) {
        return messagerie.message(boite, dossier, uid, imagesDistantes);
    }

    @GetMapping("/messages/{uid}/pieces/{index}")
    @Operation(summary = "Télécharger une pièce jointe d'un de mes messages")
    public ResponseEntity<byte[]> piece(@PathVariable long uid, @PathVariable int index, @RequestParam(required = false) UUID boite,
                                        @RequestParam(defaultValue = "RECEPTION") String dossier) {
        LectureMime.Fichier fichier = messagerie.piece(boite, dossier, uid, index);
        String type = fichier.type() == null ? "" : fichier.type().toLowerCase(Locale.ROOT);
        MediaType media;
        try {
            media = TYPES_ACTIFS.contains(type) || type.isBlank()
                    ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(type);
        } catch (IllegalArgumentException e) {
            media = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(media)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(fichier.nom(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox; default-src 'none'")
                .body(fichier.contenu());
    }

    @PatchMapping("/messages/{uid}/lu")
    @Operation(summary = "Marquer un de mes messages comme lu ou non lu")
    public ResponseEntity<Void> marquerLu(@PathVariable long uid, @RequestParam(required = false) UUID boite,
                                          @RequestParam(defaultValue = "RECEPTION") String dossier,
                                          @RequestParam(defaultValue = "true") boolean valeur) {
        messagerie.marquerLu(boite, dossier, uid, valeur);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/messages/deplacer")
    @Operation(summary = "Déplacer des messages vers un autre de mes dossiers")
    public ResponseEntity<Void> deplacer(@RequestParam(required = false) UUID boite, @RequestBody Deplacement deplacement) {
        messagerie.deplacer(boite, new MaMessagerie.Selection(deplacement.dossier(), deplacement.uids()),
                deplacement.vers());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/messages/supprimer")
    @Operation(summary = "Supprimer des messages (vers la corbeille ; depuis la corbeille, pour de bon)")
    public ResponseEntity<Void> supprimer(@RequestParam(required = false) UUID boite,
                                          @RequestBody MaMessagerie.Selection selection) {
        messagerie.supprimer(boite, selection);
        return ResponseEntity.noContent().build();
    }

    /*
     * Classer un mail : il faut en plus le droit de la GEC (enregistrer un
     * courrier) ou de la GED (archiver un document), selon la cible ; le
     * service le vérifie avant toute lecture, et la GEC ou la GED de nouveau.
     */
    @PostMapping("/messages/{uid}/classement")
    @Operation(summary = "Classer un de mes mails en courrier arrivé (GEC) ou en document (GED)")
    public ClassementMail.Resultat classer(@RequestParam(required = false) UUID boite,
                                           @RequestParam(defaultValue = "RECEPTION") String dossier,
                                           @PathVariable long uid, @RequestBody ClassementMail.Demande demande,
                                           HttpServletRequest requete) {
        return classement.classer(boite, dossier, uid, demande, requete.getRemoteAddr());
    }

    @GetMapping("/recherche")
    @Operation(summary = "Chercher dans mes messages (objet, expéditeur, destinataires, corps)")
    public List<MaMessagerie.Apercu> rechercher(@RequestParam(required = false) UUID boite, @RequestParam String q,
                                                @RequestParam(required = false) String dossier) {
        return messagerie.rechercher(boite, q, dossier);
    }

    @PostMapping(value = "/messages", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Envoyer un message depuis ma boîte")
    public MaMessagerie.Envoye envoyer(@RequestParam(required = false) UUID boite, @RequestBody MaMessagerie.Envoi envoi) {
        return messagerie.envoyer(boite, envoi);
    }

    @PostMapping(value = "/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Envoyer un message avec des pièces jointes depuis ma boîte")
    public MaMessagerie.Envoye envoyerAvecPieces(@RequestParam(required = false) UUID boite,
                                                 @RequestPart("message") MaMessagerie.Envoi envoi,
                                                 @RequestPart(value = "pieces", required = false)
                                                 List<MultipartFile> pieces) {
        List<LectureMime.Fichier> fichiers = new ArrayList<>();
        if (pieces != null) {
            for (MultipartFile piece : pieces) {
                if (piece.isEmpty()) {
                    continue;
                }
                try {
                    String nom = piece.getOriginalFilename() == null || piece.getOriginalFilename().isBlank()
                            ? "piece-jointe" : piece.getOriginalFilename();
                    fichiers.add(new LectureMime.Fichier(nom, piece.getContentType(), piece.getBytes()));
                } catch (IOException e) {
                    throw new RequeteInvalideException("PIECE_ILLISIBLE",
                            "Pièce jointe illisible : " + piece.getOriginalFilename());
                }
            }
        }
        return messagerie.envoyer(boite, envoi, fichiers);
    }

    // ---- Dossiers -------------------------------------------------------------------------------------------

    @GetMapping("/dossiers")
    @Operation(summary = "Mes dossiers, avec leurs nombres de messages et de non-lus")
    public List<MesDossiers.Dossier> dossiers(@RequestParam(required = false) UUID boite) {
        return dossiers.lister(boite);
    }

    @PostMapping("/dossiers")
    @Operation(summary = "Créer un de mes dossiers")
    public MesDossiers.Dossier creerDossier(@RequestParam(required = false) UUID boite, @RequestBody NouveauDossier dossier) {
        return dossiers.creer(boite, dossier.nom());
    }

    @PostMapping("/dossiers/renommer")
    @Operation(summary = "Renommer un de mes dossiers")
    public MesDossiers.Dossier renommerDossier(@RequestParam(required = false) UUID boite, @RequestBody Renommage renommage) {
        return dossiers.renommer(boite, renommage.ancien(), renommage.nouveau());
    }

    @DeleteMapping("/dossiers")
    @Operation(summary = "Supprimer un de mes dossiers (ses messages passent à la corbeille)")
    public ResponseEntity<Void> supprimerDossier(@RequestParam(required = false) UUID boite, @RequestParam String nom) {
        dossiers.supprimer(boite, nom);
        return ResponseEntity.noContent().build();
    }

    public record Deplacement(String dossier, List<Long> uids, String vers) {
    }

    public record NouveauDossier(String nom) {
    }

    public record Renommage(String ancien, String nouveau) {
    }
}
