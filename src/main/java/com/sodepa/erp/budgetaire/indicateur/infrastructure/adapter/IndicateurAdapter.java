package com.sodepa.erp.budgetaire.indicateur.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.Periodes;
import com.sodepa.erp.budgetaire.commun.Taux;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.indicateur.application.inputs.IndicateursInput;
import com.sodepa.erp.budgetaire.indicateur.application.inputs.SaisirValeurIndicateurInput;
import com.sodepa.erp.budgetaire.indicateur.application.outputs.IndicateurSuiviOutput;
import com.sodepa.erp.budgetaire.indicateur.infrastructure.entities.ValeurIndicateurEntity;
import com.sodepa.erp.budgetaire.indicateur.infrastructure.repo.ValeurIndicateurRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.IndicateurElement;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.EtatRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.repo.RapportRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Valeurs atteintes des indicateurs du plan de performance (US-BUD-406).
 *
 * <p>
 * Le responsable d'un programme renseigne les indicateurs de toute sa branche,
 * celui d'une activité les siens. Le Service du Budget, qui établit le rapport,
 * peut saisir à leur place.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class IndicateurAdapter {

    private final ValeurIndicateurRepository valeurRepository;
    private final ElementProgrammatiqueRepository elementRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final RapportRepository rapportRepository;
    private final CircuitReferentielBudgetaire circuit;
    private final PerimetreBudgetaire perimetre;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional(readOnly = true)
    public List<IndicateurSuiviOutput> listerIndicateurs(IndicateursInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPORT_INFO);

        ExerciceBudgetaireEntity exercice = exercice(input.annee(), input.trimestre());
        boolean ouvert = saisieOuverte(exercice, input.trimestre()) && !remis(exercice.getId(), input.trimestre())
                && utilsService.detientUnePermission(Permissions.SAISIR_BUDGET_INDICATEUR);
        Map<UUID, ElementProgrammatiqueEntity> elements = elements();
        return lire(exercice.getId(), input.trimestre(), elements, id -> ouvert && peutSaisir(id, elements));
    }

    /** Même lecture pour le rapport trimestriel, sans utilisateur. */
    @Transactional(readOnly = true)
    public List<IndicateurSuiviOutput> lirePourLeRapport(UUID exerciceId, int trimestre) {
        return lire(exerciceId, trimestre, elements(), id -> false);
    }

    private List<IndicateurSuiviOutput> lire(UUID exerciceId, int trimestre,
                                             Map<UUID, ElementProgrammatiqueEntity> elements,
                                             Predicate<UUID> modifiable) {
        Map<String, ValeurIndicateurEntity> valeurs = valeurRepository.findByExerciceIdAndTrimestre(exerciceId, trimestre)
                .stream().collect(Collectors.toMap(v -> v.getElementId() + v.getIndicateur(), Function.identity()));
        NomsActeurs noms = circuit.noms(valeurs.values().stream().map(ValeurIndicateurEntity::getSaisiePar));
        return valeurRepository.indicateurs().stream().map(r -> {
            ElementProgrammatiqueEntity e = elements.get((UUID) r[0]);
            IndicateurElement i = (IndicateurElement) r[1];
            ValeurIndicateurEntity v = valeurs.get(e.getId() + i.getLibelle());
            return new IndicateurSuiviOutput(e.getId(), e.getCode(), e.getLibelle(), e.getNiveau(), i.getLibelle(),
                    i.getUnite(), i.getCible(), v == null ? null : v.getValeur(),
                    v == null ? null : Taux.precis(v.getValeur(), i.getCible()), v == null ? null : v.getCommentaire(),
                    v == null ? null : noms.de(v.getSaisiePar()), v == null ? null : v.getSaisieLe(),
                    modifiable.test(e.getId()));
        }).toList();
    }

    @Transactional
    public IndicateurSuiviOutput saisirValeur(SaisirValeurIndicateurInput input) {
        utilsService.hasPermission(Permissions.SAISIR_BUDGET_INDICATEUR);

        ExerciceBudgetaireEntity exercice = exercice(input.annee(), input.trimestre());
        if (input.valeur() == null || input.valeur().signum() < 0) {
            throw new RequeteInvalideException("VALEUR_OBLIGATOIRE", "Indiquez la valeur atteinte, positive ou nulle.");
        }
        Map<UUID, ElementProgrammatiqueEntity> elements = elements();
        ElementProgrammatiqueEntity element = Optional.ofNullable(input.elementId()).map(elements::get)
                .orElseThrow(() -> new RessourceIntrouvableException("Cet élément n'existe pas."));
        if (element.getIndicateurs().stream().noneMatch(i -> i.getLibelle().equals(input.indicateur()))) {
            throw new RessourceIntrouvableException("L'élément " + element.getCode() + " ne porte pas cet indicateur.");
        }
        if (!peutSaisir(element.getId(), elements)) {
            throw new AccesRefuseException("Seul le responsable du programme ou de l'activité renseigne cet indicateur.");
        }
        if (!saisieOuverte(exercice, input.trimestre())) {
            throw new ConflitMetierException("TRIMESTRE_A_VENIR", "Le "
                    + Periodes.trimestre(input.annee(), input.trimestre()) + " n'a pas commencé.");
        }
        if (remis(exercice.getId(), input.trimestre())) {
            throw new ConflitMetierException("RAPPORT_REMIS", "Le rapport du "
                    + Periodes.trimestre(input.annee(), input.trimestre()) + " est remis : ses valeurs ne changent plus.");
        }

        ValeurIndicateurEntity valeur = valeurRepository.findByElementIdAndIndicateurAndExerciceIdAndTrimestre(
                        element.getId(), input.indicateur(), exercice.getId(), input.trimestre())
                .orElseGet(() -> ValeurIndicateurEntity.builder().id(UUID.randomUUID()).elementId(element.getId())
                        .indicateur(input.indicateur()).exerciceId(exercice.getId()).trimestre(input.trimestre()).build());
        valeur.setValeur(input.valeur());
        valeur.setCommentaire(input.commentaire() == null || input.commentaire().isBlank() ? null
                : texte(input.commentaire(), 1000, "COMMENTAIRE_TROP_LONG", "Raccourcissez le commentaire."));
        valeur.setSaisiePar(utilsService.getCurrentUserData().userId());
        valeur.setSaisieLe(horloge.instant());
        valeurRepository.saveAndFlush(valeur);
        return lire(exercice.getId(), input.trimestre(), elements, id -> true).stream()
                .filter(i -> i.elementId().equals(element.getId()) && i.indicateur().equals(input.indicateur()))
                .findFirst().orElseThrow();
    }

    /** Responsable de l'élément ou d'un élément au-dessus, ou service du budget. */
    private boolean peutSaisir(UUID elementId, Map<UUID, ElementProgrammatiqueEntity> elements) {
        UUID moi = utilsService.getCurrentUserIdOrNull();
        for (UUID id = elementId; id != null; id = elements.get(id).getParentId()) {
            if (moi != null && moi.equals(elements.get(id).getResponsableId())) {
                return true;
            }
        }
        return perimetre.courant().toutes() && utilsService.detientUnePermission(Permissions.ETABLIR_BUDGET_RAPPORT);
    }

    private boolean saisieOuverte(ExerciceBudgetaireEntity exercice, int trimestre) {
        return !LocalDate.now(horloge).isBefore(LocalDate.of(exercice.getAnnee(), trimestre * 3 - 2, 1));
    }

    private boolean remis(UUID exerciceId, int trimestre) {
        return rapportRepository.trouver(TypeRapport.TRIMESTRIEL, exerciceId, trimestre, null)
                .filter(r -> r.getEtat() == EtatRapport.REMIS).isPresent();
    }

    private Map<UUID, ElementProgrammatiqueEntity> elements() {
        return elementRepository.findAll().stream()
                .collect(Collectors.toMap(ElementProgrammatiqueEntity::getId, Function.identity()));
    }

    private ExerciceBudgetaireEntity exercice(Integer annee, Integer trimestre) {
        if (annee == null || trimestre == null || trimestre < 1 || trimestre > 4) {
            throw new RequeteInvalideException("TRIMESTRE_OBLIGATOIRE", "Indiquez l'année et le trimestre, de 1 à 4.");
        }
        return exerciceRepository.findByAnnee(annee)
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice " + annee + " n'existe pas."));
    }
}
