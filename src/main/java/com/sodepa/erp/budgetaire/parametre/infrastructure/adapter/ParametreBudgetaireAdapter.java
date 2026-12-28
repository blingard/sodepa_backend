package com.sodepa.erp.budgetaire.parametre.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.ProjectionDemande;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.budgetaire.parametre.application.inputs.AnnulerValeurInput;
import com.sodepa.erp.budgetaire.parametre.application.inputs.ProcedureAchatInput;
import com.sodepa.erp.budgetaire.parametre.application.inputs.ProgrammerValeurInput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.EtatValeurParametre;
import com.sodepa.erp.budgetaire.parametre.application.outputs.FicheParametreOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.ParametreOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.ProcedureAchatOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.TrancheAchatOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.ValeurParametreOutput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.UniteParametre;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.ValeurParametreEntity;
import com.sodepa.erp.budgetaire.parametre.infrastructure.event.DemandeParametreEvent;
import com.sodepa.erp.budgetaire.parametre.infrastructure.repo.ValeurParametreRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Seuils et paramètres datés (US-BUD-112, F-BUD-028, RG-BUD-034).
 *
 * <p>
 * Une valeur ne se modifie ni ne s'efface : on en programme une nouvelle, à
 * une date d'effet <b>postérieure à aujourd'hui</b>. Une opération déjà faite
 * a appliqué la valeur de son jour ; une valeur rétroactive la rendrait
 * inexplicable. Une valeur programmée peut être annulée tant qu'elle n'est
 * pas en vigueur. Les deux demandes passent par le maker-checker, comme tout
 * référentiel budgétaire, et une seule attend à la fois par paramètre.
 * </p>
 *
 * <p>
 * Les règles sont rejouées à la validation : entre la demande et la décision,
 * la date d'effet a pu être atteinte, ou une autre valeur du même groupe a pu
 * être validée et rompre l'ordre des seuils.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ParametreBudgetaireAdapter implements ParametresEnVigueur {

    private static final MakerCheckerEntityName TYPE = MakerCheckerEntityName.BUDGET_PARAMETRE;
    private static final DateTimeFormatter JJ_MM_AAAA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int ACTE_MAX = 500;

    private final ValeurParametreRepository valeurRepository;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;

    /**
     * Identifiant d'un paramètre pour le maker-checker : il porte le verrou
     * « une demande à la fois par paramètre ».
     */
    public static UUID identifiantPour(CodeParametre code) {
        return UUID.nameUUIDFromBytes(("sodepa-budget-parametre-" + code.name()).getBytes(StandardCharsets.UTF_8));
    }

    // ─── Demandes ───────────────────────────────────────────────────────────

    /** Soumet une nouvelle valeur datée ; l'accusé rend l'identifiant de la future valeur. */
    @Transactional
    public SubmissionOutput initProgrammer(ProgrammerValeurInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_PARAMETRE);

        CodeParametre code = parametre(input.code());
        BigDecimal valeur = code.unite().valide(input.valeur());
        LocalDate dateEffet = dateEffetFuture(input.dateEffet());
        String acte = acteValide(input.acteReference());
        UUID valeurId = UUID.randomUUID();
        controlerProgrammation(historique(), code, valeurId, valeur, dateEffet);

        refuserSiDemandeEnAttente(code);
        return soumettre(code, valeurId, DemandeParametreEvent.programmation(code, valeurId, valeur, dateEffet, acte));
    }

    /** Soumet l'annulation d'une valeur programmée, pas encore en vigueur. */
    @Transactional
    public SubmissionOutput initAnnuler(AnnulerValeurInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_PARAMETRE);

        CodeParametre code = parametre(input.code());
        String motif = facultatif(input.motif());
        if (motif == null) {
            throw new RequeteInvalideException("MOTIF_OBLIGATOIRE", "Indiquez le motif de l'annulation.");
        }
        ValeurParametreEntity valeur = trouverValeur(code, input.valeurId());
        controlerAnnulation(historique(), valeur);

        refuserSiDemandeEnAttente(code);
        return soumettre(code, valeur.getId(), DemandeParametreEvent.annulation(code, valeur.getId(), motif));
    }

    /** Tranche une demande portant sur un paramètre. */
    @Transactional
    public void decider(DeciderDemandeInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_PARAMETRE);

        CircuitReferentielBudgetaire.DecisionOuverte decision = circuit.ouvrirDecision(
                TYPE, input.requestId(), input.decision(), input.notes(),
                "Aucune demande sur un paramètre ne porte cet identifiant.");
        if (decision.acceptee()) {
            appliquer(decision.demande(), decision.validateur());
        }
        circuit.cloturer(decision, input.notes());
    }

    // ─── Lectures ───────────────────────────────────────────────────────────

    /** Tous les paramètres, avec la valeur en vigueur à {@code date} (aujourd'hui si absente). */
    @Transactional(readOnly = true)
    public List<ParametreOutput> lister(LocalDate date) {
        utilsService.hasPermission(Permissions.GET_BUDGET_PARAMETRE_INFO);

        LocalDate jour = date == null ? aujourdhui() : date;
        HistoriqueParametres historique = historique();
        return Arrays.stream(CodeParametre.values()).map(c -> sortie(c, jour, historique)).toList();
    }

    /** Un paramètre et tout son historique, avec le nom de qui a demandé, validé ou annulé chaque valeur. */
    @Transactional(readOnly = true)
    public FicheParametreOutput consulter(String codeSaisi) {
        utilsService.hasPermission(Permissions.GET_BUDGET_PARAMETRE_INFO);

        CodeParametre code = parametre(codeSaisi);
        LocalDate jour = aujourdhui();
        HistoriqueParametres historique = historique();
        List<ValeurParametreEntity> datees = valeurRepository.findByCodeOrderByDateEffetDescCreeLeDesc(code);
        NomsActeurs noms = circuit.noms(datees.stream()
                .flatMap(v -> Stream.of(v.getCreePar(), v.getValidePar(), v.getAnnuleePar())));
        List<ValeurParametreOutput> valeurs = datees.stream()
                .map(v -> ValeurParametreOutput.depuis(v, etat(v, historique, jour), noms))
                .toList();
        return new FicheParametreOutput(sortie(code, jour, historique), valeurs);
    }

    /** Les cinq tranches d'achat, bornées par les seuils en vigueur à {@code date}. */
    @Transactional(readOnly = true)
    public List<TrancheAchatOutput> tranchesAchat(LocalDate date) {
        utilsService.hasPermission(Permissions.GET_BUDGET_PARAMETRE_INFO);
        return tranches(historique(), date == null ? aujourdhui() : date);
    }

    /** La procédure d'achat qu'impose un montant à une date. */
    @Transactional(readOnly = true)
    public ProcedureAchatOutput procedureAchat(ProcedureAchatInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_PARAMETRE_INFO);

        if (input.montant() == null || input.montant().signum() < 0) {
            throw new RequeteInvalideException("MONTANT_INVALIDE", "Indiquez un montant positif ou nul, en FCFA.");
        }
        LocalDate date = input.date() == null ? aujourdhui() : input.date();
        HistoriqueParametres historique = historique();
        TrancheAchat tranche = historique.trancheAchat(input.montant(), date);
        TrancheAchatOutput bornes = tranches(historique, date).stream()
                .filter(t -> t.tranche() == tranche).findFirst().orElseThrow();
        return new ProcedureAchatOutput(input.montant(), date, bornes);
    }

    /** Demandes en attente que l'appelant peut trancher (les siennes exclues), avec leur contenu. */
    @Transactional(readOnly = true)
    public PageRecord<DemandeBudgetaireOutput<ValeurParametreOutput>> demandesEnAttente(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_PARAMETRE);
        return circuit.demandesEnAttente(TYPE, pageable, this::projeter);
    }

    // ─── Lecture par les autres modules ─────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public BigDecimal valeur(CodeParametre code, LocalDate date) {
        return historique().enVigueur(code, date)
                .map(ValeurParametreEntity::getValeur)
                .orElseThrow(() -> new ConflitMetierException("PARAMETRE_SANS_VALEUR",
                        "Aucune valeur de « " + code.libelle() + " » n'est en vigueur au " + JJ_MM_AAAA.format(date)
                                + " : le Service du Budget doit la renseigner dans la table des seuils."));
    }

    @Override
    @Transactional(readOnly = true)
    public TrancheAchat trancheAchat(BigDecimal montant, LocalDate date) {
        return historique().trancheAchat(montant == null ? BigDecimal.ZERO : montant, date);
    }

    // ─── Application d'une demande validée ──────────────────────────────────

    private void appliquer(MakerCheckerRequestEntity demande, String validateur) {
        DemandeParametreEvent charge = DemandeParametreEvent.depuisCharge(demande.getPayload());
        if (charge.operation() == OperationReferentiel.PROGRAMMER) {
            programmer(demande, charge, validateur);
        } else {
            annuler(demande, charge);
        }
    }

    private void programmer(MakerCheckerRequestEntity demande, DemandeParametreEvent charge, String validateur) {
        CodeParametre code = charge.code();
        BigDecimal valeur = code.unite().valide(charge.valeur());
        if (!charge.dateEffet().isAfter(aujourdhui())) {
            throw new ConflitMetierException("DATE_EFFET_ATTEINTE",
                    "La date d'effet du " + JJ_MM_AAAA.format(charge.dateEffet()) + " est atteinte : la valeur "
                            + "s'appliquerait à des opérations déjà faites. Rejetez la demande et faites-la "
                            + "soumettre à une nouvelle date.");
        }
        controlerProgrammation(historique(), code, charge.valeurId(), valeur, charge.dateEffet());

        ValeurParametreEntity nouvelle = nouvelleValeur(demande, charge);
        nouvelle.setValidePar(validateur);
        nouvelle.setValideLe(horloge.instant());
        try {
            valeurRepository.saveAndFlush(nouvelle);
        } catch (DataIntegrityViolationException e) {
            throw dateOccupee(code, charge.dateEffet());
        }
        log.info("Paramètres : {} = {} au {} (demande {}).", code, valeur.toPlainString(), charge.dateEffet(),
                demande.getId());
    }

    private void annuler(MakerCheckerRequestEntity demande, DemandeParametreEvent charge) {
        ValeurParametreEntity valeur = trouverValeur(charge.code(), charge.valeurId());
        controlerAnnulation(historique(), valeur);
        valeur.setAnnulee(true);
        valeur.setMotifAnnulation(charge.motif());
        valeur.setAnnuleePar(demande.getMakerId());
        valeur.setAnnuleeLe(horloge.instant());
        try {
            valeurRepository.saveAndFlush(valeur);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new ConflitMetierException("VALEUR_MODIFIEE_ENTRE_TEMPS",
                    "Cette valeur vient d'être modifiée : rechargez-la avant de décider.");
        }
        log.info("Paramètres : valeur {} de {} au {} annulée (demande {}).", valeur.getId(), valeur.getCode(),
                valeur.getDateEffet(), demande.getId());
    }

    /** La valeur que crée la demande, avant validation ; sert aussi à l'aperçu du valideur. */
    private static ValeurParametreEntity nouvelleValeur(MakerCheckerRequestEntity demande,
                                                        DemandeParametreEvent charge) {
        return ValeurParametreEntity.builder()
                .id(charge.valeurId())
                .code(charge.code())
                .valeur(charge.valeur())
                .dateEffet(charge.dateEffet())
                .acteReference(charge.acteReference())
                .annulee(false)
                .demandeId(demande.getId())
                .creePar(demande.getMakerId())
                .creeLe(demande.getCreatedAt())
                .build();
    }

    /**
     * La valeur telle que la demande la laisserait, et la valeur qu'elle
     * touche : pour une programmation, celle qui serait en vigueur à la date
     * d'effet sans elle ; pour une annulation, la valeur annulée telle
     * qu'elle est. Aucune règle n'est rejouée : elles le seront à la
     * validation.
     */
    private ProjectionDemande<ValeurParametreOutput> projeter(MakerCheckerRequestEntity demande) {
        DemandeParametreEvent charge = DemandeParametreEvent.depuisCharge(demande.getPayload());
        HistoriqueParametres historique = historique();
        LocalDate jour = aujourdhui();
        if (charge.operation() == OperationReferentiel.PROGRAMMER) {
            ValeurParametreOutput proposee = ValeurParametreOutput.depuis(nouvelleValeur(demande, charge),
                    EtatValeurParametre.PROGRAMMEE, NomsActeurs.AUCUN);
            ValeurParametreOutput remplacee = historique.enVigueur(charge.code(), charge.dateEffet())
                    .map(v -> ValeurParametreOutput.depuis(v, etat(v, historique, jour), NomsActeurs.AUCUN))
                    .orElse(null);
            return new ProjectionDemande<>(OperationReferentiel.PROGRAMMER, null, proposee, remplacee);
        }
        ValeurParametreEntity valeur = trouverValeur(charge.code(), charge.valeurId());
        ValeurParametreEntity annulee = valeur.toBuilder().annulee(true).motifAnnulation(charge.motif())
                .annuleePar(demande.getMakerId()).build();
        return new ProjectionDemande<>(OperationReferentiel.ANNULER, charge.motif(),
                ValeurParametreOutput.depuis(annulee, EtatValeurParametre.ANNULEE, NomsActeurs.AUCUN),
                ValeurParametreOutput.depuis(valeur, etat(valeur, historique, jour), NomsActeurs.AUCUN));
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    /**
     * Une date ne porte qu'une valeur par paramètre ; une valeur qui ne change
     * rien est refusée ; un groupe ordonné doit le rester à toute date.
     */
    private static void controlerProgrammation(HistoriqueParametres historique, CodeParametre code, UUID valeurId,
                                               BigDecimal valeur, LocalDate dateEffet) {
        if (historique.dateOccupee(code, dateEffet)) {
            throw dateOccupee(code, dateEffet);
        }
        Optional<ValeurParametreEntity> precedente = historique.enVigueur(code, dateEffet);
        if (precedente.isPresent() && precedente.get().getValeur().compareTo(valeur) == 0) {
            throw new RequeteInvalideException("AUCUNE_MODIFICATION",
                    "« " + code.libelle() + " » vaut déjà " + code.unite().formater(valeur) + " au "
                            + JJ_MM_AAAA.format(dateEffet) + ".");
        }
        if (code.groupe() != null) {
            ValeurParametreEntity hypothese = ValeurParametreEntity.builder().id(valeurId).code(code).valeur(valeur)
                    .dateEffet(dateEffet).annulee(false).build();
            historique.avec(hypothese).premiereIncoherence(code.groupe(), dateEffet)
                    .ifPresent(i -> {
                        throw incoherence(i);
                    });
        }
    }

    /** Seule une valeur pas encore en vigueur s'annule, et son retrait doit laisser le groupe ordonné. */
    private void controlerAnnulation(HistoriqueParametres historique, ValeurParametreEntity valeur) {
        if (valeur.isAnnulee()) {
            throw new ConflitMetierException("VALEUR_DEJA_ANNULEE", "Cette valeur est déjà annulée.");
        }
        if (!valeur.getDateEffet().isAfter(aujourdhui())) {
            throw new ConflitMetierException("VALEUR_EN_VIGUEUR",
                    "Cette valeur s'applique depuis le " + JJ_MM_AAAA.format(valeur.getDateEffet())
                            + " : elle ne s'annule plus. Programmez une nouvelle valeur à la place.");
        }
        CodeParametre.GroupeOrdonne groupe = valeur.getCode().groupe();
        if (groupe != null) {
            historique.sans(valeur.getId()).premiereIncoherence(groupe, valeur.getDateEffet())
                    .ifPresent(i -> {
                        throw incoherence(i);
                    });
        }
    }

    private LocalDate dateEffetFuture(LocalDate dateEffet) {
        if (dateEffet == null) {
            throw new RequeteInvalideException("DATE_EFFET_OBLIGATOIRE", "Indiquez la date d'effet.");
        }
        if (!dateEffet.isAfter(aujourdhui())) {
            throw new RequeteInvalideException("DATE_EFFET_PASSEE",
                    "La date d'effet doit être postérieure à aujourd'hui : une nouvelle valeur ne change pas "
                            + "les opérations déjà faites.");
        }
        return dateEffet;
    }

    private static String acteValide(String acte) {
        String valeur = facultatif(acte);
        if (valeur == null) {
            throw new RequeteInvalideException("ACTE_OBLIGATOIRE",
                    "Citez la note de service ou la décision qui fonde la nouvelle valeur.");
        }
        if (valeur.length() > ACTE_MAX) {
            throw new RequeteInvalideException("ACTE_TROP_LONG",
                    "La référence de l'acte ne doit pas dépasser " + ACTE_MAX + " caractères.");
        }
        return valeur;
    }

    private static RequeteInvalideException incoherence(HistoriqueParametres.Incoherence i) {
        return new RequeteInvalideException("PARAMETRES_INCOHERENTS",
                i.groupe().libelle() + " doivent rester croissants : au " + JJ_MM_AAAA.format(i.date()) + ", « "
                        + i.apres().libelle() + " » (" + i.apres().unite().formater(i.valeurApres())
                        + ") ne dépasserait plus « " + i.avant().libelle() + " » ("
                        + i.avant().unite().formater(i.valeurAvant()) + ").");
    }

    private static ConflitMetierException dateOccupee(CodeParametre code, LocalDate dateEffet) {
        return new ConflitMetierException("VALEUR_DEJA_PROGRAMMEE",
                "Une valeur de « " + code.libelle() + " » prend déjà effet le " + JJ_MM_AAAA.format(dateEffet)
                        + " : annulez-la d'abord, ou choisissez une autre date.");
    }

    // ─── Sorties ────────────────────────────────────────────────────────────

    private static ParametreOutput sortie(CodeParametre code, LocalDate date, HistoriqueParametres historique) {
        Optional<ValeurParametreEntity> courante = historique.enVigueur(code, date);
        Optional<ValeurParametreEntity> prochaine = historique.prochaine(code, date);
        return new ParametreOutput(code, code.libelle(), code.unite(), code.domaine(), code.source(), date,
                courante.map(v -> UniteParametre.affichable(v.getValeur())).orElse(null),
                courante.map(ValeurParametreEntity::getDateEffet).orElse(null),
                courante.map(ValeurParametreEntity::getActeReference).orElse(null),
                prochaine.map(v -> UniteParametre.affichable(v.getValeur())).orElse(null),
                prochaine.map(ValeurParametreEntity::getDateEffet).orElse(null));
    }

    private static EtatValeurParametre etat(ValeurParametreEntity v, HistoriqueParametres historique, LocalDate jour) {
        if (v.isAnnulee()) {
            return EtatValeurParametre.ANNULEE;
        }
        if (v.getDateEffet().isAfter(jour)) {
            return EtatValeurParametre.PROGRAMMEE;
        }
        boolean courante = historique.enVigueur(v.getCode(), jour).map(c -> c.getId().equals(v.getId())).orElse(false);
        return courante ? EtatValeurParametre.EN_VIGUEUR : EtatValeurParametre.REMPLACEE;
    }

    /**
     * Les tranches à une date : chacune commence à son seuil et finit un franc
     * avant le seuil de la suivante. Un seuil encore sans valeur fait
     * disparaître sa tranche, comme le fait la résolution d'un montant.
     */
    private static List<TrancheAchatOutput> tranches(HistoriqueParametres historique, LocalDate date) {
        List<TrancheAchat> presentes = new ArrayList<>();
        List<BigDecimal> debuts = new ArrayList<>();
        for (TrancheAchat tranche : TrancheAchat.values()) {
            if (tranche.seuil() == null) {
                presentes.add(tranche);
                debuts.add(BigDecimal.ZERO);
                continue;
            }
            historique.enVigueur(tranche.seuil(), date).ifPresent(v -> {
                presentes.add(tranche);
                debuts.add(v.getValeur());
            });
        }
        List<TrancheAchatOutput> sorties = new ArrayList<>();
        for (int i = 0; i < presentes.size(); i++) {
            BigDecimal fin = i + 1 < presentes.size() ? debuts.get(i + 1).subtract(BigDecimal.ONE) : null;
            TrancheAchat tranche = presentes.get(i);
            sorties.add(new TrancheAchatOutput(tranche, tranche.libelle(), tranche.seuil(),
                    UniteParametre.affichable(debuts.get(i)),
                    UniteParametre.affichable(fin)));
        }
        return sorties;
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    private HistoriqueParametres historique() {
        return new HistoriqueParametres(valeurRepository.findByAnnuleeFalse());
    }

    private LocalDate aujourdhui() {
        return LocalDate.now(horloge);
    }

    private static CodeParametre parametre(String code) {
        return CodeParametre.depuis(code)
                .orElseThrow(() -> new RessourceIntrouvableException("Aucun paramètre ne porte le code " + code + "."));
    }

    private ValeurParametreEntity trouverValeur(CodeParametre code, UUID valeurId) {
        return valeurRepository.findById(valeurId)
                .filter(v -> v.getCode() == code)
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Aucune valeur de « " + code.libelle() + " » ne porte cet identifiant."));
    }

    private void refuserSiDemandeEnAttente(CodeParametre code) {
        circuit.refuserSiDemandeEnAttente(TYPE, identifiantPour(code), "PARAMETRE_DEMANDE_EN_ATTENTE",
                "Une demande sur « " + code.libelle() + " » attend déjà sa validation.");
    }

    private SubmissionOutput soumettre(CodeParametre code, UUID valeurId, DemandeParametreEvent demande) {
        UUID demandeId = circuit.soumettre(TYPE, identifiantPour(code), demande.versCharge(),
                demande.operation().typeMakerChecker());
        log.info("Paramètres : {} de {} soumise (demande {}).", demande.operation(), code, demandeId);
        return new SubmissionOutput(demandeId, valeurId);
    }

    private static String facultatif(String texte) {
        return texte == null || texte.isBlank() ? null : texte.strip();
    }
}
