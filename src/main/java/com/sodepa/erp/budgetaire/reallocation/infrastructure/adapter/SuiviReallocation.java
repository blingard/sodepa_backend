package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.JoursOuvres;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.PiecesDepense;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.TypePieceReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.EtapeReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.PieceReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.EtapeReallocationRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.PieceReallocationRepository;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/** Avancement d'une demande : l'historique, l'état suivant et ceux qu'il faut prévenir, les pièces du dossier. */
@Component
@RequiredArgsConstructor
public class SuiviReallocation {

    private static final String TYPE_GED = "BUDGET_REALLOCATION";
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final EtapeReallocationRepository etapeRepository;
    private final PieceReallocationRepository pieceRepository;
    private final PiecesDepense pieces;
    private final DestinatairesBudget destinataires;
    private final ParametresEnVigueur parametres;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    String moi() {
        return utilsService.getCurrentUserData().userId();
    }

    /** Écrit l'étape au nom de l'utilisateur connecté. */
    void tracer(ReallocationEntity r, ActionReallocation action, String commentaire) {
        tracer(r, action, moi(), commentaire);
    }

    /** @param acteur nul pour une action de l'ERP lui-même */
    void tracer(ReallocationEntity r, ActionReallocation action, String acteur, String commentaire) {
        etapeRepository.save(EtapeReallocationEntity.builder()
                .id(UUID.randomUUID())
                .reallocationId(r.getId())
                .rang(etapeRepository.countByReallocationId(r.getId()) + 1)
                .cycle(r.getCycle())
                .action(action)
                .acteur(acteur)
                .le(horloge.instant())
                .commentaire(commentaire)
                .build());
    }

    /** Fait passer la demande à cet état et prévient ceux qui ont la main ; le délai du comité part de là. */
    void passerA(ReallocationEntity r, EtatReallocation etat) {
        r.setEtat(etat);
        r.setRelanceLe(null);
        r.setEcheanceAvis(etat == EtatReallocation.AU_COMITE ? echeanceDuComite() : null);
        prevenir(r, etat);
    }

    private LocalDate echeanceDuComite() {
        LocalDate aujourdhui = LocalDate.now(horloge);
        return JoursOuvres.apres(aujourdhui,
                parametres.valeur(CodeParametre.REALLOCATION_DELAI_COMITE, aujourdhui).intValueExact());
    }

    /** Renvoie la question au demandeur ; sa réponse reprendra le circuit ici (US-BUD-304). */
    void demanderComplement(ReallocationEntity r, String question) {
        r.setComplementQuestion(texte(question, 2000, "QUESTION_OBLIGATOIRE", "Indiquez ce que le demandeur doit préciser."));
        r.setEtatReprise(r.getEtat());
        tracer(r, ActionReallocation.COMPLEMENT_DEMANDE, r.getComplementQuestion());
        passerA(r, EtatReallocation.COMPLEMENT_DEMANDE);
    }

    /** Reprend le circuit là où il s'était arrêté, au même niveau. */
    void reprendre(ReallocationEntity r) {
        EtatReallocation reprise = r.getEtatReprise();
        r.setEtatReprise(null);
        passerA(r, reprise);
    }

    /** Clôt la demande sans effet sur les crédits. */
    void clore(ReallocationEntity r, ActionReallocation action, EtatReallocation etat, String motif) {
        r.setMotifCloture(texte(motif, 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif."));
        tracer(r, action, r.getMotifCloture());
        passerA(r, etat);
    }

    void joindre(ReallocationEntity r, TypePieceReallocation type, MultipartFile fichier) {
        DocumentGedEntity document = pieces.archiver(fichier, TYPE_GED, r.getId(), type.name(),
                type.libelle() + " — réallocation " + r.getNumero());
        pieceRepository.save(PieceReallocationEntity.builder()
                .id(UUID.randomUUID())
                .reallocationId(r.getId())
                .type(type)
                .documentId(document.getId())
                .nom(document.getNomFichier())
                .deposePar(moi())
                .deposeLe(horloge.instant())
                .build());
    }

    /** Fichiers joints, sans les parties vides qu'un formulaire envoie. */
    static List<MultipartFile> presents(List<MultipartFile> fichiers) {
        return fichiers == null ? List.of() : fichiers.stream().filter(f -> f != null && !f.isEmpty()).toList();
    }

    // ─── Messages ───────────────────────────────────────────────────────────

    private void prevenir(ReallocationEntity r, EtatReallocation etat) {
        switch (etat) {
            case SOUMISE -> auxHabilites(r, Permissions.ANALYSER_BUDGET_REALLOCATION, "Réallocation à analyser",
                    r.getMotifRetour());
            case COMPLEMENT_DEMANDE -> auDemandeur(r, "Complément demandé sur votre réallocation",
                    r.getComplementQuestion());
            case ANALYSEE -> auxHabilites(r, Permissions.PROPOSER_BUDGET_REALLOCATION, "Réallocation à proposer au DG", null);
            case AU_COMITE -> auxHabilites(r, Permissions.DONNER_AVIS_BUDGET_REALLOCATION,
                    "Avis du comité de réallocation attendu", "avis attendu au plus tard le "
                            + JOUR.format(r.getEcheanceAvis()));
            case A_DECIDER -> auxHabilites(r, Permissions.DECIDER_BUDGET_REALLOCATION, "Réallocation à décider", null);
            case EN_ATTENTE_TUTELLE -> auDemandeur(r, "Réallocation en attente de la tutelle", null);
            case EN_ATTENTE_CA -> auxHabilites(r, Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION,
                    "Réallocation en attente de la résolution du CA", null);
            case A_EXECUTER -> auxHabilites(r, Permissions.EXECUTER_BUDGET_REALLOCATION, "Réallocation à exécuter", null);
            case A_REVOIR -> auxHabilites(r, Permissions.EXECUTER_BUDGET_REALLOCATION, "Réallocation à revoir",
                    r.getMotifRetour());
            case EXECUTEE -> auDemandeur(r, "Réallocation exécutée", null);
            case A_REGULARISER_CA -> {
                auDemandeur(r, "Réallocation exécutée", "mesure conservatoire du Directeur Général");
                auxHabilites(r, Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION,
                        "Réallocation à régulariser par le CA", null);
            }
            case REJETEE -> auDemandeur(r, "Réallocation refusée", r.getMotifCloture());
            case ABANDONNEE -> {
                // Le demandeur l'a retirée lui-même : personne n'a plus rien à faire.
            }
        }
    }

    void auxHabilites(ReallocationEntity r, Permissions permission, String titre, String suite) {
        envoyer(r, destinataires.detenteurs(permission), titre, suite);
    }

    private void auDemandeur(ReallocationEntity r, String titre, String suite) {
        envoyer(r, DestinatairesBudget.compte(r.getDemandeur()), titre, suite);
    }

    /** Celui qui agit n'est pas prévenu de ce qu'il vient de faire. */
    void envoyer(ReallocationEntity r, Set<UUID> comptes, String titre, String suite) {
        Set<UUID> autres = new HashSet<>(comptes);
        UUID moi = utilsService.getCurrentUserIdOrNull();
        autres.removeIf(c -> c.equals(moi));
        if (!autres.isEmpty()) {
            evenements.publishEvent(new MessageBudget(autres, titre, r.getNumero() + " — " + r.getObjet() + " : "
                    + fcfa(r.getMontant()) + (suite == null ? "." : ". " + suite)));
        }
    }
}
