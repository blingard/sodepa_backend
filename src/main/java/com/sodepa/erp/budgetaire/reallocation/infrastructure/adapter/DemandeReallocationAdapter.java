package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense.Prefixe;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LignesImputablesAdapter;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.LigneReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.TypePieceReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ClasserReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.CompleterReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DemanderReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ClassementOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneReallouableOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ClassementReallocation.Classement;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.ReallocationRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Demande de réallocation, du côté de celui qui la présente (US-BUD-301).
 *
 * <p>
 * Un responsable demande un crédit pour sa structure, ou à partir d'elle :
 * l'une des deux lignes au moins est dans son périmètre. La demande peut
 * dépasser le disponible de la ligne source ; c'est l'analyse qui le constate,
 * à la lecture d'une situation qu'une unité ne voit pas toujours.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DemandeReallocationAdapter {

    private static final int LIGNES_PROPOSEES = 20;

    private final ReallocationRepository reallocationRepository;
    private final SituationLigneRepository situationRepository;
    private final ClassementReallocation classement;
    private final DossierReallocation dossier;
    private final SuiviReallocation suivi;
    private final LignesDepense lignesDepense;
    private final NumerosDepense numeros;
    private final PerimetreBudgetaire perimetre;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Soumet la fiche ; les rubriques absentes sont toutes signalées à la fois. */
    @Transactional
    public ReallocationDetailOutput demander(DemanderReallocationInput input) {
        utilsService.hasPermission(Permissions.DEMANDER_BUDGET_REALLOCATION);

        List<MultipartFile> pieces = SuiviReallocation.presents(input.pieces());
        exigerComplete(input, pieces);
        LigneReallocation[] lignes = controler(input.ligneSourceId(), input.ligneCibleId(), input.montant());
        LigneReallocation source = lignes[0];
        LigneReallocation cible = lignes[1];
        ExerciceBudgetaireEntity exercice = lignesDepense.exercice(source.exerciceId());
        // Deux demandes simultanées sur la même ligne se voient l'une l'autre dans le cumul.
        situationRepository.creerSiAbsente(source.id());
        situationRepository.verrouiller(List.of(source.id()));
        Classement niveau = classement.classer(source, cible, input.montant(), LocalDate.now(horloge));

        ReallocationEntity r = ReallocationEntity.builder()
                .id(UUID.randomUUID())
                .numero(numeros.suivant(Prefixe.REA, exercice, cible.structureId()))
                .exerciceId(exercice.getId())
                .ligneSourceId(source.id())
                .ligneCibleId(cible.id())
                .structureSourceId(source.structureId())
                .structureCibleId(cible.structureId())
                .montant(input.montant())
                .objet(rubrique(input.objet(), 500, "L'objet"))
                .justification(rubrique(input.justification(), 4000, "La justification"))
                .urgence(input.urgence())
                .impact(rubrique(input.impact(), 2000, "L'impact attendu"))
                .risques(rubrique(input.risques(), 2000, "Les risques"))
                .demandeur(suivi.moi())
                .demandeLe(horloge.instant())
                .niveau(niveau.niveau())
                .taux(niveau.taux())
                .seuil(niveau.seuil())
                .dejaRealloue(niveau.dejaRealloue())
                .etat(EtatReallocation.SOUMISE)
                .cycle(1)
                .build();
        r.setListeDesCriteres(niveau.criteres());
        reallocationRepository.saveAndFlush(r);
        pieces.forEach(p -> suivi.joindre(r, TypePieceReallocation.JUSTIFICATIF, p));
        suivi.tracer(r, ActionReallocation.DEMANDE, null);
        suivi.passerA(r, EtatReallocation.SOUMISE);
        log.info("Réallocation {} demandée : {} FCFA, {}.", r.getNumero(), r.getMontant(), r.getNiveau());
        return dossier.enregistrer(r);
    }

    /** Répond à la question posée ; le circuit reprend où il s'était arrêté, au même niveau (US-BUD-304). */
    @Transactional
    public ReallocationDetailOutput completer(CompleterReallocationInput input) {
        utilsService.hasPermission(Permissions.DEMANDER_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.COMPLETER);
        String reponse = texte(input.reponse(), 4000, "REPONSE_OBLIGATOIRE", "Répondez à la question posée.");
        SuiviReallocation.presents(input.pieces()).forEach(p -> suivi.joindre(r, TypePieceReallocation.COMPLEMENT, p));
        suivi.tracer(r, ActionReallocation.COMPLEMENT_FOURNI, reponse);
        r.setComplementQuestion(null);
        suivi.reprendre(r);
        return dossier.enregistrer(r);
    }

    /** Le demandeur retire sa demande, tant que le DG n'a pas décidé. */
    @Transactional
    public ReallocationDetailOutput abandonner(TexteReallocationInput input) {
        utilsService.hasPermission(Permissions.DEMANDER_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.ABANDONNER);
        suivi.clore(r, ActionReallocation.ABANDON, EtatReallocation.ABANDONNEE, input.texte());
        return dossier.enregistrer(r);
    }

    // ─── Aide à la saisie ───────────────────────────────────────────────────

    /** Lignes de dépense des budgets exécutoires ; le disponible n'est montré que dans le périmètre. */
    @Transactional(readOnly = true)
    public List<LigneReallouableOutput> chercherLignes(String recherche) {
        utilsService.hasPermission(Permissions.DEMANDER_BUDGET_REALLOCATION);

        String compacte = LignesImputablesAdapter.compacter(recherche);
        String normalisee = CleMetier.normaliser(recherche);
        Perimetre portee = perimetre.courant();
        return reallocationRepository.lignesReallouables(compacte, normalisee.isEmpty() ? compacte : normalisee,
                        LIGNES_PROPOSEES).stream()
                .map(l -> new LigneReallouableOutput(UUID.fromString((String) l[0]), (String) l[1], (String) l[2],
                        ((Number) l[3]).intValue(), portee.couvre(UUID.fromString((String) l[5]))
                        ? ((Number) l[4]).longValue() : null)).toList();
    }

    /** Niveau qu'aurait la demande si elle était soumise maintenant. */
    @Transactional(readOnly = true)
    public ClassementOutput classer(ClasserReallocationInput input) {
        utilsService.hasPermission(Permissions.DEMANDER_BUDGET_REALLOCATION);

        LigneReallocation[] lignes = controler(input.ligneSourceId(), input.ligneCibleId(), input.montant());
        return DossierReallocation.classement(classement.classer(lignes[0], lignes[1], input.montant(),
                LocalDate.now(horloge)));
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    private static void exigerComplete(DemanderReallocationInput input, List<MultipartFile> pieces) {
        Map<String, String> manquants = new LinkedHashMap<>();
        exiger(manquants, input.ligneSourceId() != null, "ligneSourceId", "la ligne à diminuer");
        exiger(manquants, input.ligneCibleId() != null, "ligneCibleId", "la ligne à renforcer");
        exiger(manquants, input.montant() != null, "montant", "le montant");
        exiger(manquants, saisi(input.objet()), "objet", "l'objet");
        exiger(manquants, saisi(input.justification()), "justification", "la justification technique");
        exiger(manquants, input.urgence() != null, "urgence", "le degré d'urgence");
        exiger(manquants, saisi(input.impact()), "impact", "l'impact attendu");
        exiger(manquants, saisi(input.risques()), "risques", "les risques en cas de refus");
        exiger(manquants, !pieces.isEmpty(), "pieces", "au moins une pièce justificative");
        if (!manquants.isEmpty()) {
            throw new RequeteInvalideException("DEMANDE_INCOMPLETE", "La fiche est incomplète, il manque "
                    + String.join(", ", manquants.values()) + ".",
                    Map.of("champsManquants", List.copyOf(manquants.keySet())));
        }
    }

    private static void exiger(Map<String, String> manquants, boolean present, String champ, String libelle) {
        if (!present) {
            manquants.put(champ, libelle);
        }
    }

    private static boolean saisi(String texte) {
        return texte != null && !texte.isBlank();
    }

    private static String rubrique(String valeur, int longueurMax, String nom) {
        return texte(valeur, longueurMax, "RUBRIQUE_TROP_LONGUE", nom + " est trop long");
    }

    /** @return la ligne source, puis la ligne bénéficiaire */
    private LigneReallocation[] controler(UUID sourceId, UUID cibleId, Long montant) {
        if (sourceId == null || cibleId == null || montant == null) {
            throw new RequeteInvalideException("DEMANDE_INCOMPLETE", "Indiquez les deux lignes et le montant.");
        }
        if (sourceId.equals(cibleId)) {
            throw new RequeteInvalideException("LIGNES_IDENTIQUES",
                    "La ligne à diminuer et la ligne à renforcer doivent être différentes.");
        }
        if (montant <= 0 || montant > LigneBudgetaireAdapter.CREDIT_MAX) {
            throw new RequeteInvalideException("MONTANT_INVALIDE", "Indiquez un montant en FCFA, d'au moins 1.");
        }
        Map<UUID, LigneReallocation> lignes = reallocationRepository.lignes(List.of(sourceId, cibleId)).stream()
                .collect(Collectors.toMap(LigneReallocation::id, Function.identity()));
        if (lignes.size() != 2) {
            throw new RequeteInvalideException("LIGNE_INTROUVABLE", "Une des lignes choisies n'existe pas.");
        }
        LigneReallocation source = lignes.get(sourceId);
        LigneReallocation cible = lignes.get(cibleId);
        if (source.sens() != SensBudgetaire.DEPENSE || cible.sens() != SensBudgetaire.DEPENSE) {
            throw new RequeteInvalideException("LIGNE_DE_RECETTE",
                    "Une réallocation déplace un crédit entre deux lignes de dépense.");
        }
        if (!source.exerciceId().equals(cible.exerciceId())) {
            throw new RequeteInvalideException("LIGNES_D_EXERCICES_DIFFERENTS",
                    "Les deux lignes appartiennent au même exercice.");
        }
        ExerciceBudgetaireEntity exercice = lignesDepense.exercice(source.exerciceId());
        if (exercice.getEtat() != EtatExercice.EXECUTOIRE) {
            throw new ConflitMetierException("BUDGET_NON_EXECUTOIRE", "Le budget " + exercice.getAnnee()
                    + " n'est pas exécutoire : ses crédits ne se déplacent pas.");
        }
        Perimetre portee = perimetre.courant();
        if (!portee.couvre(source.structureId()) && !portee.couvre(cible.structureId())) {
            throw new AccesRefuseException("Aucune de ces deux lignes n'est dans votre périmètre budgétaire.");
        }
        return new LigneReallocation[]{source, cible};
    }
}
