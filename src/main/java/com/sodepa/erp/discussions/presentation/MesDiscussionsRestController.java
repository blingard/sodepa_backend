package com.sodepa.erp.discussions.presentation;

import com.sodepa.erp.discussions.application.MesAppels;
import com.sodepa.erp.discussions.application.MesDiscussions;
import com.sodepa.erp.discussions.application.VuesDiscussions.AppelEnCours;
import com.sodepa.erp.discussions.application.VuesDiscussions.Detail;
import com.sodepa.erp.discussions.application.VuesDiscussions.Entree;
import com.sodepa.erp.discussions.application.VuesDiscussions.Message;
import com.sodepa.erp.discussions.application.VuesDiscussions.Page;
import com.sodepa.erp.discussions.application.VuesDiscussions.Resume;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Les discussions de la personne connectée.
 *
 * <p>Ces routes sont ouvertes à toute personne connectée, sans permission : le
 * service vérifie à chaque appel qu'elle participe à la discussion. Elles
 * figurent pour cela dans {@code routes-publiques.txt}.</p>
 */
@RestController
@RequestMapping("/api/v1/discussions")
@RequiredArgsConstructor
@Tag(name = "Discussions")
public class MesDiscussionsRestController {

    private final MesDiscussions discussions;
    private final MesAppels appels;

    public record NonLus(long nombre) {
    }

    public record NouvellePrivee(UUID utilisateurId) {
    }

    public record NouveauGroupe(String nom, List<UUID> participants) {
    }

    public record Nom(String nom) {
    }

    public record Ajout(List<UUID> participants) {
    }

    public record Texte(String texte) {
    }

    public record Lecture(long numero) {
    }

    public record NouvelAppel(boolean video) {
    }

    @GetMapping
    @Operation(summary = "Mes discussions, la plus récemment animée d'abord")
    public List<Resume> lister() {
        return discussions.lister();
    }

    @GetMapping("/non-lus")
    @Operation(summary = "Le nombre de messages que je n'ai pas lus")
    public NonLus nonLus() {
        return new NonLus(discussions.nonLus());
    }

    @PostMapping("/privees")
    @Operation(summary = "Ouvrir la discussion avec une personne (la même à chaque fois)")
    public Detail ouvrirPrivee(@RequestBody NouvellePrivee demande) {
        return discussions.ouvrirPrivee(demande.utilisateurId());
    }

    @PostMapping("/groupes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un groupe, dont je deviens gestionnaire")
    public Detail creerGroupe(@RequestBody NouveauGroupe demande) {
        return discussions.creerGroupe(demande.nom(), demande.participants());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Une de mes discussions et ses participants")
    public Detail detail(@PathVariable UUID id) {
        return discussions.detail(id);
    }

    @PutMapping("/{id}/nom")
    @Operation(summary = "Renommer un groupe que je gère")
    public Detail renommer(@PathVariable UUID id, @RequestBody Nom demande) {
        return discussions.renommer(id, demande.nom());
    }

    @PostMapping("/{id}/participants")
    @Operation(summary = "Ajouter des personnes à un groupe que je gère")
    public Detail ajouter(@PathVariable UUID id, @RequestBody Ajout demande) {
        return discussions.ajouter(id, demande.participants());
    }

    @DeleteMapping("/{id}/participants/{compte}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Retirer une personne d'un groupe que je gère, ou quitter un groupe")
    public void retirer(@PathVariable UUID id, @PathVariable UUID compte) {
        discussions.retirer(id, compte);
    }

    @GetMapping("/{id}/messages")
    @Operation(summary = "Les messages d'une de mes discussions, du plus ancien au plus récent")
    public Page messages(@PathVariable UUID id, @RequestParam(required = false) Long avant,
                         @RequestParam(defaultValue = "50") int taille) {
        return discussions.messages(id, avant, taille);
    }

    @PostMapping(value = "/{id}/messages", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Écrire dans une de mes discussions")
    public Message envoyer(@PathVariable UUID id, @RequestBody Texte message) {
        return discussions.envoyer(id, message.texte(), List.of());
    }

    @PostMapping(value = "/{id}/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Écrire dans une de mes discussions, avec des fichiers")
    public Message envoyerAvecFichiers(@PathVariable UUID id, @RequestPart(required = false) Texte message,
                                       @RequestPart List<MultipartFile> fichiers) {
        return discussions.envoyer(id, message == null ? null : message.texte(), fichiers);
    }

    @PutMapping("/{id}/messages/{message}")
    @Operation(summary = "Modifier un de mes messages")
    public Message modifier(@PathVariable UUID id, @PathVariable UUID message, @RequestBody Texte demande) {
        return discussions.modifier(id, message, demande.texte());
    }

    @DeleteMapping("/{id}/messages/{message}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un de mes messages pour tout le monde")
    public void supprimer(@PathVariable UUID id, @PathVariable UUID message) {
        discussions.supprimer(id, message);
    }

    @PutMapping("/{id}/lecture")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Noter que j'ai lu jusqu'à ce message")
    public void marquerLu(@PathVariable UUID id, @RequestBody Lecture lecture) {
        discussions.marquerLu(id, lecture.numero());
    }

    @GetMapping("/appels")
    @Operation(summary = "Les appels en cours dans mes discussions")
    public List<AppelEnCours> appels() {
        return appels.enCours();
    }

    @PostMapping("/{id}/appel")
    @Operation(summary = "Rejoindre l'appel en cours d'une de mes discussions, ou en lancer un")
    public Entree rejoindre(@PathVariable UUID id, @RequestBody NouvelAppel demande) {
        return appels.rejoindre(id, demande.video());
    }

    @PostMapping("/{id}/appel/refus")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Refuser l'appel d'une discussion privée, ce qui y met fin")
    public void refuser(@PathVariable UUID id) {
        appels.refuser(id);
    }

    @GetMapping("/{id}/fichiers/{fichier}")
    @Operation(summary = "Télécharger un fichier d'une de mes discussions")
    public ResponseEntity<Resource> fichier(@PathVariable UUID id, @PathVariable UUID fichier) {
        return TelechargementFichier.de(discussions.fichier(id, fichier));
    }
}
