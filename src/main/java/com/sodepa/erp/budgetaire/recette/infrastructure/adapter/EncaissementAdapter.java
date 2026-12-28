package com.sodepa.erp.budgetaire.recette.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.execution.application.inputs.CorrectionInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.LigneSuivie;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.recette.application.EncaissementsDeLaTresorerie;
import com.sodepa.erp.budgetaire.recette.application.inputs.AnnulerEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.ConstaterEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.ImputerEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.ListerEncaissementsInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EncaissementEntity;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import com.sodepa.erp.budgetaire.recette.infrastructure.repo.EncaissementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.motifRecherche;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Encaissements imputés sur les lignes de produits (US-BUD-401, F-BUD-017).
 *
 * <p>
 * Une recette n'est jamais bloquée (RG-BUD-026) : elle s'impute même au-delà
 * de la prévision, et sans ligne évidente elle attend dans la file « à
 * imputer ». Le mouvement porte la date de l'encaissement, y compris quand on
 * change de ligne après coup : le mois reste celui de la caisse.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EncaissementAdapter implements EncaissementsDeLaTresorerie {

    private static final LocalDate DEBUT_DES_TEMPS = LocalDate.of(2000, 1, 1);
    private static final LocalDate FIN_DES_TEMPS = LocalDate.of(2999, 12, 31);

    private final EncaissementRepository encaissementRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final NatureBudgetaireRepository natureRepository;
    private final LignesDepense lignes;
    private final MoteurExecution moteur;
    private final DestinatairesBudget destinataires;
    private final PerimetreBudgetaire perimetre;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    // ─── Enregistrement ─────────────────────────────────────────────────────

    /** Saisie à l'écran, dans le périmètre de l'utilisateur. */
    @Transactional
    public EncaissementOutput constater(ConstaterEncaissementInput input) {
        utilsService.hasPermission(Permissions.CONSTATER_BUDGET_ENCAISSEMENT);

        if (input.structureId() == null) {
            throw new RequeteInvalideException("STRUCTURE_OBLIGATOIRE", "Indiquez la structure qui a encaissé.");
        }
        perimetre.exigerAcces(input.structureId(), "Cet encaissement");
        return enregistrer(input);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public EncaissementOutput signaler(ConstaterEncaissementInput input) {
        return enregistrer(input);
    }

    private EncaissementOutput enregistrer(ConstaterEncaissementInput input) {
        String cle = texte(input.cle(), 150, "CLE_OBLIGATOIRE", "Indiquez la clé de l'encaissement.");
        String reference = texte(input.reference(), 100, "REFERENCE_OBLIGATOIRE",
                "Indiquez la quittance ou le bordereau.");
        if (input.montant() == null || input.montant() <= 0 || input.lieu() == null) {
            throw new RequeteInvalideException("ENCAISSEMENT_INCOMPLET",
                    "Indiquez le montant et le lieu de l'encaissement.");
        }
        LocalDate aujourdhui = LocalDate.now(horloge);
        LocalDate date = input.dateEncaissement() == null ? aujourdhui : input.dateEncaissement();
        if (date.isAfter(aujourdhui)) {
            throw new RequeteInvalideException("DATE_FUTURE", "Un encaissement se constate une fois fait.");
        }

        encaissementRepository.retenirCle(cle);
        Optional<EncaissementEntity> connu = encaissementRepository.findByCle(cle);
        if (connu.isPresent()) {
            EncaissementEntity e = connu.get();
            if (!e.getMontant().equals(input.montant()) || !e.getReference().equals(reference)) {
                throw new ConflitMetierException("CLE_D_ENCAISSEMENT_REUTILISEE",
                        "La clé " + cle + " désigne déjà un autre encaissement.");
            }
            return sortie(e);
        }

        EncaissementEntity e = EncaissementEntity.builder().id(UUID.randomUUID()).cle(cle).montant(input.montant())
                .dateEncaissement(date).lieu(input.lieu()).reference(reference).payeur(facultatif(input.payeur()))
                .structureId(structure(input)).natureId(nature(input))
                .uniteIndiquee(facultatif(input.unite())).natureIndiquee(facultatif(input.nature()))
                .etat(EtatEncaissement.A_IMPUTER).imputations(0).constatePar(moi()).constateLe(horloge.instant()).build();
        encaissementRepository.saveAndFlush(e);
        ligneOuMotif(e).ifPresentOrElse(ligne -> imputer(e, ligne), () -> {
            encaissementRepository.saveAndFlush(e);
            prevenir(e);
        });
        log.info("Encaissement {} : {} FCFA, {}.", reference, e.getMontant(), e.getEtat());
        return sortie(e);
    }

    /** La seule ligne de produits possible ; sinon l'encaissement garde le motif de son attente. */
    private Optional<UUID> ligneOuMotif(EncaissementEntity e) {
        int annee = e.getDateEncaissement().getYear();
        if (e.getStructureId() == null) {
            return attendre(e, "Unité non reconnue" + entreGuillemets(e.getUniteIndiquee()) + ".");
        }
        if (e.getNatureId() == null) {
            return attendre(e, "Nature non reconnue" + entreGuillemets(e.getNatureIndiquee()) + ".");
        }
        Optional<ExerciceBudgetaireEntity> exercice = exerciceRepository.findByAnnee(annee);
        if (exercice.isEmpty()) {
            return attendre(e, "Aucun budget n'existe pour " + annee + ".");
        }
        if (exercice.get().getEtat() == EtatExercice.CLOS) {
            return attendre(e, "L'exercice " + annee + " est clos : choisissez une ligne d'un exercice ouvert.");
        }
        List<UUID> possibles = encaissementRepository.lignesDeProduits(exercice.get().getId(), e.getStructureId(),
                e.getNatureId());
        if (possibles.isEmpty()) {
            return attendre(e, "Le budget " + annee + " n'a pas de ligne de produits pour cette nature dans cette structure.");
        }
        return possibles.size() == 1 ? Optional.of(possibles.getFirst())
                : attendre(e, "Plusieurs lignes de produits conviennent : choisissez la bonne.");
    }

    private static Optional<UUID> attendre(EncaissementEntity e, String motif) {
        e.setMotifAttente(motif);
        return Optional.empty();
    }

    private UUID structure(ConstaterEncaissementInput input) {
        if (input.structureId() != null) {
            if (!structureRepository.existsById(input.structureId())) {
                throw new RequeteInvalideException("STRUCTURE_INTROUVABLE", "Cette structure n'existe pas.");
            }
            return input.structureId();
        }
        return seul(input.unite() == null ? List.of() : encaissementRepository.structuresNommees(input.unite()));
    }

    private UUID nature(ConstaterEncaissementInput input) {
        if (input.natureId() != null) {
            if (natureRepository.findById(input.natureId()).filter(n -> n.getSens() == SensBudgetaire.RECETTE).isEmpty()) {
                throw new RequeteInvalideException("NATURE_PAS_DE_RECETTE", "Choisissez une nature de recette.");
            }
            return input.natureId();
        }
        return seul(input.nature() == null ? List.of() : encaissementRepository.naturesNommees(input.nature()));
    }

    private static UUID seul(List<String> trouves) {
        return trouves.size() == 1 ? UUID.fromString(trouves.getFirst()) : null;
    }

    // ─── Imputation ─────────────────────────────────────────────────────────

    /** Choisit la ligne d'un encaissement en attente, ou change celle d'un encaissement mal imputé. */
    @Transactional
    public EncaissementOutput imputer(ImputerEncaissementInput input) {
        utilsService.hasPermission(Permissions.IMPUTER_BUDGET_ENCAISSEMENT);

        EncaissementEntity e = aModifier(input.encaissementId());
        LigneBudgetaireEntity ligne = Optional.ofNullable(input.ligneId()).flatMap(ligneRepository::findById)
                .orElseThrow(() -> new RequeteInvalideException("LIGNE_INTROUVABLE", "Choisissez une ligne de produits."));
        perimetre.exigerAcces(ligne.getStructureId(), "Cette ligne budgétaire");
        exigerExercice(e, ligne);
        if (e.getEtat() == EtatEncaissement.IMPUTE) {
            if (e.getLigneId().equals(ligne.getId())) {
                throw new ConflitMetierException("DEJA_IMPUTE", "L'encaissement est déjà imputé sur cette ligne.");
            }
            retirer(e, "Changement de ligne");
        }
        imputer(e, ligne.getId());
        return sortie(e);
    }

    /**
     * Une recette appartient à l'exercice de sa caisse. Seul un encaissement que
     * son exercice ne peut plus recevoir (clos, ou jamais ouvert) passe au suivant.
     */
    private void exigerExercice(EncaissementEntity e, LigneBudgetaireEntity ligne) {
        int annee = e.getDateEncaissement().getYear();
        int choisie = exerciceRepository.findById(ligne.getExerciceId()).orElseThrow().getAnnee();
        boolean recevable = exerciceRepository.findByAnnee(annee)
                .filter(x -> x.getEtat() != EtatExercice.CLOS).isPresent();
        if (choisie < annee || choisie > annee && recevable) {
            throw new ConflitMetierException("EXERCICE_DE_LA_RECETTE", "Cet encaissement date de " + annee
                    + " : choisissez une ligne " + (recevable ? "du budget " + annee : "d'un exercice suivant") + ".");
        }
    }

    /** Annule un encaissement enregistré par erreur ; sa ligne perd le réalisé. */
    @Transactional
    public EncaissementOutput annuler(AnnulerEncaissementInput input) {
        utilsService.hasPermission(Permissions.IMPUTER_BUDGET_ENCAISSEMENT);

        String motif = texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif.");
        EncaissementEntity e = aModifier(input.encaissementId());
        if (e.getEtat() == EtatEncaissement.IMPUTE) {
            retirer(e, motif);
        }
        e.setEtat(EtatEncaissement.ANNULE);
        e.setMotifAttente(null);
        e.setMotifAnnulation(motif);
        e.setAnnulePar(moi());
        e.setAnnuleLe(horloge.instant());
        encaissementRepository.saveAndFlush(e);
        return sortie(e);
    }

    private void imputer(EncaissementEntity e, UUID ligneId) {
        LigneBudgetaireEntity ligne = ligneRepository.findById(ligneId).orElseThrow();
        e.setImputations(e.getImputations() + 1);
        moteur.executer(DemandeOperation.recette(new OperationInput(e.cleImputation(), piece(e), e.getDateEncaissement(),
                List.of(new Imputation(ligneId, e.getMontant()))))).exigerAcceptee();
        e.setLigneId(ligneId);
        e.setStructureId(ligne.getStructureId());
        e.setNatureId(ligne.getNatureId());
        e.setEtat(EtatEncaissement.IMPUTE);
        e.setMotifAttente(null);
        e.setImputePar(moi());
        e.setImputeLe(horloge.instant());
        encaissementRepository.saveAndFlush(e);
    }

    private void retirer(EncaissementEntity e, String motif) {
        moteur.executer(DemandeOperation.correction(new CorrectionInput("RETRAIT:" + e.cleImputation(), piece(e),
                e.getDateEncaissement(), e.cleImputation(), motif))).exigerAcceptee();
        e.setEtat(EtatEncaissement.A_IMPUTER);
        e.setLigneId(null);
    }

    private static PieceOrigine piece(EncaissementEntity e) {
        return new PieceOrigine("TRESORERIE", "ENCAISSEMENT", e.getReference());
    }

    private EncaissementEntity aModifier(UUID id) {
        EncaissementEntity e = encaissementRepository.verrouiller(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Cet encaissement n'existe pas."));
        perimetre.exigerAcces(e.getStructureId(), "Cet encaissement");
        if (e.getEtat() == EtatEncaissement.ANNULE) {
            throw new ConflitMetierException("ENCAISSEMENT_ANNULE", "Cet encaissement est annulé.");
        }
        return e;
    }

    // ─── Consultation ───────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public PageRecord<EncaissementOutput> lister(ListerEncaissementsInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RECETTE_INFO);

        Perimetre visible = perimetre.courant();
        LocalDate debut = DEBUT_DES_TEMPS;
        LocalDate fin = FIN_DES_TEMPS;
        if (input.annee() != null) {
            debut = LocalDate.of(input.annee(), input.mois() == null ? 1 : input.mois(), 1);
            fin = input.mois() == null ? debut.plusYears(1).minusDays(1) : debut.plusMonths(1).minusDays(1);
        }
        Page<EncaissementEntity> page = encaissementRepository.rechercher(
                input.etat() == null ? EnumSet.allOf(EtatEncaissement.class) : EnumSet.of(input.etat()), debut, fin,
                input.structureId(), motifRecherche(input.texte()), visible.toutes(), visible.pourRequete(),
                CircuitReferentielBudgetaire.page(input.pageable(), Sort.by(Sort.Direction.DESC, "dateEncaissement")
                        .and(Sort.by(Sort.Direction.DESC, "constateLe"))));
        List<EncaissementOutput> sorties = sorties(page.getContent());
        return CircuitReferentielBudgetaire.versPageRecord(new PageImpl<>(sorties, page.getPageable(),
                page.getTotalElements()));
    }

    private EncaissementOutput sortie(EncaissementEntity e) {
        return sorties(List.of(e)).getFirst();
    }

    private List<EncaissementOutput> sorties(List<EncaissementEntity> encaissements) {
        Set<UUID> ligneIds = ids(encaissements, EncaissementEntity::getLigneId);
        Map<UUID, LigneSuivie> suivies = ligneIds.isEmpty() ? Map.of() : ligneRepository.suivies(ligneIds).stream()
                .collect(Collectors.toMap(LigneSuivie::id, Function.identity()));
        Map<UUID, Long> realises = new HashMap<>();
        encaissementRepository.realises(ligneIds).forEach(r -> realises.put((UUID) r[0], (Long) r[1]));
        Map<UUID, String> structures = lignes.structures(ids(encaissements, EncaissementEntity::getStructureId));
        Map<UUID, String> natures = natureRepository.findAllById(ids(encaissements, EncaissementEntity::getNatureId))
                .stream().collect(Collectors.toMap(NatureBudgetaireEntity::getId, NatureBudgetaireEntity::getLibelle));
        NomsActeurs noms = circuit.noms(encaissements.stream()
                .flatMap(e -> Stream.of(e.getConstatePar(), e.getImputePar())));
        return encaissements.stream().map(e -> {
            LigneSuivie ligne = e.getLigneId() == null ? null : suivies.get(e.getLigneId());
            return new EncaissementOutput(e.getId(), e.getMontant(), e.getDateEncaissement(), e.getLieu(),
                    e.getLieu().libelle(), e.getReference(), e.getPayeur(), e.getStructureId(),
                    e.getStructureId() == null ? e.getUniteIndiquee() : structures.get(e.getStructureId()),
                    e.getNatureId(), e.getNatureId() == null ? e.getNatureIndiquee() : natures.get(e.getNatureId()),
                    e.getEtat(), e.getEtat().libelle(), e.getMotifAttente(), e.getLigneId(),
                    ligne == null ? null : ligne.reference(), ligne == null ? null : ligne.libelle(),
                    ligne != null && realises.getOrDefault(ligne.id(), 0L) > ligne.creditInitial(),
                    noms.de(e.getConstatePar()), e.getConstateLe(), noms.de(e.getImputePar()), e.getImputeLe(),
                    e.getMotifAnnulation());
        }).toList();
    }

    private static Set<UUID> ids(List<EncaissementEntity> encaissements, Function<EncaissementEntity, UUID> champ) {
        return encaissements.stream().map(champ).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    /** Le service du budget toujours, et celui de l'unité quand on la connaît. */
    private void prevenir(EncaissementEntity e) {
        Set<UUID> comptes = new HashSet<>(destinataires.postes(DestinatairesBudget.POSTE_CHEF_BUDGET));
        if (e.getStructureId() != null) {
            comptes.addAll(destinataires.serviceEngagement(lignes.structure(e.getStructureId())));
        }
        if (!comptes.isEmpty()) {
            evenements.publishEvent(new MessageBudget(comptes, "Encaissement à imputer", e.getReference() + " : "
                    + fcfa(e.getMontant()) + ". " + e.getMotifAttente()));
        }
    }

    private static String entreGuillemets(String texte) {
        return texte == null ? "" : " : « " + texte + " »";
    }

    private static String facultatif(String texte) {
        return texte == null || texte.isBlank() ? null : texte.strip().substring(0, Math.min(255, texte.strip().length()));
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
