package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.application.CopieDeBoite.Avancement;
import com.sodepa.erp.messagerie.application.OrganigrammeDesDeparts.Occupant;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.messagerie.infrastructure.DepartMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.DepartMessagerieRepository;
import com.sodepa.erp.messagerie.infrastructure.TransfertMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.TransfertMessagerieEntity.Nature;
import com.sodepa.erp.messagerie.infrastructure.TransfertMessagerieEntity.Occupation;
import com.sodepa.erp.messagerie.infrastructure.TransfertMessagerieEntity.Statut;
import com.sodepa.erp.messagerie.spi.ServeurMessageriePort;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import jakarta.mail.MessagingException;
import jakarta.mail.Store;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Départs : quand un compte est désactivé, sa boîte personnelle passe à ceux
 * qui reprennent ses postes.
 *
 * <ol>
 *   <li>Le courrier qui arrive à son adresse va à l'occupant actuel de chacun
 *       de ses postes (titulaire d'abord, sinon intérimaire, adjoint…).</li>
 *   <li>Tout le contenu de la boîte est copié chez chacun d'eux, sous
 *       « Archives — Nom », par lots, à chaque passage, et se reprend après
 *       une coupure. Si l'archive ne tient pas, le quota du destinataire est
 *       agrandi de sa taille.</li>
 *   <li>Une fois toutes les copies faites, la boîte est fermée sur le serveur
 *       de mail, et gardée.</li>
 * </ol>
 *
 * <p>Un poste vacant attend son occupant ; un départ sans poste attend le
 * choix d'un administrateur. Une archive copiée chez un intérimaire est
 * déplacée chez le titulaire dès qu'il est nommé. Si le compte est réactivé,
 * la boîte est rouverte et le courrier lui revient ; les copies restent.</p>
 *
 * <p>Le traitement est un passage périodique, idempotent : chaque étape est
 * gardée en base avant la suivante.</p>
 */
@Slf4j
@Service
public class DepartsMessagerie {

    /** Échecs de suite d'une copie avant d'attendre un administrateur. */
    static final int TENTATIVES_MAX = 10;
    static final String PREFIXE_ARCHIVE = "Archives — ";
    private static final long MIO = 1024L * 1024L;

    private final DepartMessagerieRepository departs;
    private final BoiteMessagerieRepository boites;
    private final OrganigrammeDesDeparts organigramme;
    private final ConnexionBoite connexion;
    private final MessagerieProperties proprietes;
    private final ObjectProvider<ServeurMessageriePort> serveur;
    private final UtilsService utilsService;
    private final TransactionTemplate transaction;

    public DepartsMessagerie(DepartMessagerieRepository departs, BoiteMessagerieRepository boites,
                             OrganigrammeDesDeparts organigramme, ConnexionBoite connexion,
                             MessagerieProperties proprietes, ObjectProvider<ServeurMessageriePort> serveur,
                             UtilsService utilsService, PlatformTransactionManager transactions) {
        this.departs = departs;
        this.boites = boites;
        this.organigramme = organigramme;
        this.connexion = connexion;
        this.proprietes = proprietes;
        this.serveur = serveur;
        this.utilsService = utilsService;
        this.transaction = new TransactionTemplate(transactions);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ---- Le passage périodique ------------------------------------------------------------------------------

    @Scheduled(fixedDelayString = "${sodepa.messagerie.delai-departs-ms:60000}", initialDelay = 45_000)
    @SchedulerLock(name = "messagerieDeparts", lockAtMostFor = "PT30M", lockAtLeastFor = "PT5S")
    public void traiterLesDeparts() {
        if (serveur.getIfAvailable() == null) {
            return;
        }
        traiter();
    }

    /** Un passage : ouvre les nouveaux départs, suit les retours et les postes, avance les copies. */
    public void traiter() {
        for (UUID boiteId : departs.boitesDeComptesDesactives()) {
            try {
                transaction.executeWithoutResult(s -> ouvrir(boiteId));
            } catch (RuntimeException e) {
                log.warn("Départ de la boîte {} non ouvert : {}", boiteId, e.getMessage());
            }
        }
        List<DepartMessagerieEntity> suivis = departs.findByStatutInOrderByDateDepartAsc(
                EnumSet.of(DepartMessagerieEntity.Statut.EN_COURS, DepartMessagerieEntity.Statut.TERMINE));
        Set<UUID> actifs = organigramme.actifs(suivis.stream().map(DepartMessagerieEntity::getUtilisateurId)
                .distinct().toList());
        int budget = Math.max(1, proprietes.getMessagesParPassage());
        for (DepartMessagerieEntity d : suivis) {
            try {
                if (actifs.contains(d.getUtilisateurId())) {
                    revenir(d.getId());
                } else {
                    budget = avancer(d.getId(), budget);
                }
            } catch (RuntimeException e) {
                log.warn("Départ {} ({}) : {}", d.getId(), d.getAdresse(), e.getMessage());
                transaction.executeWithoutResult(s -> departs.findById(d.getId()).ifPresent(x -> {
                    x.setDerniereErreur(tronquer(e.getMessage()));
                    x.setTentatives(x.getTentatives() + 1);
                    x.setDateModification(Instant.now());
                }));
            }
        }
    }

    /** Ouvre le départ d'une boîte : un transfert par poste quitté, ou un seul, sans poste. */
    private void ouvrir(UUID boiteId) {
        BoiteMessagerieEntity boite = boites.findById(boiteId).orElse(null);
        if (boite == null || boite.getType() != BoiteMessagerieEntity.Type.PERSONNELLE
                || boite.getStatut() != BoiteMessagerieEntity.Statut.ACTIVE || boite.getUtilisateurId() == null) {
            return;
        }
        Instant maintenant = Instant.now();
        DepartMessagerieEntity depart = DepartMessagerieEntity.builder()
                .id(UUID.randomUUID())
                .boiteId(boite.getId())
                .utilisateurId(boite.getUtilisateurId())
                .adresse(boite.getAdresse())
                .nom(boite.getNomAffiche())
                .statut(DepartMessagerieEntity.Statut.EN_COURS)
                .dateDepart(maintenant)
                .dateModification(maintenant)
                .build();
        List<UUID> postes = organigramme.postesAuDepart(boite.getUtilisateurId());
        if (postes.isEmpty()) {
            depart.ajouter(nouveauTransfert(null, null, Nature.COPIE, boite.getId(), null, maintenant));
        }
        for (UUID poste : postes) {
            depart.ajouter(nouveauTransfert(poste, organigramme.libelle(poste), Nature.COPIE, boite.getId(), null,
                    maintenant));
        }
        departs.save(depart);
        log.info("Départ ouvert pour la boîte {} : {} poste(s) quitté(s){}", boite.getAdresse(), postes.size(),
                postes.isEmpty() ? ", destinataire à choisir par un administrateur" : "");
    }

    private static TransfertMessagerieEntity nouveauTransfert(UUID poste, String libelle, Nature nature,
                                                              UUID source, String racineSource, Instant quand) {
        return TransfertMessagerieEntity.builder()
                .id(UUID.randomUUID())
                .posteId(poste)
                .posteLibelle(libelle)
                .nature(nature)
                .boiteSourceId(source)
                .racineSource(racineSource)
                .statut(Statut.EN_ATTENTE)
                .dateCreation(quand)
                .dateModification(quand)
                .build();
    }

    /** Fait avancer un départ ; rend le budget de messages restant. */
    private int avancer(UUID departId, int budget) {
        transaction.executeWithoutResult(s -> departs.findById(departId).ifPresent(this::attribuerLesPostes));
        transaction.executeWithoutResult(s -> departs.findById(departId).ifPresent(this::deplacerChezLesTitulaires));
        rediriger(departId);
        int restant = copier(departId, budget);
        nettoyerLesSources(departId);
        fermerSiTermine(departId);
        return restant;
    }

    // ---- Destinataires ----------------------------------------------------------------------------------------

    /** Donne un destinataire aux transferts en attente dont le poste a maintenant un occupant. */
    private void attribuerLesPostes(DepartMessagerieEntity d) {
        if (d.getStatut() != DepartMessagerieEntity.Statut.EN_COURS) {
            return;
        }
        for (TransfertMessagerieEntity t : d.getTransferts()) {
            if (t.getStatut() != Statut.EN_ATTENTE || t.getPosteId() == null) {
                continue;
            }
            occupantAvecBoite(t.getPosteId(), d.getUtilisateurId(), false).ifPresent(o -> {
                attribuer(d, t, o.boite(), o.occupant().titulaire() ? Occupation.TITULAIRE : Occupation.INTERIM);
                log.info("Départ {} : archive du poste « {} » destinée à {}", d.getAdresse(), t.getPosteLibelle(),
                        o.boite().getAdresse());
            });
        }
        d.setDateModification(Instant.now());
    }

    /**
     * Fixe le destinataire d'un transfert. Si une autre archive de ce départ
     * va déjà dans cette boîte, rien n'est copié une seconde fois.
     */
    private static void attribuer(DepartMessagerieEntity d, TransfertMessagerieEntity t, BoiteMessagerieEntity cible,
                                  Occupation occupation) {
        t.setBoiteCibleId(cible.getId());
        t.setOccupation(occupation);
        t.setAvancementDossier(null);
        t.setAvancementUid(0L);
        t.setCopies(0);
        t.setTailleOctets(null);
        t.setTentatives(0);
        t.setDerniereErreur(null);
        t.setDateModification(Instant.now());
        Optional<TransfertMessagerieEntity> deja = d.getTransferts().stream()
                .filter(x -> x != t && Statut.EN_VIGUEUR.contains(x.getStatut()))
                .filter(x -> cible.getId().equals(x.getBoiteCibleId()))
                .findFirst();
        if (deja.isPresent()) {
            t.setStatut(Statut.DOUBLON);
            t.setRacineCible(deja.get().getRacineCible());
        } else {
            t.setStatut(Statut.EN_COPIE);
            t.setRacineCible(null);
        }
    }

    /**
     * Archives copiées chez un intérimaire : dès que le poste a un titulaire,
     * elles vont chez lui. Seulement une archive complète, depuis une boîte
     * encore ouverte.
     */
    private void deplacerChezLesTitulaires(DepartMessagerieEntity d) {
        if (d.getStatut() == DepartMessagerieEntity.Statut.REVENU) {
            return;
        }
        Instant maintenant = Instant.now();
        for (TransfertMessagerieEntity t : List.copyOf(d.getTransferts())) {
            if (t.getOccupation() != Occupation.INTERIM || t.getPosteId() == null
                    || (t.getStatut() != Statut.COPIE && t.getStatut() != Statut.DOUBLON)
                    || t.getRacineCible() == null || enCopieVers(d, t.getBoiteCibleId())) {
                continue;
            }
            BoiteMessagerieEntity chezInterimaire = boites.findById(t.getBoiteCibleId()).orElse(null);
            if (chezInterimaire == null || chezInterimaire.getStatut() != BoiteMessagerieEntity.Statut.ACTIVE) {
                continue;
            }
            Optional<OccupantAvecBoite> titulaire = occupantAvecBoite(t.getPosteId(), d.getUtilisateurId(), true);
            if (titulaire.isEmpty()) {
                continue;
            }
            BoiteMessagerieEntity cible = titulaire.get().boite();
            if (cible.getId().equals(t.getBoiteCibleId())) {
                // L'intérimaire est devenu titulaire : l'archive est déjà chez lui.
                t.setOccupation(Occupation.TITULAIRE);
                t.setDateModification(maintenant);
                continue;
            }
            t.setStatut(Statut.REMPLACE);
            t.setDateFin(maintenant);
            t.setDateModification(maintenant);
            TransfertMessagerieEntity deplacement = nouveauTransfert(t.getPosteId(), t.getPosteLibelle(),
                    Nature.DEPLACEMENT, t.getBoiteCibleId(), t.getRacineCible(), maintenant);
            deplacement.setSourceASupprimer(true);
            d.ajouter(deplacement);
            attribuer(d, deplacement, cible, Occupation.TITULAIRE);
            log.info("Départ {} : archive du poste « {} » déplacée de {} vers le titulaire {}", d.getAdresse(),
                    t.getPosteLibelle(), chezInterimaire.getAdresse(), cible.getAdresse());
        }
        d.setDateModification(maintenant);
    }

    private static boolean enCopieVers(DepartMessagerieEntity d, UUID boite) {
        return d.getTransferts().stream()
                .anyMatch(x -> x.getStatut() == Statut.EN_COPIE && Objects.equals(x.getBoiteCibleId(), boite));
    }

    private record OccupantAvecBoite(Occupant occupant, BoiteMessagerieEntity boite) {
    }

    /** Le premier occupant du poste, autre que le partant, dont la boîte est ouverte. */
    private Optional<OccupantAvecBoite> occupantAvecBoite(UUID poste, UUID partant, boolean titulaireSeulement) {
        for (Occupant o : organigramme.occupants(poste)) {
            if (o.utilisateurId().equals(partant) || (titulaireSeulement && !o.titulaire())) {
                continue;
            }
            Optional<BoiteMessagerieEntity> boite = boites.findByUtilisateurId(o.utilisateurId())
                    .filter(b -> b.getStatut() == BoiteMessagerieEntity.Statut.ACTIVE);
            if (boite.isPresent()) {
                return Optional.of(new OccupantAvecBoite(o, boite.get()));
            }
        }
        return Optional.empty();
    }

    // ---- Redirection ------------------------------------------------------------------------------------------

    /**
     * Le courrier entrant va à l'occupant actuel de chaque poste ; un poste
     * vacant le garde chez qui a reçu son archive. Sans aucun destinataire, il
     * reste dans la boîte, encore ouverte, et sera copié avec elle.
     */
    private void rediriger(UUID departId) {
        DepartMessagerieEntity d = departs.findById(departId).orElseThrow();
        Set<String> vers = new LinkedHashSet<>();
        for (TransfertMessagerieEntity t : d.getTransferts()) {
            if (!Statut.EN_VIGUEUR.contains(t.getStatut())) {
                continue;
            }
            Optional<String> occupant = t.getPosteId() == null ? Optional.empty()
                    : occupantAvecBoite(t.getPosteId(), d.getUtilisateurId(), false).map(o -> o.boite().getAdresse());
            occupant.or(() -> boites.findById(t.getBoiteCibleId()).map(BoiteMessagerieEntity::getAdresse))
                    .filter(a -> !a.equalsIgnoreCase(d.getAdresse()))
                    .ifPresent(vers::add);
        }
        String nouvelle = vers.isEmpty() ? null : String.join(",", vers);
        if (Objects.equals(nouvelle, d.getRedirection())) {
            return;
        }
        serveur.getObject().rediriger(d.getAdresse(), List.copyOf(vers));
        transaction.executeWithoutResult(s -> departs.findById(departId).ifPresent(x -> {
            x.setRedirection(nouvelle);
            x.setDateModification(Instant.now());
        }));
        log.info("Départ {} : courrier {}", d.getAdresse(), nouvelle == null ? "gardé dans la boîte"
                : "redirigé vers " + nouvelle);
    }

    // ---- Copies -----------------------------------------------------------------------------------------------

    private int copier(UUID departId, int budget) {
        DepartMessagerieEntity d = departs.findById(departId).orElseThrow();
        int restant = budget;
        for (TransfertMessagerieEntity t : d.getTransferts()) {
            if (restant <= 0) {
                break;
            }
            if (t.getStatut() != Statut.EN_COPIE || t.getTentatives() >= TENTATIVES_MAX) {
                continue;
            }
            try {
                restant -= copierUnPeu(d, t, restant);
            } catch (RuntimeException e) {
                log.warn("Départ {} : copie vers la boîte {} en échec : {}", d.getAdresse(), t.getBoiteCibleId(),
                        e.getMessage());
                modifier(departId, t.getId(), x -> {
                    x.setTentatives(x.getTentatives() + 1);
                    x.setDerniereErreur(tronquer(e.getMessage()));
                });
            }
        }
        return restant;
    }

    /** Une étape de la copie d'un transfert ; rend le nombre de messages copiés. */
    private int copierUnPeu(DepartMessagerieEntity d, TransfertMessagerieEntity t, int budget) {
        BoiteMessagerieEntity source = boites.findById(t.getBoiteSourceId()).orElseThrow();
        BoiteMessagerieEntity cible = boites.findById(t.getBoiteCibleId()).orElse(null);
        if (cible == null || cible.getStatut() != BoiteMessagerieEntity.Statut.ACTIVE) {
            // Le destinataire est parti entre-temps : le transfert attend un autre occupant.
            modifier(d.getId(), t.getId(), x -> {
                x.setStatut(Statut.EN_ATTENTE);
                x.setBoiteCibleId(null);
                x.setOccupation(null);
                x.setRacineCible(null);
                x.setDerniereErreur("La boîte du destinataire n'est plus ouverte : un autre destinataire est attendu.");
            });
            return 0;
        }
        if (source.getStatut() != BoiteMessagerieEntity.Statut.ACTIVE) {
            throw new IllegalStateException("La boîte " + source.getAdresse() + " n'est plus ouverte : copie impossible.");
        }
        return connexion.avecBoite(source, de -> connexion.avecBoite(cible, vers -> {
            if (t.getRacineCible() == null) {
                String racine = racineLibre(vers, PREFIXE_ARCHIVE + d.getNom());
                transaction.executeWithoutResult(s -> departs.findById(d.getId()).ifPresent(x -> {
                    for (TransfertMessagerieEntity y : x.getTransferts()) {
                        boolean lui = y.getId().equals(t.getId());
                        boolean doublon = y.getStatut() == Statut.DOUBLON && y.getRacineCible() == null
                                && cible.getId().equals(y.getBoiteCibleId());
                        if (lui || doublon) {
                            y.setRacineCible(racine);
                            y.setDateModification(Instant.now());
                        }
                    }
                }));
                t.setRacineCible(racine);
            }
            if (t.getTailleOctets() == null) {
                // Mesure et quota d'abord ; la copie commence au passage suivant, le serveur
                // ayant pu recharger ses comptes.
                long taille = CopieDeBoite.taille(de, t.getRacineSource());
                long occupe = CopieDeBoite.taille(vers, null);
                Integer ajout = agrandirSiBesoin(cible, taille, occupe);
                modifier(d.getId(), t.getId(), x -> {
                    x.setTailleOctets(taille);
                    x.setQuotaAjouteMo(ajout);
                });
                return 0;
            }
            Avancement depart = new Avancement(t.getAvancementDossier(), t.getAvancementUid(), t.getCopies());
            int avant = t.getCopies();
            int[] copies = {avant};
            boolean fini = CopieDeBoite.copier(de, t.getRacineSource(), vers, t.getRacineCible(), depart, budget,
                    a -> {
                        copies[0] = a.copies();
                        modifier(d.getId(), t.getId(), x -> {
                            x.setAvancementDossier(a.dossier());
                            x.setAvancementUid(a.dernierUid());
                            x.setCopies(a.copies());
                            x.setTentatives(0);
                            x.setDerniereErreur(null);
                        });
                    });
            if (fini) {
                modifier(d.getId(), t.getId(), x -> {
                    x.setStatut(Statut.COPIE);
                    x.setDateFin(Instant.now());
                });
                log.info("Départ {} : {} message(s) copié(s) dans {} sous « {} »", d.getAdresse(), copies[0],
                        cible.getAdresse(), t.getRacineCible());
            }
            return copies[0] - avant;
        }));
    }

    /**
     * Agrandit le quota du destinataire de la taille de l'archive, si elle
     * n'y tient pas ; rend ce qui a été ajouté, en Mio, ou {@code null}.
     */
    private Integer agrandirSiBesoin(BoiteMessagerieEntity cible, long taille, long occupe) {
        long quota = (long) cible.getQuotaMo() * MIO;
        if (occupe + taille <= quota) {
            return null;
        }
        int ajout = (int) Math.max(1, (taille + MIO - 1) / MIO);
        int nouveau = cible.getQuotaMo() + ajout;
        serveur.getObject().changerQuota(cible.getAdresse(), nouveau);
        transaction.executeWithoutResult(s -> boites.findById(cible.getId()).ifPresent(b -> {
            b.setQuotaMo(nouveau);
            b.setDateModification(Instant.now());
        }));
        log.info("Quota de {} porté de {} à {} Mo pour recevoir une archive de {} octets", cible.getAdresse(),
                cible.getQuotaMo(), nouveau, taille);
        return ajout;
    }

    /** « Archives — Nom », ou « Archives — Nom (2) »… s'il existe déjà dans la boîte. */
    static String racineLibre(Store store, String souhaitee) throws MessagingException {
        char sep = store.getDefaultFolder().getSeparator();
        String base = souhaitee.replace(sep, ' ').replace('%', ' ').replace('*', ' ')
                .replaceAll("\\s+", " ").strip();
        String nom = base;
        for (int i = 2; store.getFolder(nom).exists(); i++) {
            nom = base + " (" + i + ")";
        }
        return nom;
    }

    // ---- Nettoyage et fermeture -------------------------------------------------------------------------------

    /**
     * Une archive déplacée chez le titulaire est retirée de chez l'intérimaire,
     * sauf si un autre poste du départ la lui laisse.
     */
    private void nettoyerLesSources(UUID departId) {
        DepartMessagerieEntity d = departs.findById(departId).orElseThrow();
        for (TransfertMessagerieEntity t : d.getTransferts()) {
            if (!Boolean.TRUE.equals(t.getSourceASupprimer())
                    || (t.getStatut() != Statut.COPIE && t.getStatut() != Statut.DOUBLON)) {
                continue;
            }
            boolean encoreUtilisee = d.getTransferts().stream()
                    .anyMatch(x -> Statut.EN_VIGUEUR.contains(x.getStatut())
                            && Objects.equals(x.getBoiteCibleId(), t.getBoiteSourceId())
                            && Objects.equals(x.getRacineCible(), t.getRacineSource()));
            BoiteMessagerieEntity source = boites.findById(t.getBoiteSourceId()).orElse(null);
            try {
                if (!encoreUtilisee && source != null && source.getStatut() == BoiteMessagerieEntity.Statut.ACTIVE
                        && t.getRacineSource() != null) {
                    connexion.avecBoite(source, store -> {
                        CopieDeBoite.supprimerArborescence(store, t.getRacineSource());
                        return null;
                    });
                    log.info("Départ {} : archive « {} » retirée de {}", d.getAdresse(), t.getRacineSource(),
                            source.getAdresse());
                }
                modifier(departId, t.getId(), x -> x.setSourceASupprimer(false));
            } catch (RuntimeException e) {
                log.warn("Départ {} : archive « {} » non retirée de {} : {}", d.getAdresse(), t.getRacineSource(),
                        source != null ? source.getAdresse() : t.getBoiteSourceId(), e.getMessage());
                modifier(departId, t.getId(), x -> x.setDerniereErreur(tronquer(e.getMessage())));
            }
        }
    }

    /** Tout est copié : la boîte est fermée sur le serveur de mail, et gardée. */
    private void fermerSiTermine(UUID departId) {
        DepartMessagerieEntity d = departs.findById(departId).orElseThrow();
        if (d.getStatut() != DepartMessagerieEntity.Statut.EN_COURS || d.getTransferts().stream()
                .anyMatch(t -> t.getStatut() == Statut.EN_ATTENTE || t.getStatut() == Statut.EN_COPIE)) {
            return;
        }
        serveur.getObject().activer(d.getAdresse(), false);
        Instant maintenant = Instant.now();
        transaction.executeWithoutResult(s -> {
            boites.findById(d.getBoiteId()).ifPresent(b -> {
                b.setStatut(BoiteMessagerieEntity.Statut.FERMEE);
                b.setDateModification(maintenant);
            });
            departs.findById(departId).ifPresent(x -> {
                x.setStatut(DepartMessagerieEntity.Statut.TERMINE);
                x.setDateFin(maintenant);
                x.setDerniereErreur(null);
                x.setTentatives(0);
                x.setDateModification(maintenant);
            });
        });
        log.info("Départ {} terminé : boîte fermée, courrier redirigé vers {}", d.getAdresse(), d.getRedirection());
    }

    /** Le compte est réactivé : boîte rouverte, courrier rendu, copies gardées. */
    private void revenir(UUID departId) {
        DepartMessagerieEntity d = departs.findById(departId).orElseThrow();
        ServeurMessageriePort port = serveur.getObject();
        BoiteMessagerieEntity boite = boites.findById(d.getBoiteId()).orElseThrow();
        if (boite.getStatut() == BoiteMessagerieEntity.Statut.FERMEE) {
            port.activer(d.getAdresse(), true);
        }
        port.rediriger(d.getAdresse(), List.of());
        Instant maintenant = Instant.now();
        transaction.executeWithoutResult(s -> {
            boites.findById(d.getBoiteId()).ifPresent(b -> {
                if (b.getStatut() == BoiteMessagerieEntity.Statut.FERMEE) {
                    b.setStatut(BoiteMessagerieEntity.Statut.ACTIVE);
                    b.setDateModification(maintenant);
                }
            });
            departs.findById(departId).ifPresent(x -> {
                x.setStatut(DepartMessagerieEntity.Statut.REVENU);
                x.setRedirection(null);
                x.setDateFin(maintenant);
                x.setDateModification(maintenant);
                for (TransfertMessagerieEntity t : x.getTransferts()) {
                    if (t.getStatut() == Statut.EN_ATTENTE || t.getStatut() == Statut.EN_COPIE) {
                        t.setStatut(Statut.INTERROMPU);
                        t.setDateFin(maintenant);
                        t.setDateModification(maintenant);
                    }
                }
            });
        });
        log.info("Retour du titulaire de {} : boîte rouverte, courrier rendu, copies gardées", d.getAdresse());
    }

    private void modifier(UUID departId, UUID transfertId, Consumer<TransfertMessagerieEntity> changement) {
        transaction.executeWithoutResult(s -> departs.findById(departId).ifPresent(d -> {
            for (TransfertMessagerieEntity t : d.getTransferts()) {
                if (t.getId().equals(transfertId)) {
                    changement.accept(t);
                    t.setDateModification(Instant.now());
                }
            }
            d.setDateModification(Instant.now());
        }));
    }

    // ---- Administration ---------------------------------------------------------------------------------------

    public List<DepartMessagerieEntity> lister() {
        utilsService.hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        return departs.findAllByOrderByDateDepartDesc();
    }

    /**
     * Le destinataire d'un transfert en attente (départ sans poste, poste
     * vacant), choisi par un administrateur : une boîte ouverte, personnelle
     * ou partagée.
     */
    public DepartMessagerieEntity choisirDestinataire(UUID departId, UUID transfertId, UUID boiteId) {
        utilsService.hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        if (boiteId == null) {
            throw new RequeteInvalideException("DESTINATAIRE_REQUIS", "Choisissez la boîte qui reçoit l'archive.");
        }
        DepartMessagerieEntity resultat = transaction.execute(s -> {
            DepartMessagerieEntity d = departs.findById(departId)
                    .orElseThrow(() -> new RessourceIntrouvableException("Départ introuvable."));
            TransfertMessagerieEntity t = d.getTransferts().stream().filter(x -> x.getId().equals(transfertId))
                    .findFirst().orElseThrow(() -> new RessourceIntrouvableException("Transfert introuvable."));
            if (d.getStatut() != DepartMessagerieEntity.Statut.EN_COURS || t.getStatut() != Statut.EN_ATTENTE) {
                throw new ConflitMetierException("TRANSFERT_NON_EN_ATTENTE",
                        "Ce transfert a déjà un destinataire, ou le départ est clos.");
            }
            BoiteMessagerieEntity cible = boites.findById(boiteId)
                    .orElseThrow(() -> new RessourceIntrouvableException("Boîte de messagerie introuvable."));
            if (cible.getId().equals(d.getBoiteId()) || cible.getStatut() != BoiteMessagerieEntity.Statut.ACTIVE) {
                throw new ConflitMetierException("DESTINATAIRE_INVALIDE",
                        "Choisissez une autre boîte, ouverte, que celle du départ.");
            }
            attribuer(d, t, cible, Occupation.ADMIN);
            d.setDerniereErreur(null);
            d.setDateModification(Instant.now());
            return departs.save(d);
        });
        log.info("Départ {} : destinataire {} choisi par l'administrateur {}", resultat.getAdresse(),
                boites.findById(boiteId).map(BoiteMessagerieEntity::getAdresse).orElse("?"), administrateur());
        return resultat;
    }

    /** Remet à zéro les échecs d'un départ : ses copies reprennent au passage suivant. */
    public DepartMessagerieEntity reessayer(UUID departId) {
        utilsService.hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        return transaction.execute(s -> {
            DepartMessagerieEntity d = departs.findById(departId)
                    .orElseThrow(() -> new RessourceIntrouvableException("Départ introuvable."));
            d.setTentatives(0);
            d.setDerniereErreur(null);
            for (TransfertMessagerieEntity t : d.getTransferts()) {
                t.setTentatives(0);
            }
            d.setDateModification(Instant.now());
            return departs.save(d);
        });
    }

    private String administrateur() {
        UserData u = utilsService.getCurrentUserData();
        return u != null ? u.username() : "?";
    }

    private static String tronquer(String message) {
        String m = message == null ? "Erreur inconnue" : message;
        return m.length() > 500 ? m.substring(0, 500) : m;
    }

    /** Adresses des boîtes, pour l'affichage. */
    public java.util.Map<UUID, String> adresses(java.util.Collection<UUID> ids) {
        java.util.Map<UUID, String> resultat = new java.util.HashMap<>();
        boites.findAllById(ids.stream().filter(Objects::nonNull).distinct().toList())
                .forEach(b -> resultat.put(b.getId(), b.getAdresse()));
        return resultat;
    }

    /** Vrai si les échecs du transfert attendent qu'un administrateur relance. */
    public static boolean bloque(TransfertMessagerieEntity t) {
        return t.getStatut() == Statut.EN_COPIE && t.getTentatives() >= TENTATIVES_MAX;
    }
}
