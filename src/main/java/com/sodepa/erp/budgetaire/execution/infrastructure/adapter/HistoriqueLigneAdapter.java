package com.sodepa.erp.budgetaire.execution.infrastructure.adapter;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport.NatureColonne;
import com.sodepa.erp.budgetaire.commun.export.ExportTableaux;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.TableauExport;
import com.sodepa.erp.budgetaire.execution.application.inputs.ExporterHistoriqueInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.HistoriqueLigneInput;
import com.sodepa.erp.budgetaire.execution.application.outputs.MouvementLigneOutput;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.MouvementBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.OperationBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.MouvementBudgetaireRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.OperationBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.outputs.LigneBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.sodepa.erp.budgetaire.commun.export.ExportTableaux.montant;

/**
 * Historique d'une ligne : la liste de ses mouvements, avec leur pièce
 * d'origine et le disponible après chacun, et son export en Excel ou en PDF
 * (US-BUD-114, F-BUD-029).
 *
 * <p>
 * Le journal est immuable (RG-BUD-032) : l'historique le lit tel quel, sans
 * rien recalculer. Le disponible après opération a été figé sous le verrou de
 * la ligne au moment du mouvement. Lire l'historique demande la même
 * habilitation que lire la ligne : il ne dit rien de plus que ses montants,
 * seulement d'où ils viennent.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class HistoriqueLigneAdapter {

    /** Au-delà, l'export n'est plus lisible : il faudra des filtres de période. */
    static final int EXPORT_MAX = 20_000;

    private static final DateTimeFormatter EDITION = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    private static final List<ColonneExport> COLONNES = List.of(
            new ColonneExport("N°", NatureColonne.TEXTE, 7),
            new ColonneExport("Enregistré le", NatureColonne.DATE_HEURE, 16),
            new ColonneExport("Date de l'acte", NatureColonne.DATE, 11),
            new ColonneExport("Opération", NatureColonne.TEXTE, 13),
            new ColonneExport("Mouvement", NatureColonne.TEXTE, 13),
            new ColonneExport("Montant (FCFA)", NatureColonne.MONTANT, 13),
            new ColonneExport("Disponible après (FCFA)", NatureColonne.MONTANT, 15),
            new ColonneExport("Pièce d'origine", NatureColonne.TEXTE, 22),
            new ColonneExport("Référence", NatureColonne.TEXTE, 18),
            new ColonneExport("Auteur", NatureColonne.TEXTE, 18),
            new ColonneExport("Motif", NatureColonne.TEXTE, 20));

    private final MouvementBudgetaireRepository mouvementRepository;
    private final OperationBudgetaireRepository operationRepository;
    private final LigneBudgetaireAdapter lignes;
    private final UserRepository utilisateurRepository;
    private final ExportTableaux export;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Mouvements d'une ligne, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public PageRecord<MouvementLigneOutput> historique(HistoriqueLigneInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);

        lignes.consulter(input.ligneId());
        Page<MouvementBudgetaireEntity> page = mouvementRepository.historique(input.ligneId(),
                CircuitReferentielBudgetaire.page(input.pageable(), Sort.unsorted()));
        Map<UUID, MouvementLigneOutput> parId = sorties(page.getContent()).stream()
                .collect(Collectors.toMap(MouvementLigneOutput::id, Function.identity()));
        return CircuitReferentielBudgetaire.versPageRecord(page.map(m -> parId.get(m.getId())));
    }

    /**
     * Tout l'historique d'une ligne en un fichier, précédé de la ligne, de ses
     * montants actuels et de qui l'a édité, quand : le document se suffit à
     * lui-même devant un auditeur.
     */
    @Transactional(readOnly = true)
    public FichierExport exporterHistorique(ExporterHistoriqueInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);

        if (input.format() == null) {
            throw new RequeteInvalideException("FORMAT_OBLIGATOIRE", "Indiquez le format de l'export : XLSX ou PDF.");
        }
        LigneBudgetaireOutput ligne = lignes.consulter(input.ligneId());
        if (mouvementRepository.countByLigneId(input.ligneId()) > EXPORT_MAX) {
            throw new RequeteInvalideException("HISTORIQUE_TROP_VOLUMINEUX",
                    "L'historique de cette ligne compte plus de " + EXPORT_MAX + " mouvements : il ne s'exporte pas d'un bloc.");
        }
        List<MouvementLigneOutput> mouvements = sorties(mouvementRepository.historique(input.ligneId(),
                PageRequest.of(0, EXPORT_MAX)).getContent());

        List<List<Object>> lignesTableau = new ArrayList<>();
        for (MouvementLigneOutput m : mouvements) {
            lignesTableau.add(Arrays.asList(String.valueOf(m.numeroOperation()), m.enregistreLe(), m.dateOperation(), m.typeOperation().libelle(),
                    m.type().libelle(), m.montant(), m.disponibleApres(),
                    m.pieceModule() + " · " + m.pieceType(), m.pieceReference(),
                    m.auteurNom() == null ? m.auteurId() : m.auteurNom(), m.motif()));
        }
        String titre = "Historique de la ligne " + ligne.elementCode() + " × " + ligne.natureCode();
        TableauExport tableau = new TableauExport(titre, contexte(ligne), COLONNES, lignesTableau);
        return new FichierExport(nomFichier(ligne, input), input.format().typeMime(),
                export.produire(tableau, input.format()));
    }

    private List<String> contexte(LigneBudgetaireOutput l) {
        String nomEditeur = nomEditeur();
        return List.of(
                "Exercice " + l.exerciceAnnee() + " · " + l.structureIntitule(),
                "Élément " + l.elementCode() + " — " + l.elementLibelle(),
                "Nature " + l.natureCode() + " — " + l.natureLibelle()
                        + (l.compteCode() == null ? "" : " (compte " + l.compteCode() + ")"),
                "Crédit initial " + montant(l.creditInitial()) + " · crédit ouvert " + montant(l.creditOuvert())
                        + " · mis de côté " + montant(l.misDeCote()) + " · engagé " + montant(l.engage())
                        + " · disponible " + montant(l.disponible()) + " FCFA",
                "Édité le " + EDITION.format(LocalDateTime.ofInstant(horloge.instant(),
                        BudgetaireConfiguration.FUSEAU_SODEPA)) + " par " + nomEditeur);
    }

    /**
     * Nom de l'éditeur lu dans sa fiche, comme celui des auteurs : la session
     * Keycloak peut l'écrire autrement (« Maker Admin » pour « Admin Maker »).
     * À défaut de fiche, le nom de la session, puis l'identifiant de connexion.
     */
    private String nomEditeur() {
        UserData editeur = utilsService.getCurrentUserData();
        String nom = editeur.userId() == null ? null
                : nomsDesAuteurs(List.of(editeur.userId())).get(editeur.userId());
        if (nom != null) {
            return nom;
        }
        return editeur.name() == null || editeur.name().isBlank() ? editeur.username() : editeur.name();
    }

    /** « historique-P01-A01-01-T01-6043-2027.xlsx » : sans espace ni accent. */
    private static String nomFichier(LigneBudgetaireOutput l, ExporterHistoriqueInput input) {
        String base = "historique-" + l.elementCode() + "-" + l.natureCode() + "-" + l.exerciceAnnee();
        return base.replaceAll("[^A-Za-z0-9._-]", "_") + "." + input.format().extension();
    }

    /** Joint à chaque mouvement son opération et le nom de son auteur, lus une fois pour toute la page. */
    private List<MouvementLigneOutput> sorties(List<MouvementBudgetaireEntity> mouvements) {
        if (mouvements.isEmpty()) {
            return List.of();
        }
        Map<UUID, OperationBudgetaireEntity> operations = operationRepository.findAllById(
                        mouvements.stream().map(MouvementBudgetaireEntity::getOperationId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(OperationBudgetaireEntity::getId, Function.identity()));
        Map<String, String> noms = nomsDesAuteurs(operations.values().stream()
                .map(OperationBudgetaireEntity::getAuteur).toList());
        return mouvements.stream().map(m -> {
            OperationBudgetaireEntity o = operations.get(m.getOperationId());
            return new MouvementLigneOutput(m.getId(), m.getOperationId(), o.getNumero(), o.getType(), m.getType(), m.getMontant(),
                    m.getDisponibleApres(), o.getDateOperation(), o.getEnregistreLe(), o.getAuteur(),
                    noms.get(o.getAuteur()), o.getModuleOrigine(), o.getTypePiece(), o.getReferencePiece(),
                    o.getType() == TypeOperation.CORRECTION ? o.getMotif() : null);
        }).toList();
    }

    /** Un auteur qui n'est pas un UUID (compte technique) reste sans nom. */
    private Map<String, String> nomsDesAuteurs(List<String> auteurs) {
        Set<UUID> ids = new HashSet<>();
        for (String auteur : auteurs) {
            if (auteur == null) {
                continue;
            }
            try {
                ids.add(UUID.fromString(auteur));
            } catch (IllegalArgumentException e) {
                // Pas un utilisateur de l'ERP.
            }
        }
        Map<String, String> noms = new HashMap<>();
        for (UtilisateurEntity u : utilisateurRepository.findAllById(ids)) {
            String nom = CircuitReferentielBudgetaire.nomComplet(u);
            if (nom != null) {
                noms.put(u.getId().toString(), nom);
            }
        }
        return noms;
    }
}
