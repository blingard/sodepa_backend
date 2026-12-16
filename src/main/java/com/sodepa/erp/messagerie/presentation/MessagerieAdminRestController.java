package com.sodepa.erp.messagerie.presentation;

import com.sodepa.erp.messagerie.application.AdressesMessagerie;
import com.sodepa.erp.messagerie.application.BoitesMessagerie;
import com.sodepa.erp.messagerie.application.BoitesPartagees;
import com.sodepa.erp.messagerie.application.DepartsMessagerie;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.DepartMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.TransfertMessagerieEntity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Administration de la messagerie professionnelle : état des boîtes, dotation
 * des comptes existants, nouvelle tentative de création. Aucune route ne
 * donne accès au contenu d'une boîte, ni à son mot de passe.
 */
@RestController
@RequestMapping({"/api/messagerie", "/api/v1/messagerie"})
@RequiredArgsConstructor
@Tag(name = "Messagerie — administration")
public class MessagerieAdminRestController {

    private final BoitesMessagerie boites;
    private final BoitesPartagees partagees;
    private final AdressesMessagerie adresses;
    private final DepartsMessagerie departs;

    @GetMapping("/boites")
    @PreAuthorize("hasAuthority('MESSAGERIE_ADMINISTRER')")
    @Operation(summary = "Lister les boîtes de la messagerie et leur état sur le serveur de mail")
    public List<BoiteResponse> lister() {
        List<BoiteMessagerieEntity> liste = boites.lister();
        Map<UUID, BoitesPartagees.Poste> postes = partagees.postes(liste.stream()
                .flatMap(b -> b.getPostes().stream()).collect(Collectors.toSet()));
        return liste.stream().map(b -> BoiteResponse.de(b, postes)).toList();
    }

    @GetMapping("/postes")
    @PreAuthorize("hasAuthority('MESSAGERIE_ADMINISTRER')")
    @Operation(summary = "Les postes auxquels rattacher une boîte partagée")
    public List<BoitesPartagees.Poste> postesRattachables() {
        return partagees.postesRattachables();
    }

    @PostMapping("/boites/partagees")
    @PreAuthorize("hasAuthority('MESSAGERIE_ADMINISTRER')")
    @Operation(summary = "Créer une boîte partagée, ouverte aux occupants des postes rattachés")
    public BoiteResponse creerPartagee(@RequestBody BoitePartagee demande) {
        BoiteMessagerieEntity b = partagees.creer(demande.adresse(), demande.nomAffiche(), demande.postes());
        return BoiteResponse.de(b, partagees.postes(b.getPostes()));
    }

    @PutMapping("/boites/{id}/partagee")
    @PreAuthorize("hasAuthority('MESSAGERIE_ADMINISTRER')")
    @Operation(summary = "Changer le nom et les postes d'une boîte partagée")
    public BoiteResponse modifierPartagee(@PathVariable UUID id, @RequestBody BoitePartagee demande) {
        BoiteMessagerieEntity b = partagees.modifier(id, demande.nomAffiche(), demande.postes());
        return BoiteResponse.de(b, partagees.postes(b.getPostes()));
    }

    @PostMapping("/boites/dotation")
    @PreAuthorize("hasAuthority('MESSAGERIE_ADMINISTRER')")
    @Operation(summary = "Doter d'une boîte chaque compte d'employé qui n'en a pas")
    public BoitesMessagerie.Dotation doter() {
        return boites.doterLesComptesExistants();
    }

    @PostMapping("/boites/{id}/nouvelle-tentative")
    @PreAuthorize("hasAuthority('MESSAGERIE_ADMINISTRER')")
    @Operation(summary = "Retenter tout de suite la création d'une boîte")
    public BoiteResponse reessayer(@PathVariable UUID id) {
        BoiteMessagerieEntity b = boites.reessayer(id);
        return BoiteResponse.de(b, partagees.postes(b.getPostes()));
    }

    @GetMapping("/departs")
    @PreAuthorize("hasAuthority('MESSAGERIE_ADMINISTRER')")
    @Operation(summary = "Les départs : boîtes de comptes désactivés, redirections et copies chez les successeurs")
    public List<DepartResponse> departs() {
        return reponses(departs.lister());
    }

    @PutMapping("/departs/{id}/transferts/{transfertId}/destinataire")
    @PreAuthorize("hasAuthority('MESSAGERIE_ADMINISTRER')")
    @Operation(summary = "Choisir la boîte qui reçoit l'archive d'un départ sans poste ou d'un poste vacant")
    public DepartResponse choisirDestinataire(@PathVariable UUID id, @PathVariable UUID transfertId,
                                              @RequestBody Destinataire demande) {
        return reponses(List.of(departs.choisirDestinataire(id, transfertId,
                demande == null ? null : demande.boiteId()))).getFirst();
    }

    @PostMapping("/departs/{id}/nouvelle-tentative")
    @PreAuthorize("hasAuthority('MESSAGERIE_ADMINISTRER')")
    @Operation(summary = "Relancer les copies d'un départ arrêtées après des échecs")
    public DepartResponse reessayerDepart(@PathVariable UUID id) {
        return reponses(List.of(departs.reessayer(id))).getFirst();
    }

    private List<DepartResponse> reponses(List<DepartMessagerieEntity> liste) {
        Map<UUID, String> adressesDesBoites = departs.adresses(liste.stream()
                .flatMap(d -> d.getTransferts().stream())
                .flatMap(t -> java.util.stream.Stream.of(t.getBoiteSourceId(), t.getBoiteCibleId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        return liste.stream().map(d -> DepartResponse.de(d, adressesDesBoites)).toList();
    }

    @GetMapping("/adresse-proposee")
    @PreAuthorize("hasAuthority('CREATE_EMPLOYE')")
    @Operation(summary = "Proposer l'adresse professionnelle d'une personne à recruter")
    public AdresseProposee adresseProposee(@RequestParam(required = false) String prenom,
                                           @RequestParam(required = false) String nom) {
        return new AdresseProposee(adresses.proposer(prenom, nom), adresses.domaine());
    }

    public record AdresseProposee(String adresse, String domaine) {
    }

    public record Destinataire(UUID boiteId) {
    }

    /** Un départ et ses transferts, sans contenu de boîte. */
    public record DepartResponse(UUID id, UUID boiteId, String adresse, String nom, DepartMessagerieEntity.Statut statut,
                                 List<String> redirection, String derniereErreur, Integer tentatives,
                                 Instant dateDepart, Instant dateFin, List<TransfertResponse> transferts) {
        static DepartResponse de(DepartMessagerieEntity d, Map<UUID, String> adresses) {
            List<String> vers = d.getRedirection() == null ? List.of() : Arrays.asList(d.getRedirection().split(","));
            return new DepartResponse(d.getId(), d.getBoiteId(), d.getAdresse(), d.getNom(), d.getStatut(), vers,
                    d.getDerniereErreur(), d.getTentatives(), d.getDateDepart(), d.getDateFin(),
                    d.getTransferts().stream().map(t -> TransfertResponse.de(t, adresses)).toList());
        }
    }

    public record TransfertResponse(UUID id, UUID posteId, String posteLibelle,
                                    TransfertMessagerieEntity.Nature nature,
                                    TransfertMessagerieEntity.Occupation occupation,
                                    TransfertMessagerieEntity.Statut statut, String source, String destinataire,
                                    String dossier, Integer copies, Long tailleOctets, Integer quotaAjouteMo,
                                    String derniereErreur, Integer tentatives, boolean bloque, Instant dateFin) {
        static TransfertResponse de(TransfertMessagerieEntity t, Map<UUID, String> adresses) {
            return new TransfertResponse(t.getId(), t.getPosteId(), t.getPosteLibelle(), t.getNature(),
                    t.getOccupation(), t.getStatut(), adresses.get(t.getBoiteSourceId()),
                    t.getBoiteCibleId() == null ? null : adresses.get(t.getBoiteCibleId()), t.getRacineCible(),
                    t.getCopies(), t.getTailleOctets(), t.getQuotaAjouteMo(), t.getDerniereErreur(),
                    t.getTentatives(), DepartsMessagerie.bloque(t), t.getDateFin());
        }
    }

    /** Une boîte partagée à créer ou à modifier ; l'adresse ne change pas après création. */
    public record BoitePartagee(String adresse, String nomAffiche, List<UUID> postes) {
    }

    /** Une boîte, sans son mot de passe. */
    public record BoiteResponse(UUID id, String adresse, BoiteMessagerieEntity.Type type, UUID utilisateurId,
                                String nomAffiche, BoiteMessagerieEntity.Statut statut, Integer quotaMo,
                                String derniereErreur, Integer tentatives, Instant dateCreation,
                                Instant dateModification, List<BoitesPartagees.Poste> postes) {
        static BoiteResponse de(BoiteMessagerieEntity b, Map<UUID, BoitesPartagees.Poste> postes) {
            List<BoitesPartagees.Poste> rattaches = b.getPostes().stream().map(postes::get)
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(BoitesPartagees.Poste::intitule,
                            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                    .toList();
            return new BoiteResponse(b.getId(), b.getAdresse(), b.getType(), b.getUtilisateurId(), b.getNomAffiche(),
                    b.getStatut(), b.getQuotaMo(), b.getDerniereErreur(), b.getTentatives(), b.getDateCreation(),
                    b.getDateModification(), rattaches);
        }
    }
}
