package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.PiecesDepense;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation.Personne;
import com.sodepa.erp.budgetaire.reallocation.application.LigneReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ExporterEtatInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ExporterTableauInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerReallocationsInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.PieceReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtatReallocationsOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtatReallocationsOutput.LigneModifiee;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtatReallocationsOutput.Synthese;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.TableauRectifieOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.PieceReallocationRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.ReallocationRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.motifRecherche;

/** Liste, boîte de réception, dossier et état consolidé des réallocations (US-BUD-308). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConsultationReallocationAdapter {

    private static final Sort RECENTES = Sort.by(Sort.Order.desc("demandeLe"), Sort.Order.desc("numero"));
    /** Les plus anciennes d'abord : ce sont elles qui attendent depuis le plus longtemps. */
    private static final Sort ANCIENNES = Sort.by("demandeLe", "numero");
    private static final Set<ActionReallocation> FRANCHIES = Arrays.stream(ActionReallocation.values())
            .filter(ActionReallocation::duCircuit).collect(Collectors.toUnmodifiableSet());

    private static final List<Colonne<Synthese>> SYNTHESE = List.of(
            Colonne.texte("Niveau", 8, s -> String.valueOf(s.niveau())),
            Colonne.texte("Décision", 40, Synthese::niveauLibelle),
            Colonne.texte("État", 26, Synthese::etatLibelle),
            Colonne.texte("Demandes", 10, s -> String.valueOf(s.nombre())),
            Colonne.montant("Montant", Synthese::montant));

    private static final List<Colonne<TableauRectifieOutput>> TABLEAU = List.of(
            Colonne.texte("Ligne source", 22, TableauRectifieOutput::ligneSource),
            Colonne.texte("Libellé", 30, TableauRectifieOutput::libelleSource),
            Colonne.montant("Montant initial", TableauRectifieOutput::montantInitial),
            Colonne.montant("Montant consommé", TableauRectifieOutput::consomme),
            Colonne.montant("Crédit disponible", TableauRectifieOutput::disponible),
            Colonne.montant("Montant à transférer", TableauRectifieOutput::montantTransfere),
            Colonne.texte("Ligne bénéficiaire", 30, t -> t.ligneBeneficiaire() + " " + t.libelleBeneficiaire()),
            Colonne.montant("Crédit initial", TableauRectifieOutput::creditInitial),
            Colonne.montant("Nouveau crédit", TableauRectifieOutput::nouveauCredit));

    private final ReallocationRepository reallocationRepository;
    private final PieceReallocationRepository pieceRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final DossierReallocation dossier;
    private final PiecesDepense pieces;
    private final LignesDepense lignesDepense;
    private final ParametresEnVigueur parametres;
    private final PerimetreBudgetaire perimetre;
    private final ExportListe export;
    private final UtilsService utilsService;
    private final Clock horloge;

    public PageRecord<ReallocationOutput> lister(ListerReallocationsInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_REALLOCATION_INFO);

        if (input.niveau() != null && (input.niveau() < 1 || input.niveau() > NiveauReallocation.values().length)) {
            throw new RequeteInvalideException("NIVEAU_INVALIDE", "Le niveau va de 1 à 3.");
        }
        Perimetre portee = perimetre.courant();
        return page(reallocationRepository.rechercher(input.exerciceId(), input.structureId(),
                input.niveau() == null ? null : NiveauReallocation.de(input.niveau()),
                input.etat() == null ? EnumSet.allOf(EtatReallocation.class) : EnumSet.of(input.etat()),
                motifRecherche(input.texte()), portee.toutes(), portee.pourRequete(), moi(),
                CircuitReferentielBudgetaire.page(input.pageable(), RECENTES)));
    }

    /** Demandes qui attendent un geste de l'utilisateur, d'après ses habilitations et ce qu'il a déjà fait. */
    public PageRecord<ReallocationOutput> aTraiter(Pageable pageable) {
        utilsService.hasPermission(Permissions.GET_BUDGET_REALLOCATION_INFO);

        Map<Personne, Set<EtatReallocation>> etats = new EnumMap<>(Personne.class);
        for (Personne personne : Personne.values()) {
            etats.put(personne, EnumSet.noneOf(EtatReallocation.class));
        }
        Arrays.stream(GesteReallocation.values()).filter(g -> utilsService.detientUnePermission(g.permission()))
                .forEach(g -> etats.get(g.personne()).addAll(g.etatsEnAttente()));
        Set<EtatReallocation> desAutres = EnumSet.copyOf(etats.get(Personne.PAS_LE_DEMANDEUR));
        desAutres.addAll(etats.get(Personne.TOUTE));
        Perimetre portee = perimetre.courant();
        return page(reallocationRepository.aTraiter(moi(), etats.get(Personne.LE_DEMANDEUR), desAutres,
                etats.get(Personne.NOUVELLE), FRANCHIES, portee.toutes(), portee.pourRequete(),
                CircuitReferentielBudgetaire.page(pageable, ANCIENNES)));
    }

    public ReallocationDetailOutput consulter(UUID reallocationId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_REALLOCATION_INFO);
        return dossier.detail(dossier.accessible(reallocationId));
    }

    public FichierExport telechargerPiece(PieceReallocationInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_REALLOCATION_INFO);

        ReallocationEntity r = dossier.accessible(input.reallocationId());
        return pieces.lire(pieceRepository.findByIdAndReallocationId(input.pieceId(), r.getId())
                .orElseThrow(() -> new RessourceIntrouvableException("Cette pièce n'est pas dans le dossier."))
                .getDocumentId());
    }

    /** Tableau type de la procédure, avec les montants du jour de l'exécution. */
    public FichierExport exporterTableau(ExporterTableauInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_REALLOCATION_INFO);

        ReallocationDetailOutput d = dossier.detail(dossier.accessible(input.reallocationId()));
        if (d.execution() == null) {
            throw new ConflitMetierException("REALLOCATION_NON_EXECUTEE",
                    "Le tableau rectifié n'existe qu'une fois la réallocation exécutée.");
        }
        TableauRectifieOutput t = d.execution().tableau();
        List<String> contexte = new ArrayList<>(List.of("Demande " + d.reallocation().numero() + " · Décision "
                + d.reallocation().decisionNumero() + " · Budget " + d.reallocation().annee() + ", version rectifiée n° "
                + d.execution().versionRang()));
        if (t.creditOuvertSource() != t.montantInitial()) {
            contexte.add("La ligne source avait déjà été modifiée : son crédit était de " + fcfa(t.creditOuvertSource())
                    + " avant ce transfert.");
        }
        return export.exporter("tableau-" + d.reallocation().numero(), "Tableau budgétaire rectifié", input.format(),
                TABLEAU, contexte, List.of(t));
    }

    /** Nombre et montant par niveau et par état, et les lignes trop souvent modifiées. */
    public EtatReallocationsOutput etatConsolide(int annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_REALLOCATION_INFO);

        ExerciceBudgetaireEntity exercice = exerciceRepository.findByAnnee(annee)
                .orElseThrow(() -> new RessourceIntrouvableException("Le budget " + annee + " n'existe pas."));
        Perimetre portee = perimetre.courant();
        List<Synthese> synthese = reallocationRepository.synthese(exercice.getId(), portee.toutes(), portee.pourRequete())
                .stream().map(l -> synthese((NiveauReallocation) l[0], (EtatReallocation) l[1], (Long) l[2], (Long) l[3]))
                .sorted(Comparator.comparing(Synthese::niveau).thenComparing(Synthese::etat)).toList();
        int seuil = parametres.valeur(CodeParametre.REALLOCATION_ALERTE_REPETITION, LocalDate.now(horloge))
                .intValueExact();
        return new EtatReallocationsOutput(annee, synthese.stream().mapToLong(Synthese::nombre).sum(),
                synthese.stream().mapToLong(Synthese::montant).sum(), synthese, seuil,
                lignesModifiees(reallocationRepository.lignesTropModifiees(exercice.getId(), seuil, portee.toutes(),
                        portee.pourRequete())));
    }

    private static Synthese synthese(NiveauReallocation niveau, EtatReallocation etat, long nombre, long montant) {
        return new Synthese(niveau.numero(), niveau.libelle(), etat, etat.libelle(), nombre, montant);
    }

    private List<LigneModifiee> lignesModifiees(List<Object[]> rangs) {
        if (rangs.isEmpty()) {
            return List.of();
        }
        Map<UUID, LigneReallocation> lignes = reallocationRepository.lignes(rangs.stream().map(r -> (UUID) r[0]).toList())
                .stream().collect(Collectors.toMap(LigneReallocation::id, Function.identity()));
        Map<UUID, String> structures = lignesDepense.structures(lignes.values().stream()
                .map(LigneReallocation::structureId).collect(Collectors.toSet()));
        return rangs.stream().map(r -> {
            LigneReallocation l = lignes.get((UUID) r[0]);
            return new LigneModifiee(l.id(), l.reference(), l.libelle(), structures.get(l.structureId()), (Long) r[1],
                    (Long) r[2], (Long) r[3]);
        }).toList();
    }

    public FichierExport exporterEtat(ExporterEtatInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_REALLOCATION_INFO);

        EtatReallocationsOutput etat = etatConsolide(input.annee());
        List<String> contexte = new ArrayList<>(List.of("Budget " + etat.annee() + " · " + etat.nombre()
                + " demande(s) pour " + fcfa(etat.montant())));
        if (!perimetre.courant().toutes()) {
            contexte.add("Limité aux structures du périmètre de l'éditeur");
        }
        etat.lignesModifiees().forEach(l -> contexte.add("Modifiée plus de " + etat.seuilRepetition() + " fois : "
                + l.reference() + " (" + l.structure() + "), " + l.nombre() + " réallocations"));
        return export.exporter("etat-reallocations-" + etat.annee(), "État consolidé des réallocations", input.format(),
                SYNTHESE, contexte, etat.parNiveauEtEtat());
    }

    private PageRecord<ReallocationOutput> page(Page<ReallocationEntity> page) {
        Map<UUID, ReallocationOutput> parId = dossier.fiches(page.getContent()).stream()
                .collect(Collectors.toMap(ReallocationOutput::id, Function.identity()));
        return CircuitReferentielBudgetaire.versPageRecord(page.map(r -> parId.get(r.getId())));
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
