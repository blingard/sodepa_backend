package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ce sur quoi un circuit peut porter : les types d'entités qui se créent par
 * validation, et trois valeurs particulières.
 *
 * <p>Le domaine d'un type se déduit de son module. Les créateurs et les listes
 * de références sont cherchés à la demande : les modules qui les fournissent
 * dépendent eux-mêmes du moteur de circuits.</p>
 */
@Component
public class CatalogueEntitesCircuit {

    /** Opération métier : circuits métier et opérations protégées. Domaine choisi à la main. */
    public static final String OPERATION = "OPERATION";
    /** Validation d'un document GED. Domaine choisi à la main. */
    public static final String DOCUMENT_GED = "DOCUMENT_GED";
    /** Le circuit standard, pour tout type sans circuit propre. */
    public static final String TOUS_TYPES = "TOUS_TYPES";

    /** Un type d'entité, ou une valeur particulière. */
    public record EntiteCircuit(String code, String libelle, String module, WorkflowDomaine domaine,
                                String classeJpa, boolean speciale) {
    }

    private static final String CPT = "com.sodepa.erp.comptabilite.generale.infrastructure.entities.";
    private static final String ACH = "com.sodepa.erp.achats.infrastructure.entities.";
    private static final String ORG = "com.sodepa.erp.organigramme.infrastructure.entities.";
    private static final String AUT = "com.sodepa.erp.authorisation.infrastructure.entities.";
    private static final String BUD = "com.sodepa.erp.budgetaire.";

    private static final Map<String, EntiteCircuit> ENTITES = new LinkedHashMap<>();

    static {
        speciale(OPERATION, "Opération métier");
        speciale(DOCUMENT_GED, "Document GED");
        speciale(TOUS_TYPES, "Tous les types (circuit par défaut)");

        type("BANQUE", "Banque", "Comptabilité", WorkflowDomaine.COMPTABILITE, CPT + "BanqueEntity");
        type("COMPTE", "Compte comptable", "Comptabilité", WorkflowDomaine.COMPTABILITE, CPT + "CompteEntity");
        type("TIERS", "Tiers", "Comptabilité", WorkflowDomaine.COMPTABILITE, CPT + "TiersEntity");
        type("JOURNAL", "Journal comptable", "Comptabilité", WorkflowDomaine.COMPTABILITE, CPT + "JournalEntity");
        type("IMMOBILISATION", "Immobilisation", "Comptabilité", WorkflowDomaine.COMPTABILITE, CPT + "ImmobilisationEntity");
        type("ECRITURE", "Écriture comptable", "Comptabilité", WorkflowDomaine.COMPTABILITE, CPT + "EcritureEntity");

        type("FOURNISSEUR", "Fournisseur", "Achats", WorkflowDomaine.ACHATS, ACH + "FournisseurEntity");
        type("EXPRESSION_BESOIN", "Expression de besoin", "Achats", WorkflowDomaine.ACHATS, ACH + "ExpressionBesoinEntity");
        type("MARCHE_DOSSIER", "Dossier de marché", "Achats", WorkflowDomaine.ACHATS, ACH + "MarcheDossierEntity");
        type("MARCHE_RECEPTION_PV", "PV de réception", "Achats", WorkflowDomaine.ACHATS, ACH + "MarcheReceptionPvEntity");

        type("EMPLOYE", "Employé", "Ressources humaines", WorkflowDomaine.RH, "com.sodepa.erp.rh.infrastructure.entities.EmployeEntity");
        type("DEROGATION_PERMISSION", "Dérogation de permission", "Ressources humaines", WorkflowDomaine.RH, ORG + "DerogationPermissionEntity");
        type("PAIE_PERIODE", "Période de paie", "Paie", WorkflowDomaine.RH, "com.sodepa.erp.paie.infrastructure.entities.PeriodePaieEntity");
        type("PAIE_VARIABLE", "Variable de paie", "Paie", WorkflowDomaine.RH, "com.sodepa.erp.paie.infrastructure.entities.VariablePaieEntity");

        type("UNITE_ORGANISATIONNELLE", "Unité organisationnelle", "Organigramme", WorkflowDomaine.GOUVERNANCE, ORG + "UniteOrganisationnelleEntity");
        type("POSTE", "Poste", "Organigramme", WorkflowDomaine.GOUVERNANCE, ORG + "PosteEntity");
        type("AFFECTATION_POSTE", "Affectation à un poste", "Organigramme", WorkflowDomaine.GOUVERNANCE, ORG + "AffectationPosteEntity");
        type("DELEGATION_SIGNATURE", "Délégation de signature", "Organigramme", WorkflowDomaine.GOUVERNANCE, ORG + "DelegationPouvoirEntity");

        type("USER", "Compte utilisateur", "Utilisateurs", WorkflowDomaine.GOUVERNANCE, "com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity");
        type("PROFIL_COMPTE", "Profil d'un compte", "Habilitations", WorkflowDomaine.GOUVERNANCE, AUT + "AffectationProfilUtilisateurEntity");
        type("PROFIL_POSTE", "Profil d'un poste", "Habilitations", WorkflowDomaine.GOUVERNANCE, AUT + "ProfilPosteEntity");
        type("PROFIL_FONCTIONNEL", "Profil fonctionnel", "Habilitations", WorkflowDomaine.GOUVERNANCE, AUT + "ProfilFonctionnelEntity");
        type("REGLE_SOD", "Règle de séparation des tâches", "Habilitations", WorkflowDomaine.GOUVERNANCE, AUT + "RegleSodEntity");

        type("REGIE_APPROVISIONNEMENT", "Approvisionnement de régie", "Trésorerie", WorkflowDomaine.FINANCE, "com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieApprovisionnementEntity");
        type("REGIE_DEPENSE", "Dépense de régie", "Trésorerie", WorkflowDomaine.FINANCE, "com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieDepenseEntity");

        type("BOVIN_NAISSANCE", "Naissance de bovin", "Cheptel", WorkflowDomaine.PASTORAL, "com.sodepa.erp.pastoral.infrastructure.entities.PastoralBovinEntity");
        type("HERD_COMPOSITION", "Composition de troupeau", "Cheptel", WorkflowDomaine.PASTORAL, "com.sodepa.erp.pastoral.infrastructure.entities.PastoralHerdCompositionEntity");

        type("BUDGET_EXERCICE", "Exercice budgétaire", "Budget", WorkflowDomaine.BUDGET, BUD + "exercice.infrastructure.entities.ExerciceBudgetaireEntity");
        type("BUDGET_NOMENCLATURE", "Élément de nomenclature budgétaire", "Budget", WorkflowDomaine.BUDGET, BUD + "nomenclature.infrastructure.entities.ElementProgrammatiqueEntity");
        type("BUDGET_STRUCTURE", "Structure budgétaire", "Budget", WorkflowDomaine.BUDGET, BUD + "structure.infrastructure.entities.StructureBudgetaireEntity");
        type("BUDGET_NATURE", "Nature budgétaire", "Budget", WorkflowDomaine.BUDGET, BUD + "nature.infrastructure.entities.NatureBudgetaireEntity");
        type("BUDGET_SOURCE_FINANCEMENT", "Source de financement", "Budget", WorkflowDomaine.BUDGET, BUD + "source.infrastructure.entities.SourceFinancementEntity");
        type("BUDGET_LIGNE", "Ligne budgétaire", "Budget", WorkflowDomaine.BUDGET, BUD + "ligne.infrastructure.entities.LigneBudgetaireEntity");
    }

    private static void speciale(String code, String libelle) {
        ENTITES.put(code, new EntiteCircuit(code, libelle, null, null, null, true));
    }

    private static void type(String code, String libelle, String module, WorkflowDomaine domaine, String classeJpa) {
        ENTITES.put(code, new EntiteCircuit(code, libelle, module, domaine, classeJpa, false));
    }

    private final ObjectProvider<CreateurEntite<?>> createurs;
    private final ObjectProvider<FournisseurReferences> fournisseursReferences;
    private final Map<String, Optional<Class<?>>> classesJpa = new ConcurrentHashMap<>();

    public CatalogueEntitesCircuit(ObjectProvider<CreateurEntite<?>> createurs,
                                   ObjectProvider<FournisseurReferences> fournisseursReferences) {
        this.createurs = createurs;
        this.fournisseursReferences = fournisseursReferences;
    }

    /** Toutes les entités, valeurs particulières en tête. */
    public List<EntiteCircuit> lister() {
        return List.copyOf(ENTITES.values());
    }

    public Optional<EntiteCircuit> trouver(String code) {
        return Optional.ofNullable(code).map(c -> ENTITES.get(normaliser(c)));
    }

    public static String normaliser(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean estSpeciale(String code) {
        EntiteCircuit e = ENTITES.get(normaliser(code));
        return e != null && e.speciale();
    }

    /** Libellé d'une entité du catalogue, ou son code s'il n'y figure pas. */
    public String libelle(String code) {
        return trouver(code).map(EntiteCircuit::libelle).orElse(code);
    }

    /** Une étape peut créer ce type : il figure au catalogue et un module en fournit le créateur. */
    public boolean estCreable(String code) {
        return trouver(code).filter(e -> !e.speciale()).isPresent() && createur(code).isPresent();
    }

    @SuppressWarnings("unchecked")
    public Optional<CreateurEntite<Object>> createur(String type) {
        String code = normaliser(type);
        return createurs.orderedStream()
                .filter(c -> c.type().equalsIgnoreCase(code))
                .findFirst()
                .map(c -> (CreateurEntite<Object>) c);
    }

    public Optional<FournisseurReferences> references(String type) {
        String code = normaliser(type);
        return fournisseursReferences.orderedStream()
                .filter(f -> f.type().equalsIgnoreCase(code))
                .findFirst();
    }

    /** Classe JPA d'un type, si elle est chargée. */
    public Optional<Class<?>> classeJpa(String type) {
        return trouver(type)
                .map(EntiteCircuit::classeJpa)
                .flatMap(nom -> classesJpa.computeIfAbsent(nom, CatalogueEntitesCircuit::charger));
    }

    /** Le type du catalogue dont c'est la classe JPA. */
    public Optional<String> typePourClasse(Class<?> classe) {
        return ENTITES.values().stream()
                .filter(e -> classe.getName().equals(e.classeJpa()))
                .map(EntiteCircuit::code)
                .findFirst();
    }

    private static Optional<Class<?>> charger(String nom) {
        try {
            return Optional.of(Class.forName(nom));
        } catch (ClassNotFoundException | LinkageError e) {
            return Optional.empty();
        }
    }

    /** Codes du catalogue, pour les messages. */
    static String codesConnus() {
        return String.join(", ", Arrays.asList(ENTITES.keySet().toArray(String[]::new)));
    }
}
