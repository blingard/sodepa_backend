package com.sodepa.erp.budgetaire.paie.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.CircuitSignatureEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EtablissementEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.SignatureEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PieceEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.paie.application.inputs.EngagerPaieInput;
import com.sodepa.erp.budgetaire.paie.application.inputs.MoisPaieInput;
import com.sodepa.erp.budgetaire.paie.application.outputs.LignePaieOutput;
import com.sodepa.erp.budgetaire.paie.application.outputs.PaieMoisOutput;
import com.sodepa.erp.budgetaire.paie.application.outputs.ResultatPaieOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/**
 * Engagement de la paie du mois (US-BUD-221, F-BUD-031) : un bon de
 * régularisation par structure et par nature, signé par le DG avec les titres
 * de paiement.
 *
 * <p>
 * La paie ne se bloque pas : une ligne insuffisante est dépassée, et le Service
 * du Budget et la DAF sont prévenus de la réallocation à prévoir (H-20).
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaieBudgetaireAdapter {

    private static final String BENEFICIAIRE = "Personnel et organismes sociaux";

    private final EngagementRepository engagementRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final EtablissementEngagement etablissement;
    private final CircuitSignatureEngagement circuit;
    private final SignatureEngagementAdapter signatures;
    private final LignesDepense lignes;
    private final DestinatairesBudget destinataires;
    private final PerimetreBudgetaire perimetre;
    private final CircuitReferentielBudgetaire referentiel;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;

    /** Engage la paie du mois ; sans effet si elle l'est déjà. */
    @Transactional
    public ResultatPaieOutput engager(EngagerPaieInput input) {
        utilsService.hasPermission(Permissions.ENGAGER_BUDGET_PAIE);

        String periode = periode(input.annee(), input.mois());
        ExerciceBudgetaireEntity exercice = exercice(input.annee());
        exerciceRepository.verrouiller(exercice.getId());
        List<EngagementEntity> deja = bonsDuMois(exercice, periode);
        if (!deja.isEmpty()) {
            return new ResultatPaieOutput(true, mois(periode, deja));
        }
        if (input.document() == null || input.document().isEmpty()) {
            throw new RequeteInvalideException("PIECE_OBLIGATOIRE", "Joignez les états de paie signés par le DG.");
        }

        String libelle = libelle(periode);
        List<EngagementEntity> bons = new ArrayList<>();
        PieceEngagementEntity etats = null;
        for (Groupe groupe : parStructureEtNature(input.lignes(), exercice)) {
            EngagementEntity be = etablissement.etablir(EtablissementEngagement.Nouveau.builder().type(TypeDepense.PAIE)
                    .reference(input.reference())
                    .objet("Paie de " + libelle + " — " + groupe.nature() + " — " + groupe.structure())
                    .beneficiaire(BENEFICIAIRE).imputations(groupe.imputations()).periode(periode).build());
            // Les états sont archivés une fois, et joints à tous les bons du mois.
            etats = etats == null ? etablissement.joindre(be, TypePiece.ETAT_PAIE, input.document())
                    : etablissement.joindre(be, TypePiece.ETAT_PAIE, etats.getDocumentId(), etats.getNom());
            circuit.transmettre(be);
            bons.add(be);
        }
        long total = bons.stream().mapToLong(EngagementEntity::getMontant).sum();
        prevenir(destinataires.postes(DestinatairesBudget.POSTE_DG), "Paie à signer", "Paie de " + libelle + " : "
                + bons.size() + " bon(s) d'engagement, " + fcfa(total) + ".");
        signalerLesDepassements(input.lignes());
        log.info("Paie {} engagée : {} bon(s), {} FCFA.", periode, bons.size(), total);
        return new ResultatPaieOutput(false, mois(periode, bons));
    }

    /** Signe d'un geste tous les bons du mois : le DG signe la paie, pas ses cinquante lignes. */
    @Transactional
    public PaieMoisOutput signer(MoisPaieInput input) {
        utilsService.hasPermission(Permissions.TRAITER_BUDGET_ENGAGEMENT);

        String periode = periode(input.annee(), input.mois());
        ExerciceBudgetaireEntity exercice = exercice(input.annee());
        List<UUID> aSigner = bonsDuMois(exercice, periode).stream()
                .filter(b -> b.getEtat() == EtatEngagement.EN_SIGNATURE).map(EngagementEntity::getId).toList();
        if (aSigner.isEmpty()) {
            throw new ConflitMetierException("PAIE_SANS_BON_A_SIGNER",
                    "Aucun bon de la paie de " + libelle(periode) + " n'attend de signature.");
        }
        aSigner.forEach(signatures::signer);

        List<EngagementEntity> bons = bonsDuMois(exercice, periode);
        long total = bons.stream().filter(b -> aSigner.contains(b.getId())).mapToLong(EngagementEntity::getMontant).sum();
        Set<UUID> suite = new HashSet<>(destinataires.postes(DestinatairesBudget.POSTE_CHEF_COMPTABLE,
                DestinatairesBudget.POSTE_CHEF_FINANCIER));
        bons.forEach(b -> suite.addAll(DestinatairesBudget.compte(b.getEtabliPar())));
        prevenir(suite, "Paie à payer", "La paie de " + libelle(periode) + " est signée : " + aSigner.size()
                + " bon(s), " + fcfa(total) + " à payer.");
        return mois(periode, bons);
    }

    /** Mois engagés de l'exercice, le dernier d'abord ; la répartition d'un mois sert de modèle au suivant. */
    @Transactional(readOnly = true)
    public List<PaieMoisOutput> lister(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        Perimetre portee = perimetre.courant();
        Map<String, List<EngagementEntity>> parMois = engagementRepository.findByExerciceIdAndTypeDepenseAndEtatNot(
                        exercice(annee).getId(), TypeDepense.PAIE, EtatEngagement.ANNULE).stream()
                .filter(b -> portee.couvre(b.getStructureId()))
                .collect(Collectors.groupingBy(EngagementEntity::getPeriode,
                        () -> new TreeMap<>(Comparator.reverseOrder()), Collectors.toList()));
        return parMois.entrySet().stream().map(e -> mois(e.getKey(), e.getValue())).toList();
    }

    // ─── Répartition ────────────────────────────────────────────────────────

    private record Groupe(String structure, String nature, List<ImputationLigne> imputations) {
    }

    private record Cle(UUID structure, UUID nature) {
    }

    private List<Groupe> parStructureEtNature(List<ImputationLigne> parts, ExerciceBudgetaireEntity exercice) {
        if (parts == null || parts.isEmpty()) {
            throw new RequeteInvalideException("IMPUTATION_OBLIGATOIRE", "Répartissez la paie sur les lignes du budget.");
        }
        Map<UUID, LigneBudgetaireEntity> connues = ligneRepository.findAllById(parts.stream()
                        .map(ImputationLigne::ligneId).toList()).stream()
                .collect(Collectors.toMap(LigneBudgetaireEntity::getId, Function.identity()));
        Map<Cle, List<ImputationLigne>> groupes = new LinkedHashMap<>();
        for (ImputationLigne part : parts) {
            LigneBudgetaireEntity ligne = connues.get(part.ligneId());
            if (ligne == null || !ligne.getExerciceId().equals(exercice.getId())) {
                throw new RequeteInvalideException("LIGNE_INTROUVABLE",
                        "Une des lignes choisies n'est pas au budget " + exercice.getAnnee() + ".");
            }
            groupes.computeIfAbsent(new Cle(ligne.getStructureId(), ligne.getNatureId()), k -> new ArrayList<>()).add(part);
        }
        Map<UUID, String> structures = lignes.structures(groupes.keySet().stream().map(Cle::structure)
                .collect(Collectors.toSet()));
        return groupes.entrySet().stream().map(g -> new Groupe(structures.get(g.getKey().structure()),
                lignes.decrire(List.of(g.getValue().getFirst().ligneId())).de(g.getValue()).getFirst().nature(),
                g.getValue())).toList();
    }

    private void signalerLesDepassements(List<ImputationLigne> parts) {
        List<UUID> ids = parts.stream().map(ImputationLigne::ligneId).toList();
        Map<UUID, String> noms = lignes.nommer(ids);
        List<String> depassees = lignes.decrire(ids).de(parts).stream().filter(i -> i.disponible() < 0)
                .map(i -> "Ligne " + noms.get(i.ligneId()) + " dépassée de " + fcfa(-i.disponible())
                        + ", réallocation à prévoir").toList();
        for (String depassee : depassees) {
            prevenir(destinataires.postes(DestinatairesBudget.POSTE_CHEF_BUDGET, DestinatairesBudget.POSTE_DAF),
                    "Ligne dépassée par la paie", depassee + ".");
        }
    }

    // ─── Lecture ────────────────────────────────────────────────────────────

    private List<EngagementEntity> bonsDuMois(ExerciceBudgetaireEntity exercice, String periode) {
        return engagementRepository.findByExerciceIdAndTypeDepenseAndPeriodeAndEtatNot(exercice.getId(),
                TypeDepense.PAIE, periode, EtatEngagement.ANNULE);
    }

    private ExerciceBudgetaireEntity exercice(int annee) {
        return exerciceRepository.findByAnnee(annee).orElseThrow(() -> new RessourceIntrouvableException(
                "Le budget " + annee + " n'existe pas."));
    }

    private PaieMoisOutput mois(String periode, List<EngagementEntity> bons) {
        Map<UUID, String> structures = lignes.structures(bons.stream().map(EngagementEntity::getStructureId)
                .collect(Collectors.toSet()));
        LignesDepense.Descriptions descriptions = lignes.decrire(bons.stream()
                .flatMap(b -> b.getImputations().stream()).map(ImputationLigne::ligneId).toList());
        List<LignePaieOutput> detail = bons.stream().sorted(Comparator.comparing(EngagementEntity::getNumero))
                .flatMap(b -> descriptions.de(b.getImputations()).stream().map(i -> new LignePaieOutput(i.ligneId(),
                        i.reference(), structures.get(b.getStructureId()), i.nature(), i.montant(), i.disponible(),
                        b.getId(), b.getNumero(), b.getEtat(), b.getEtat().libelle()))).toList();
        EngagementEntity premier = bons.getFirst();
        int aSigner = (int) bons.stream().filter(b -> b.getEtat() == EtatEngagement.EN_SIGNATURE).count();
        return new PaieMoisOutput(periode, YearMonth.parse(periode).getMonthValue(), libelle(periode),
                premier.getReferencePiece(), bons.stream().mapToLong(EngagementEntity::getMontant).sum(), bons.size(),
                aSigner, aSigner > 0 && !utilsService.getCurrentUserData().userId().equals(premier.getEtabliPar())
                        && utilsService.detientUnePermission(Permissions.SIGNER_BUDGET_ENGAGEMENT_DG),
                referentiel.noms(Stream.of(premier.getEtabliPar())).de(premier.getEtabliPar()), premier.getEtabliLe(),
                detail);
    }

    private static String periode(int annee, int mois) {
        if (mois < 1 || mois > 12) {
            throw new RequeteInvalideException("MOIS_INVALIDE", "Le mois va de 1 à 12.");
        }
        return YearMonth.of(annee, mois).toString();
    }

    private static String libelle(String periode) {
        return YearMonth.parse(periode).format(DateTimeFormatter.ofPattern("MMMM uuuu", Locale.FRENCH));
    }

    private void prevenir(Set<UUID> comptes, String titre, String message) {
        if (!comptes.isEmpty()) {
            evenements.publishEvent(new MessageBudget(comptes, titre, message));
        }
    }
}
