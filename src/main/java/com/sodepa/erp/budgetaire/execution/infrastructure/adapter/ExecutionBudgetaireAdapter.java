package com.sodepa.erp.budgetaire.execution.infrastructure.adapter;

import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.CorrectionInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.DesengagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiberationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.LigneApresOperation;
import com.sodepa.erp.budgetaire.execution.application.outputs.RefusOperation;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.MouvementBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.OperationBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.MouvementBudgetaireRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.OperationBudgetaireRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository.CompteursLigne;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Journal des mouvements et disponible des lignes (US-BUD-113, F-BUD-029).
 *
 * <p>
 * Toutes les opérations suivent le même chemin :
 * </p>
 * <ol>
 *   <li>contrôle de la demande (une erreur de l'appelant lève un 400) ;</li>
 *   <li>clé déjà connue : le résultat initial est rendu, rien n'est écrit ;</li>
 *   <li>verrou des situations des lignes touchées, dans l'ordre de leur
 *       identifiant, puis nouveau contrôle de la clé : une opération identique
 *       a pu passer pendant l'attente ;</li>
 *   <li>plan des mouvements, appliqué aux compteurs en mémoire ;</li>
 *   <li>refus si une ligne finit sous zéro alors que l'opération lui retire du
 *       disponible ; sinon écriture de l'opération, des mouvements (avec le
 *       disponible après chacun) et des compteurs.</li>
 * </ol>
 *
 * <p>
 * Une ligne déjà en dépassement (paie, RG-BUD-027) accepte donc encore une
 * libération ou un désengagement, qui lui rendent du disponible.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ExecutionBudgetaireAdapter implements ExecutionBudgetaire {

    /** Même plafond que le crédit d'une ligne : au-delà, c'est une erreur de saisie. */
    private static final long MONTANT_MAX = LigneBudgetaireAdapter.CREDIT_MAX;

    private static final Set<TypeMouvement> RESERVATION = EnumSet.of(TypeMouvement.MISE_DE_COTE,
            TypeMouvement.LIBERATION);
    private static final Set<TypeMouvement> ENGAGEMENTS = EnumSet.of(TypeMouvement.ENGAGEMENT,
            TypeMouvement.DESENGAGEMENT);

    private final OperationBudgetaireRepository operationRepository;
    private final MouvementBudgetaireRepository mouvementRepository;
    private final SituationLigneRepository situationRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final LigneBudgetaireAdapter lignes;
    private final UtilsService utilsService;
    private final EntityManager entityManager;
    private final Clock horloge;

    /** Ce que demande l'appelant, quel que soit le type d'opération. */
    private record Demande(TypeOperation type, String cle, PieceOrigine piece, LocalDate date, String cleOrigine,
                           String motif, List<Imputation> imputations) {
    }

    /** Mouvement à écrire. */
    private record Prevu(UUID ligneId, TypeMouvement type, long montant, UUID origineId) {
    }

    // ─── Contrat ────────────────────────────────────────────────────────────

    /**
     * Rejoint la transaction de l'appelant : la décision exécutoire passe
     * l'exercice à l'état exécutoire puis ouvre ses lignes, d'un seul tenant.
     */
    @Override
    @Transactional
    public ResultatOperation ouvrir(OperationInput o) {
        return executer(new Demande(TypeOperation.OUVERTURE, o.cle(), o.piece(), o.dateOperation(), null, null,
                liste(o.imputations())));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation mettreDeCote(OperationInput o) {
        return executer(new Demande(TypeOperation.MISE_DE_COTE, o.cle(), o.piece(), o.dateOperation(), null, null,
                liste(o.imputations())));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation liberer(LiberationInput o) {
        return executer(new Demande(TypeOperation.LIBERATION, o.cle(), o.piece(), o.dateOperation(), o.cleVisa(),
                null, List.of()));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation engager(EngagementInput o) {
        return executer(new Demande(TypeOperation.ENGAGEMENT, o.cle(), o.piece(), o.dateOperation(),
                facultatif(o.cleVisa()), null, liste(o.imputations())));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation desengager(DesengagementInput o) {
        return executer(new Demande(TypeOperation.DESENGAGEMENT, o.cle(), o.piece(), o.dateOperation(),
                o.cleEngagement(), null, liste(o.imputations())));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation corriger(CorrectionInput o) {
        return executer(new Demande(TypeOperation.CORRECTION, o.cle(), o.piece(), o.dateOperation(),
                o.cleOperationCorrigee(), facultatif(o.motif()), List.of()));
    }

    @Override
    @Transactional(readOnly = true)
    public SituationLigne situation(UUID ligneId) {
        LigneBudgetaireEntity ligne = ligneRepository.findById(ligneId).orElseThrow(
                () -> new RessourceIntrouvableException("Aucune ligne budgétaire ne porte cet identifiant."));
        return situationRepository.findById(ligneId)
                .map(s -> s.versSituation(ligne.getCreditInitial()))
                .orElseGet(() -> SituationLigne.sansMouvement(ligne.getCreditInitial()));
    }

    // ─── Chemin commun ──────────────────────────────────────────────────────

    private ResultatOperation executer(Demande d) {
        valider(d);
        String empreinte = empreinte(d);
        String auteur = utilsService.getCurrentUserData().userId();

        Optional<OperationBudgetaireEntity> deja = operationRepository.findByCleIdempotence(d.cle());
        if (deja.isPresent()) {
            return rejeu(deja.get(), d, empreinte);
        }

        OperationBudgetaireEntity origine = origine(d);
        List<MouvementBudgetaireEntity> mouvementsOrigine = origine == null ? List.of()
                : mouvementRepository.findByOperationIdOrderByRang(origine.getId());
        Set<UUID> ids = new TreeSet<>();
        d.imputations().forEach(i -> ids.add(i.ligneId()));
        if (d.type() != TypeOperation.DESENGAGEMENT) {
            mouvementsOrigine.forEach(m -> ids.add(m.getLigneId()));
        }
        UUID exerciceId = exerciceDesLignes(ids);

        Map<UUID, Compteurs> avant = verrouiller(ids);
        deja = operationRepository.findByCleIdempotence(d.cle());
        if (deja.isPresent()) {
            return rejeu(deja.get(), d, empreinte);
        }

        ExerciceBudgetaireEntity exercice = exerciceRepository.findById(exerciceId)
                .orElseThrow(() -> new IllegalStateException("Exercice " + exerciceId + " introuvable"));
        try {
            exigerExecutoire(exercice);
            UUID operationId = UUID.randomUUID();
            List<Prevu> prevus = planifier(d, operationId, origine, mouvementsOrigine);
            Map<UUID, Compteurs> apres = new LinkedHashMap<>();
            avant.forEach((id, c) -> apres.put(id, c.copie()));
            List<Long> disponiblesApres = new ArrayList<>();
            for (Prevu p : prevus) {
                Compteurs c = apres.get(p.ligneId());
                c.appliquer(p.type(), p.montant());
                disponiblesApres.add(c.disponible());
            }
            controler(d, avant, apres);

            ecrire(d, operationId, exercice, origine, empreinte, auteur, prevus, disponiblesApres, avant, apres);
            log.info("Budget : {} {} enregistrée (opération {}, {} mouvement(s)).", d.type(),
                    d.piece().reference(), operationId, prevus.size());
            return ResultatOperation.acceptee(operationId, lignesApres(apres));
        } catch (Refus r) {
            log.info("Budget : {} {} refusée — {} : {}", d.type(), d.piece().reference(), r.refus.code(),
                    r.refus.message());
            return ResultatOperation.refusee(r.refus);
        }
    }

    /** Lignes existantes, d'un seul exercice. */
    private UUID exerciceDesLignes(Set<UUID> ids) {
        Map<UUID, LigneBudgetaireEntity> trouvees = ligneRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(LigneBudgetaireEntity::getId, Function.identity()));
        for (UUID id : ids) {
            if (!trouvees.containsKey(id)) {
                throw new RequeteInvalideException("LIGNE_INTROUVABLE",
                        "Aucune ligne budgétaire ne porte l'identifiant " + id + ".");
            }
        }
        Set<UUID> exercices = trouvees.values().stream().map(LigneBudgetaireEntity::getExerciceId)
                .collect(Collectors.toSet());
        if (exercices.size() > 1) {
            throw new RequeteInvalideException("LIGNES_D_EXERCICES_DIFFERENTS",
                    "Une opération porte sur les lignes d'un seul exercice.");
        }
        return exercices.iterator().next();
    }

    /**
     * Crée les situations absentes puis les verrouille. Les créations suivent
     * un ordre fixe, comme le verrou : deux opérations sur les mêmes lignes
     * nouvelles ne s'attendent pas l'une l'autre.
     */
    private Map<UUID, Compteurs> verrouiller(Set<UUID> ids) {
        ids.forEach(situationRepository::creerSiAbsente);
        Map<UUID, Compteurs> compteurs = new LinkedHashMap<>();
        situationRepository.verrouiller(ids).forEach(c -> compteurs.put(c.getLigneId(), Compteurs.de(c)));
        if (compteurs.size() != ids.size()) {
            throw new IllegalStateException("Situations non verrouillées : " + ids + " → " + compteurs.keySet());
        }
        return compteurs;
    }

    /** Seul un exercice exécutoire accepte des opérations (RG-BUD-038 ; régime transitoire : US-BUD-223). */
    private static void exigerExecutoire(ExerciceBudgetaireEntity exercice) {
        switch (exercice.getEtat()) {
            case EXECUTOIRE -> {
            }
            case CLOS -> throw new Refus(RefusOperation.simple("EXERCICE_CLOS",
                    "L'exercice " + exercice.getAnnee() + " est clos : il n'accepte plus d'opération."));
            default -> throw new Refus(RefusOperation.simple("BUDGET_NON_EXECUTOIRE",
                    "Le budget " + exercice.getAnnee() + " n'est pas encore exécutoire."));
        }
    }

    // ─── Plan des mouvements ────────────────────────────────────────────────

    private List<Prevu> planifier(Demande d, UUID operationId, OperationBudgetaireEntity origine,
                                  List<MouvementBudgetaireEntity> mouvementsOrigine) {
        return switch (d.type()) {
            case OUVERTURE -> d.imputations().stream()
                    .map(i -> new Prevu(i.ligneId(), TypeMouvement.OUVERTURE, i.montant(), null)).toList();
            case MISE_DE_COTE -> d.imputations().stream()
                    .map(i -> new Prevu(i.ligneId(), TypeMouvement.MISE_DE_COTE, i.montant(), operationId)).toList();
            case LIBERATION -> liberationDuVisa(origine, d.cleOrigine());
            case ENGAGEMENT -> {
                List<Prevu> prevus = new ArrayList<>();
                if (origine != null) {
                    prevus.addAll(liberationDuVisa(origine, d.cleOrigine()));
                }
                d.imputations().forEach(i ->
                        prevus.add(new Prevu(i.ligneId(), TypeMouvement.ENGAGEMENT, i.montant(), operationId)));
                yield prevus;
            }
            case DESENGAGEMENT -> desengagement(d, origine);
            case CORRECTION -> correction(d, origine, mouvementsOrigine);
        };
    }

    /** Tout le reliquat d'un visa, ligne par ligne (RG-BUD-023). */
    private List<Prevu> liberationDuVisa(OperationBudgetaireEntity visa, String cleVisa) {
        List<Prevu> prevus = soldes(visa.getId(), RESERVATION).entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .map(e -> new Prevu(e.getKey(), TypeMouvement.LIBERATION, -e.getValue(), visa.getId()))
                .toList();
        if (prevus.isEmpty()) {
            throw new Refus(RefusOperation.simple("VISA_SOLDE", "Le visa " + cleVisa
                    + " n'a plus rien de mis de côté : il a déjà été consommé par un engagement, ou libéré."));
        }
        return prevus;
    }

    private List<Prevu> desengagement(Demande d, OperationBudgetaireEntity engagement) {
        Map<UUID, Long> engage = soldes(engagement.getId(), ENGAGEMENTS);
        List<Prevu> prevus = new ArrayList<>();
        for (Imputation i : d.imputations()) {
            long restant = engage.getOrDefault(i.ligneId(), 0L);
            if (i.montant() > restant) {
                throw new Refus(new RefusOperation("DESENGAGEMENT_EXCESSIF", "L'engagement " + d.cleOrigine()
                        + " ne porte plus que " + fcfa(restant) + " sur la ligne " + lignes.libelle(i.ligneId())
                        + " : on ne désengage pas " + fcfa(i.montant()) + ".", i.ligneId(), null, i.montant()));
            }
            prevus.add(new Prevu(i.ligneId(), TypeMouvement.DESENGAGEMENT, -i.montant(), engagement.getId()));
        }
        return prevus;
    }

    /**
     * Les mouvements inverses de l'opération corrigée. Refusée si un visa ou
     * un engagement qu'elle a créé a déjà été consommé, libéré ou désengagé :
     * son solde deviendrait négatif. Il faut alors corriger d'abord ce qui l'a
     * suivi.
     */
    private List<Prevu> correction(Demande d, OperationBudgetaireEntity corrigee,
                                   List<MouvementBudgetaireEntity> mouvements) {
        if (operationRepository.existsByTypeAndOperationOrigineId(TypeOperation.CORRECTION, corrigee.getId())) {
            throw new Refus(RefusOperation.simple("OPERATION_DEJA_CORRIGEE",
                    "L'opération " + d.cleOrigine() + " a déjà été corrigée."));
        }
        List<Prevu> prevus = mouvements.stream()
                .map(m -> new Prevu(m.getLigneId(), m.getType(), -m.getMontant(), m.getOperationOrigineId()))
                .toList();
        Set<UUID> origines = prevus.stream().map(Prevu::origineId).filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        for (UUID origineId : origines) {
            for (Set<TypeMouvement> types : List.of(RESERVATION, ENGAGEMENTS)) {
                Map<UUID, Long> solde = new TreeMap<>(soldes(origineId, types));
                prevus.stream().filter(p -> origineId.equals(p.origineId()) && types.contains(p.type()))
                        .forEach(p -> solde.merge(p.ligneId(), p.montant(), Long::sum));
                if (solde.values().stream().anyMatch(s -> s < 0)) {
                    throw new Refus(RefusOperation.simple("CORRECTION_IMPOSSIBLE", "L'opération " + d.cleOrigine()
                            + " a déjà été suivie d'une consommation, d'une libération ou d'un désengagement : "
                            + "corrigez d'abord l'opération qui l'a suivie."));
                }
            }
        }
        return prevus;
    }

    private Map<UUID, Long> soldes(UUID origineId, Set<TypeMouvement> types) {
        Map<UUID, Long> soldes = new TreeMap<>();
        mouvementRepository.soldes(origineId, types).forEach(s -> soldes.put(s.getLigneId(), s.getSolde()));
        return soldes;
    }

    /**
     * Une ligne qui perd du disponible ne finit pas sous zéro (RNF-01). Aucun
     * compteur ne devient négatif : la base le refuserait de toute façon.
     */
    private void controler(Demande d, Map<UUID, Compteurs> avant, Map<UUID, Compteurs> apres) {
        for (Map.Entry<UUID, Compteurs> e : avant.entrySet()) {
            Compteurs a = e.getValue();
            Compteurs b = apres.get(e.getKey());
            if (b.disponible() < a.disponible() && b.disponible() < 0) {
                long demande = a.disponible() - b.disponible();
                throw new Refus(new RefusOperation("CREDIT_INSUFFISANT", "Crédit insuffisant sur la ligne "
                        + lignes.libelle(e.getKey()) + " : disponible " + fcfa(a.disponible())
                        + ", l'opération en demande " + fcfa(demande) + ".", e.getKey(), a.disponible(), demande));
            }
            if (b.unNegatif()) {
                throw new IllegalStateException(d.type() + " " + d.cle() + " rendrait négatif un compteur de la ligne "
                        + e.getKey());
            }
        }
    }

    // ─── Écriture ───────────────────────────────────────────────────────────

    private void ecrire(Demande d, UUID operationId, ExerciceBudgetaireEntity exercice,
                        OperationBudgetaireEntity origine, String empreinte, String auteur, List<Prevu> prevus,
                        List<Long> disponiblesApres, Map<UUID, Compteurs> avant, Map<UUID, Compteurs> apres) {
        try {
            entityManager.persist(OperationBudgetaireEntity.builder()
                    .id(operationId)
                    .cleIdempotence(d.cle())
                    .type(d.type())
                    .exerciceId(exercice.getId())
                    .moduleOrigine(d.piece().module().strip())
                    .typePiece(d.piece().type().strip())
                    .referencePiece(d.piece().reference().strip())
                    .operationOrigineId(origine == null ? null : origine.getId())
                    .motif(d.motif())
                    .dateOperation(d.date() == null ? LocalDate.now(horloge) : d.date())
                    .empreinte(empreinte)
                    .auteur(auteur)
                    .enregistreLe(horloge.instant())
                    .build());
            for (int rang = 0; rang < prevus.size(); rang++) {
                Prevu p = prevus.get(rang);
                entityManager.persist(MouvementBudgetaireEntity.builder()
                        .id(UUID.randomUUID())
                        .operationId(operationId)
                        .rang(rang)
                        .ligneId(p.ligneId())
                        .type(p.type())
                        .montant(p.montant())
                        .operationOrigineId(p.origineId())
                        .disponibleApres(disponiblesApres.get(rang))
                        .build());
            }
            entityManager.flush();
            apres.forEach((id, c) -> {
                if (!c.equals(avant.get(id))) {
                    situationRepository.enregistrer(id, c.creditOuvert, c.misDeCote, c.engage, c.liquide, c.paye,
                            c.realise);
                }
            });
        } catch (PersistenceException | DataIntegrityViolationException e) {
            // La même clé, pour d'autres lignes, enregistrée par une transaction concurrente.
            throw new ConflitMetierException("OPERATION_CONCURRENTE", "Une opération de clé " + d.cle()
                    + " vient d'être enregistrée par un autre appel : rejouez-la pour obtenir son résultat.");
        }
    }

    private static List<LigneApresOperation> lignesApres(Map<UUID, Compteurs> apres) {
        return new TreeMap<>(apres).entrySet().stream()
                .map(e -> new LigneApresOperation(e.getKey(), e.getValue().disponible())).toList();
    }

    // ─── Idempotence ────────────────────────────────────────────────────────

    /**
     * La même clé pour la même opération rend le résultat initial : le
     * disponible de chaque ligne juste après elle. Pour une autre opération,
     * c'est une erreur de l'appelant.
     */
    private ResultatOperation rejeu(OperationBudgetaireEntity operation, Demande d, String empreinte) {
        if (!operation.getEmpreinte().equals(empreinte)) {
            throw new ConflitMetierException("CLE_DEJA_UTILISEE", "La clé " + d.cle()
                    + " a déjà servi à une autre opération (" + operation.getType() + " "
                    + operation.getReferencePiece() + ").");
        }
        Map<UUID, Long> disponibles = new TreeMap<>();
        mouvementRepository.findByOperationIdOrderByRang(operation.getId())
                .forEach(m -> disponibles.put(m.getLigneId(), m.getDisponibleApres()));
        log.info("Budget : {} {} rejouée (opération {}), rien n'est écrit.", d.type(), d.piece().reference(),
                operation.getId());
        return ResultatOperation.rejouee(operation.getId(), disponibles.entrySet().stream()
                .map(e -> new LigneApresOperation(e.getKey(), e.getValue())).toList());
    }

    /** Résumé du contenu de la demande : ce qui la distingue d'une autre sous la même clé. */
    private static String empreinte(Demande d) {
        StringBuilder contenu = new StringBuilder()
                .append(d.type()).append('|')
                .append(d.piece().module().strip()).append('|')
                .append(d.piece().type().strip()).append('|')
                .append(d.piece().reference().strip()).append('|')
                .append(d.date()).append('|')
                .append(d.cleOrigine()).append('|')
                .append(d.motif()).append('|');
        d.imputations().stream().sorted(Comparator.comparing(Imputation::ligneId))
                .forEach(i -> contenu.append(i.ligneId()).append('=').append(i.montant()).append(';'));
        try {
            byte[] hache = MessageDigest.getInstance("SHA-256").digest(contenu.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hache);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    // ─── Contrôle de la demande ─────────────────────────────────────────────

    /** Erreurs de l'appelant : elles ne dépendent pas de l'état du budget. */
    private static void valider(Demande d) {
        texte(d.cle(), 150, "CLE_OBLIGATOIRE", "La clé d'idempotence de l'opération est obligatoire.");
        PieceOrigine piece = d.piece();
        if (piece == null) {
            throw new RequeteInvalideException("PIECE_OBLIGATOIRE", "La pièce d'origine de l'opération est obligatoire.");
        }
        texte(piece.module(), 50, "PIECE_OBLIGATOIRE", "Le module de la pièce d'origine est obligatoire.");
        texte(piece.type(), 50, "PIECE_OBLIGATOIRE", "Le type de la pièce d'origine est obligatoire.");
        texte(piece.reference(), 100, "PIECE_OBLIGATOIRE", "La référence de la pièce d'origine est obligatoire.");

        switch (d.type()) {
            case LIBERATION -> texte(d.cleOrigine(), 150, "VISA_OBLIGATOIRE", "Indiquez la clé du visa à libérer.");
            case DESENGAGEMENT -> texte(d.cleOrigine(), 150, "ENGAGEMENT_OBLIGATOIRE",
                    "Indiquez la clé de l'engagement à réduire.");
            case CORRECTION -> {
                texte(d.cleOrigine(), 150, "OPERATION_CORRIGEE_OBLIGATOIRE", "Indiquez la clé de l'opération à corriger.");
                texte(d.motif(), 500, "MOTIF_OBLIGATOIRE", "Le motif de la correction est obligatoire.");
            }
            default -> {
            }
        }

        boolean avecImputations = d.type() != TypeOperation.LIBERATION && d.type() != TypeOperation.CORRECTION;
        if (avecImputations && d.imputations().isEmpty()) {
            throw new RequeteInvalideException("IMPUTATION_OBLIGATOIRE", "L'opération doit porter sur au moins une ligne.");
        }
        Set<UUID> vues = new HashSet<>();
        for (Imputation i : d.imputations()) {
            if (i == null || i.ligneId() == null) {
                throw new RequeteInvalideException("LIGNE_OBLIGATOIRE", "Chaque imputation désigne une ligne budgétaire.");
            }
            if (i.montant() <= 0 || i.montant() > MONTANT_MAX) {
                throw new RequeteInvalideException("MONTANT_INVALIDE",
                        "Un montant est un nombre entier de FCFA, positif, inférieur à mille milliards.");
            }
            if (!vues.add(i.ligneId())) {
                throw new RequeteInvalideException("LIGNE_EN_DOUBLE",
                        "Une ligne n'apparaît qu'une fois dans une opération : cumulez ses montants.");
            }
        }
    }

    /** L'opération que la demande consomme, réduit ou corrige, du type attendu. */
    private OperationBudgetaireEntity origine(Demande d) {
        if (d.cleOrigine() == null) {
            return null;
        }
        OperationBudgetaireEntity origine = operationRepository.findByCleIdempotence(d.cleOrigine())
                .orElseThrow(() -> new RequeteInvalideException("OPERATION_ORIGINE_INTROUVABLE",
                        "Aucune opération budgétaire ne porte la clé " + d.cleOrigine() + "."));
        switch (d.type()) {
            case LIBERATION, ENGAGEMENT -> {
                if (origine.getType() != TypeOperation.MISE_DE_COTE) {
                    throw new RequeteInvalideException("VISA_ATTENDU",
                            "La clé " + d.cleOrigine() + " ne désigne pas un visa budgétaire.");
                }
            }
            case DESENGAGEMENT -> {
                if (origine.getType() != TypeOperation.ENGAGEMENT) {
                    throw new RequeteInvalideException("ENGAGEMENT_ATTENDU",
                            "La clé " + d.cleOrigine() + " ne désigne pas un engagement.");
                }
            }
            case CORRECTION -> {
                if (origine.getType() == TypeOperation.CORRECTION) {
                    throw new RequeteInvalideException("CORRECTION_NON_CORRIGEABLE",
                            "Une correction ne se corrige pas : passez une nouvelle opération.");
                }
            }
            default -> {
            }
        }
        return origine;
    }

    private static void texte(String valeur, int longueurMax, String code, String message) {
        if (valeur == null || valeur.isBlank()) {
            throw new RequeteInvalideException(code, message);
        }
        if (valeur.strip().length() > longueurMax) {
            throw new RequeteInvalideException(code, message + " (" + longueurMax + " caractères au plus)");
        }
    }

    private static List<Imputation> liste(List<Imputation> imputations) {
        return imputations == null ? List.of() : imputations;
    }

    private static String facultatif(String texte) {
        return texte == null || texte.isBlank() ? null : texte.strip();
    }

    /** « 1 000 000 FCFA ». */
    private static String fcfa(long montant) {
        return String.format(Locale.FRANCE, "%,d FCFA", montant);
    }

    // ─── Compteurs en mémoire ───────────────────────────────────────────────

    /** Compteurs d'une ligne pendant l'opération. */
    private static final class Compteurs {
        private long creditOuvert;
        private long misDeCote;
        private long engage;
        private long liquide;
        private long paye;
        private long realise;

        static Compteurs de(CompteursLigne c) {
            Compteurs compteurs = new Compteurs();
            compteurs.creditOuvert = c.getCreditOuvert();
            compteurs.misDeCote = c.getMisDeCote();
            compteurs.engage = c.getEngage();
            compteurs.liquide = c.getLiquide();
            compteurs.paye = c.getPaye();
            compteurs.realise = c.getRealise();
            return compteurs;
        }

        Compteurs copie() {
            Compteurs c = new Compteurs();
            c.creditOuvert = creditOuvert;
            c.misDeCote = misDeCote;
            c.engage = engage;
            c.liquide = liquide;
            c.paye = paye;
            c.realise = realise;
            return c;
        }

        void appliquer(TypeMouvement type, long montant) {
            switch (type.compteur()) {
                case CREDIT_OUVERT -> creditOuvert += montant;
                case MIS_DE_COTE -> misDeCote += montant;
                case ENGAGE -> engage += montant;
                case LIQUIDE -> liquide += montant;
                case PAYE -> paye += montant;
                case REALISE -> realise += montant;
            }
        }

        /** RG-BUD-024 : le liquidé et le payé sont inclus dans l'engagé. */
        long disponible() {
            return creditOuvert - misDeCote - engage;
        }

        boolean unNegatif() {
            return creditOuvert < 0 || misDeCote < 0 || engage < 0 || liquide < 0 || paye < 0 || realise < 0;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Compteurs c && c.creditOuvert == creditOuvert && c.misDeCote == misDeCote
                    && c.engage == engage && c.liquide == liquide && c.paye == paye && c.realise == realise;
        }

        @Override
        public int hashCode() {
            return Objects.hash(creditOuvert, misDeCote, engage, liquide, paye, realise);
        }
    }

    /** Refus métier : interrompt le plan, rendu comme résultat. */
    private static final class Refus extends RuntimeException {
        private final transient RefusOperation refus;

        Refus(RefusOperation refus) {
            super(refus.code(), null, false, false);
            this.refus = refus;
        }
    }
}
