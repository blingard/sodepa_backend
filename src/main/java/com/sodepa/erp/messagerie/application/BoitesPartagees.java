package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity.Statut;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutPoste;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Boîtes partagées : une adresse de service (secrétariat, courrier…)
 * rattachée à des postes de l'organigramme. Qui occupe l'un d'eux aujourd'hui
 * l'ouvre, et n'y a plus accès à la fin de son affectation.
 *
 * <p>Réservé à {@code MESSAGERIE_ADMINISTRER}, en action directe : la requête
 * et son auteur restent dans le journal d'audit. L'administrateur ne lit pas
 * la boîte pour autant : il n'en a ni le mot de passe, ni l'accès, sauf à
 * occuper lui-même un de ses postes.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BoitesPartagees {

    /** Adresses que le serveur de mail ou l'usage réservent. */
    private static final Set<String> RESERVEES = Set.of("postmaster", "abuse", "hostmaster", "webmaster", "root",
            "mailer-daemon", "noreply", "no-reply", "admin", "administrator");

    private static final int NOM_MAX = 200;

    private final BoiteMessagerieRepository boites;
    private final AdressesMessagerie adresses;
    private final PosteRepository postes;
    private final BoitesMessagerie cycleDeVie;
    private final MessagerieProperties proprietes;
    private final UtilsService utilsService;

    /** Un poste tel que l'écran d'administration le montre ; l'unité distingue deux intitulés semblables. */
    public record Poste(UUID id, String code, String intitule, String unite) {
        static Poste de(PosteEntity p) {
            return new Poste(p.getId(), p.getCodePoste(), p.getIntitule(),
                    p.getUniteOrganisationnelle() != null ? p.getUniteOrganisationnelle().getIntitule() : null);
        }
    }

    /** Les postes auxquels rattacher une boîte : tous, sauf les postes supprimés. */
    @Transactional(readOnly = true)
    public List<Poste> postesRattachables() {
        utilsService.hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        return postes.findAll().stream()
                .filter(p -> p.getStatut() != StatutPoste.SUPPRIME)
                .map(Poste::de)
                .sorted(Comparator.comparing(Poste::intitule, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
    }

    /** Crée une boîte partagée ; elle est ouverte sur le serveur de mail juste après. */
    @Transactional
    public BoiteMessagerieEntity creer(String adresse, String nomAffiche, Collection<UUID> postesRattaches) {
        utilsService.hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        String propre = adresses.exigerAdresseValable(adresse);
        if (RESERVEES.contains(propre.substring(0, propre.indexOf('@')))) {
            throw new ConflitMetierException("ADRESSE_RESERVEE", "Cette adresse est réservée au serveur de mail.");
        }
        Instant maintenant = Instant.now();
        BoiteMessagerieEntity boite = boites.save(BoiteMessagerieEntity.builder()
                .id(UUID.randomUUID())
                .adresse(propre)
                .type(BoiteMessagerieEntity.Type.PARTAGEE)
                .nomAffiche(exigerNom(nomAffiche))
                .postes(exigerPostes(postesRattaches))
                .statut(Statut.A_CREER)
                .quotaMo(proprietes.getQuotaMo())
                .dateCreation(maintenant)
                .dateModification(maintenant)
                .build());
        cycleDeVie.provisionnerApresValidation(boite.getId());
        log.info("Boîte partagée {} créée, rattachée à {} poste(s)", propre, boite.getPostes().size());
        return boite;
    }

    /** Change le nom affiché d'une boîte partagée et les postes qui l'ouvrent. */
    @Transactional
    public BoiteMessagerieEntity modifier(UUID id, String nomAffiche, Collection<UUID> postesRattaches) {
        utilsService.hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        BoiteMessagerieEntity boite = boites.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Boîte de messagerie introuvable."));
        if (boite.getType() != BoiteMessagerieEntity.Type.PARTAGEE) {
            throw new ConflitMetierException("BOITE_PERSONNELLE",
                    "Une boîte personnelle suit son titulaire : elle ne se rattache pas à des postes.");
        }
        Set<UUID> avant = Set.copyOf(boite.getPostes());
        boite.setNomAffiche(exigerNom(nomAffiche));
        boite.getPostes().clear();
        boite.getPostes().addAll(exigerPostes(postesRattaches));
        boite.setDateModification(Instant.now());
        log.info("Boîte partagée {} modifiée : postes {} → {}", boite.getAdresse(), avant, boite.getPostes());
        return boite;
    }

    /** Les postes désignés, pour l'affichage ; un poste supprimé depuis n'y figure pas. */
    @Transactional(readOnly = true)
    public Map<UUID, Poste> postes(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return postes.findAllById(ids).stream()
                .map(Poste::de)
                .collect(Collectors.toMap(Poste::id, Function.identity()));
    }

    private static String exigerNom(String nomAffiche) {
        String nom = nomAffiche == null ? "" : nomAffiche.strip();
        if (nom.isEmpty() || nom.length() > NOM_MAX || nom.chars().anyMatch(Character::isISOControl)) {
            throw new RequeteInvalideException("NOM_BOITE_INVALIDE",
                    "Le nom de la boîte compte de 1 à " + NOM_MAX + " caractères, sans retour à la ligne.");
        }
        return nom;
    }

    private Set<UUID> exigerPostes(Collection<UUID> ids) {
        Set<UUID> demandes = ids == null ? Set.of()
                : ids.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        if (demandes.isEmpty()) {
            throw new RequeteInvalideException("POSTES_REQUIS",
                    "Une boîte partagée se rattache à au moins un poste.");
        }
        Set<UUID> connus = postes.findAllById(demandes).stream().map(PosteEntity::getId)
                .collect(Collectors.toSet());
        if (!connus.containsAll(demandes)) {
            throw new RequeteInvalideException("POSTE_INCONNU", "Un des postes désignés n'existe pas.");
        }
        return new HashSet<>(demandes);
    }
}
