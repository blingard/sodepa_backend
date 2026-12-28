package com.sodepa.erp.budgetaire;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.CategorieConvention;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.Sexe;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.Permissions;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.BudgetaireIntegrationTest.CHEF_BUDGET;
import static com.sodepa.erp.budgetaire.BudgetaireIntegrationTest.MAINTENANT;
import static com.sodepa.erp.budgetaire.BudgetaireIntegrationTest.VALIDATEUR;

/**
 * Le budget du guide, en base : le ranch de Ndokayo, le programme P01 jusqu'à
 * la tâche « achat des vaccins », deux natures (produits vétérinaires, ventes
 * de bovins), les ressources propres, et l'exercice 2027 en préparation.
 *
 * <p>
 * Les référentiels sont écrits directement, comme s'ils avaient franchi le
 * maker-checker : chaque test exerce le circuit de l'objet qu'il vise, pas
 * celui de ses dépendances. Les identifiants sont tirés à chaque instance ;
 * la transaction du test est annulée à la fin.
 * </p>
 *
 * <p>
 * Un test qui valide ses transactions (concurrence, transaction propre du
 * budget) appelle {@link #effacer()} après lui : l'exercice 2027 resterait
 * sinon en base, et gênerait les tests suivants.
 * </p>
 */
public final class JeuBudgetaire {

    public final UUID ndokayo = UUID.randomUUID();
    public final UUID serviceEngagement = UUID.randomUUID();
    public final UUID structureNdokayo = UUID.randomUUID();
    public final UUID exercice2027 = UUID.randomUUID();

    public final UUID programme = UUID.randomUUID();
    public final UUID action = UUID.randomUUID();
    public final UUID campagneVaccination = UUID.randomUUID();
    public final UUID achatVaccins = UUID.randomUUID();
    /** Activité sans tâche : elle porte elle-même ses crédits. */
    public final UUID suiviSanitaire = UUID.randomUUID();

    public final UUID produitsVeterinaires = UUID.randomUUID();
    public final UUID ventesBovins = UUID.randomUUID();
    public final UUID ressourcesPropres = UUID.randomUUID();

    /** Poste d'ordonnateur du ranch de Ndokayo. */
    public final UUID duo = UUID.randomUUID();
    private final List<UUID> comptes = new ArrayList<>();
    private final List<UUID> naturesAjoutees = new ArrayList<>();
    private final List<UUID> elementsAjoutes = new ArrayList<>();
    /** Objets ajoutés au jeu, dans l'ordre d'écriture : effacés en sens inverse. */
    private final List<Ajout> ajouts = new ArrayList<>();

    private record Ajout(Class<?> type, UUID id) {
    }

    private final TestEntityManager em;

    private JeuBudgetaire(TestEntityManager em) {
        this.em = em;
    }

    /** Écrit le jeu complet et vide le cache de premier niveau. */
    public static JeuBudgetaire enBase(TestEntityManager em) {
        JeuBudgetaire jeu = new JeuBudgetaire(em);
        jeu.organigramme();
        jeu.nomenclature();
        jeu.naturesEtSources();
        jeu.exercice();
        em.flush();
        em.clear();
        return jeu;
    }

    /**
     * Passe l'exercice 2027 dans l'état donné, sans circuit ni ouverture des
     * crédits : chaque test exerce l'étape qu'il vise. Hors préparation, il
     * reçoit une résolution du CA ; exécutoire ou clos, une décision
     * exécutoire ; clos, l'auteur de la clôture (contraintes
     * des changelogs 53.0, 54.0 et 89.0).
     */
    public void exerciceA(EtatExercice etat) {
        exerciceA(exercice2027, etat);
    }

    public void exerciceA(UUID id, EtatExercice etat) {
        ExerciceBudgetaireEntity exercice = em.find(ExerciceBudgetaireEntity.class, id);
        if (etat != EtatExercice.EN_PREPARATION && exercice.getResolutionCaReference() == null) {
            approuverSansCircuit(exercice);
        }
        if ((etat == EtatExercice.EXECUTOIRE || etat == EtatExercice.CLOS)
                && exercice.getDecisionExecutoireReference() == null) {
            rendreExecutoireSansOuverture(exercice);
        }
        if (etat == EtatExercice.CLOS) {
            exercice.setClosPar(VALIDATEUR);
            exercice.setClosLe(MAINTENANT);
            exercice.setCreditsAnnules(0L);
        }
        exercice.setEtat(etat);
        em.flush();
        em.clear();
    }

    private void approuverSansCircuit(ExerciceBudgetaireEntity exercice) {
        DocumentGedEntity document = piece("RES-CA-2026-12.pdf", "RESOLUTION_CA", LocalDate.of(2026, 11, 15));
        exercice.setResolutionCaReference("RES-CA-2026-12");
        exercice.setResolutionCaDate(LocalDate.of(2026, 11, 15));
        exercice.setResolutionCaDocumentId(document.getId());
        exercice.setResolutionCaFichier(document.getNomFichier());
        exercice.setApprobationSoumisePar(CHEF_BUDGET);
        exercice.setApprobationSoumiseLe(MAINTENANT);
        exercice.setApprobationValideePar(VALIDATEUR);
        exercice.setApprobationValideeLe(MAINTENANT);
    }

    private void rendreExecutoireSansOuverture(ExerciceBudgetaireEntity exercice) {
        DocumentGedEntity document = piece("DG-2026-087.pdf", "DECISION_EXECUTOIRE", LocalDate.of(2026, 11, 20));
        exercice.setDecisionExecutoireReference("DG-2026-087");
        exercice.setDecisionExecutoireDate(LocalDate.of(2026, 11, 20));
        exercice.setDecisionExecutoireDocumentId(document.getId());
        exercice.setDecisionExecutoireFichier(document.getNomFichier());
        exercice.setRenduExecutoirePar(VALIDATEUR);
        exercice.setRenduExecutoireLe(MAINTENANT);
    }

    /** Pièce de l'exercice dans la GED, telle qu'un archivage la laisserait (sans fichier dans le stockage). */
    private DocumentGedEntity piece(String fichier, String categorie, LocalDate date) {
        DocumentGedEntity document = em.persist(DocumentGedEntity.builder().nomFichier(fichier)
                .tailleOctets(9L).contentType("application/pdf").hashSha256("0".repeat(64))
                .s3Cle("ged/budget_exercice/" + exercice2027 + "/v1_" + fichier).s3Bucket("sodepa-erp-ged")
                .typeEntite("BUDGET_EXERCICE").entiteId(exercice2027).categorieDocumentaire(categorie)
                .numeroVersion(1).dureeConservationAnnees(10).statutCycleVie("ARCHIVE").signeElectroniquement(false)
                .dateUpload(date.atTime(12, 0)).uploadPar("u-1111").build());
        return document;
    }

    /** Ajoute un élément sous un parent existant, tel qu'un maker-checker validé le laisserait. */
    public UUID ajouterElement(String code, NiveauProgrammatique niveau, UUID parent) {
        UUID id = UUID.randomUUID();
        elementsAjoutes.add(id);
        element(id, code, niveau, parent);
        em.flush();
        em.clear();
        return id;
    }

    /**
     * Ligne de 2027 du ranch de Ndokayo, telle qu'un maker-checker validé la
     * laisserait ; sans mouvement.
     */
    public UUID ligne(UUID element, UUID nature, long creditInitial) {
        return ligne(structureNdokayo, element, nature, creditInitial);
    }

    /** Ligne du ranch de Ndokayo sur une autre source que les ressources propres. */
    public UUID ligneFinancee(UUID element, UUID nature, UUID source, long creditInitial) {
        UUID id = ligne(structureNdokayo, element, nature, creditInitial);
        em.find(LigneBudgetaireEntity.class, id).setSourceId(source);
        em.flush();
        em.clear();
        return id;
    }

    /** Ligne de 2027 d'une structure ajoutée au jeu. */
    public UUID ligne(UUID structure, UUID element, UUID nature, long creditInitial) {
        return ligneDe(exercice2027, structure, element, nature, creditInitial);
    }

    /** Autre exercice, avec sa résolution et sa décision s'il est exécutoire ; effacé avec le jeu. */
    public UUID ajouterExercice(int annee, EtatExercice etat) {
        UUID id = UUID.randomUUID();
        ExerciceBudgetaireEntity modele = em.find(ExerciceBudgetaireEntity.class, exercice2027);
        ajouter(id, ExerciceBudgetaireEntity.builder().id(id).annee(annee)
                .dateDebut(LocalDate.of(annee, 1, 1)).dateFin(LocalDate.of(annee, 12, 31))
                .etat(EtatExercice.EN_PREPARATION).creePar(modele.getCreePar()).creeLe(modele.getCreeLe())
                .validePar(modele.getValidePar()).valideLe(modele.getValideLe()).build());
        if (etat != EtatExercice.EN_PREPARATION) {
            exerciceA(id, etat);
        }
        return id;
    }

    public UUID ligneDe(UUID exercice, UUID structure, UUID element, UUID nature, long creditInitial) {
        UUID id = LigneBudgetaireAdapter.identifiantPour(exercice, structure, element, nature);
        em.persist(LigneBudgetaireEntity.builder().id(id).exerciceId(exercice).structureId(structure)
                .elementId(element).natureId(nature)
                .sourceId(nature.equals(produitsVeterinaires) ? ressourcesPropres : null)
                .creditInitial(creditInitial)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
        em.flush();
        em.clear();
        return id;
    }

    // ─── Personnes et unités ────────────────────────────────────────────────

    public UUID ajouterUnite(String code, String intitule, String chemin) {
        UUID id = UUID.randomUUID();
        ajouter(id, UniteOrganisationnelleEntity.builder().id(id).code(code).intitule(intitule)
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION).materializedPath(chemin)
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        return id;
    }

    public UUID ajouterPoste(String code, UUID unite) {
        UUID id = UUID.randomUUID();
        ajouter(id, PosteEntity.builder().id(id).codePoste(code).intitule("Poste " + code)
                .uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, unite))
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT).build());
        return id;
    }

    /** Structure budgétaire au sommet de l'organigramme. */
    public UUID ajouterStructure(String code, String intitule) {
        return ajouterStructure(code, intitule, "/" + code);
    }

    /** Structure budgétaire, avec son unité et son poste d'ordonnateur ; elle est son propre service d'engagement. */
    public UUID ajouterStructure(String code, String intitule, String chemin) {
        UUID unite = ajouterUnite(code, intitule, chemin);
        UUID ordonnateur = ajouterPoste(code + "_ORDO", unite);
        UUID id = UUID.randomUUID();
        ajouter(id, StructureBudgetaireEntity.builder().id(id).uniteId(unite).ordonnateurPosteId(ordonnateur)
                .serviceEngagementUniteId(unite).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
        return id;
    }

    /** Compte d'une personne ; rend l'identifiant à passer à {@code connecteEnUnite}. */
    public String compte(String prenom, String nom) {
        UUID id = UUID.randomUUID();
        String identifiant = (prenom + "." + nom + "." + id.toString().substring(0, 4)).toLowerCase(java.util.Locale.ROOT);
        ajouter(id, UtilisateurEntity.builder().id(id).username(identifiant).prenom(prenom).nom(nom)
                .email(identifiant + "@sodepa.test").iam(UUID.randomUUID()).actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build());
        return id.toString();
    }

    /** Personne qui occupe ce poste depuis 2026, sans fin prévue ; rend son compte. */
    public String titulaire(UUID poste, String prenom, String nom) {
        return titulaire(poste, prenom, nom, LocalDate.of(2026, 1, 1), null);
    }

    public String titulaire(UUID poste, String prenom, String nom, LocalDate debut, LocalDate fin) {
        String compte = compte(prenom, nom);
        UUID employe = UUID.randomUUID();
        ajouter(employe, EmployeEntity.builder().id(employe).matricule("IT-" + employe.toString().substring(0, 8))
                .nom(nom).prenom(prenom).sexe(Sexe.values()[0]).dateNaissance(LocalDate.of(1990, 1, 1))
                .dateEmbauche(LocalDate.of(2020, 1, 1))
                .utilisateur(em.find(UtilisateurEntity.class, UUID.fromString(compte))).build());
        affecter(employe, poste, TypeAffectation.TITULAIRE, debut, fin);
        return compte;
    }

    /** Confie en plus un poste, par intérim, à une personne déjà en poste. */
    public void affecter(String compte, UUID poste) {
        UUID employe = em.getEntityManager().createQuery("select e.id from EmployeEntity e where e.utilisateur.id = :compte",
                UUID.class).setParameter("compte", UUID.fromString(compte)).getSingleResult();
        affecter(employe, poste, TypeAffectation.INTERIMAIRE, LocalDate.of(2026, 1, 1), null);
    }

    private void affecter(UUID employe, UUID poste, TypeAffectation type, LocalDate debut, LocalDate fin) {
        UUID affectation = UUID.randomUUID();
        ajouter(affectation, AffectationPosteEntity.builder().id(affectation)
                .employe(em.find(EmployeEntity.class, employe)).poste(em.find(PosteEntity.class, poste))
                .typeAffectation(type).dateDebut(debut).dateFin(fin)
                .statut(StatutAffectation.ACTIF).build());
    }

    public void delegation(String delegant, String delegataire, Instant debut, Instant fin) {
        UUID id = UUID.randomUUID();
        ajouter(id, DelegationPouvoirEntity.builder().id(id)
                .delegant(em.find(UtilisateurEntity.class, UUID.fromString(delegant)))
                .delegataire(em.find(UtilisateurEntity.class, UUID.fromString(delegataire)))
                .typeDelegation(TypeDelegation.TOTALE).dateDebut(debut).dateFin(fin)
                .statut(StatutDelegation.ACTIVE).build());
    }

    private void ajouter(UUID id, Object entite) {
        em.persist(entite);
        em.flush();
        ajouts.add(new Ajout(entite.getClass(), id));
    }

    /**
     * Efface le jeu et les lignes de l'exercice, dans une transaction ouverte
     * par l'appelant. Le journal des mouvements, immuable, ne se vide que par
     * TRUNCATE, que le déclencheur de RG-BUD-032 ne voit pas.
     */
    public void effacer() {
        var base = em.getEntityManager();
        // CASCADE : les avis, pièces, étapes et versions d'une réallocation partent avec elle.
        base.createNativeQuery("TRUNCATE budget_mouvement, budget_operation, budget_ligne_situation, budget_alerte,"
                + " budget_reallocation, budget_encaissement, budget_ecart_explication, budget_indicateur_valeur,"
                + " budget_rapport, budget_report, budget_compteur_numero CASCADE").executeUpdate();
        base.createQuery("delete from DocumentGedEntity d where d.typeEntite = 'BUDGET_REALLOCATION'").executeUpdate();
        List<UUID> exercices = new ArrayList<>(List.of(exercice2027));
        ajouts.stream().filter(a -> a.type() == ExerciceBudgetaireEntity.class).forEach(a -> exercices.add(a.id()));
        base.createQuery("delete from LigneBudgetaireEntity l where l.exerciceId in :exercices")
                .setParameter("exercices", exercices).executeUpdate();
        exercices.forEach(id -> supprimer(ExerciceBudgetaireEntity.class, id));
        // Les pièces écrites ici et celles qu'un test a archivées par la GED.
        base.createQuery("delete from DocumentGedEntity d where d.entiteId = :exercice")
                .setParameter("exercice", exercice2027).executeUpdate();
        supprimer(SourceFinancementEntity.class, ressourcesPropres);
        supprimer(NatureBudgetaireEntity.class, produitsVeterinaires);
        supprimer(NatureBudgetaireEntity.class, ventesBovins);
        naturesAjoutees.forEach(id -> supprimer(NatureBudgetaireEntity.class, id));
        comptes.forEach(id -> supprimer(CompteEntity.class, id));
        elementsAjoutes.reversed().forEach(id -> supprimer(ElementProgrammatiqueEntity.class, id));
        for (UUID id : List.of(achatVaccins, suiviSanitaire, campagneVaccination, action, programme)) {
            supprimer(ElementProgrammatiqueEntity.class, id);
        }
        ajouts.reversed().forEach(a -> supprimer(a.type(), a.id()));
        ajouts.clear();
        supprimer(StructureBudgetaireEntity.class, structureNdokayo);
        supprimer(PosteEntity.class, duo);
        supprimer(UniteOrganisationnelleEntity.class, serviceEngagement);
        supprimer(UniteOrganisationnelleEntity.class, ndokayo);
        em.flush();
    }

    private void supprimer(Class<?> type, UUID id) {
        Object entite = em.find(type, id);
        if (entite != null) {
            em.remove(entite);
            em.flush();
        }
    }

    private void organigramme() {
        em.persist(UniteOrganisationnelleEntity.builder().id(ndokayo).code("IT_NDOKAYO").intitule("Ranch de Ndokayo")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION).materializedPath("/IT_NDOKAYO")
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        em.persist(UniteOrganisationnelleEntity.builder().id(serviceEngagement).code("IT_CSAFC_NDOKAYO")
                .intitule("CSAFC du ranch de Ndokayo").typeUnite(TypeUniteOrganisationnelle.DIRECTION)
                .materializedPath("/IT_NDOKAYO/IT_CSAFC_NDOKAYO").dateCreation(LocalDate.of(2000, 1, 1)).build());
        em.persist(PosteEntity.builder().id(duo).codePoste("IT_DUO_NDOKAYO").intitule("DUO du ranch de Ndokayo")
                .uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, ndokayo))
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT).build());
        em.persist(StructureBudgetaireEntity.builder().id(structureNdokayo).uniteId(ndokayo).ordonnateurPosteId(duo)
                .serviceEngagementUniteId(serviceEngagement).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
    }

    private void nomenclature() {
        element(programme, "IT-P01", NiveauProgrammatique.PROGRAMME, null);
        element(action, "IT-P01-A01", NiveauProgrammatique.ACTION, programme);
        element(campagneVaccination, "IT-P01-A01-01", NiveauProgrammatique.ACTIVITE, action);
        element(achatVaccins, "IT-P01-A01-01-T01", NiveauProgrammatique.TACHE, campagneVaccination);
        element(suiviSanitaire, "IT-P01-A01-02", NiveauProgrammatique.ACTIVITE, action);
    }

    private void element(UUID id, String code, NiveauProgrammatique niveau, UUID parent) {
        em.persist(ElementProgrammatiqueEntity.builder().id(id).code(code).libelle("Élément " + code).niveau(niveau)
                .parentId(parent).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
    }

    private void naturesEtSources() {
        UUID compte6043 = compteComptable("IT6043", "Produits vétérinaires");
        UUID compte7011 = compteComptable("IT7011", "Ventes de bovins");
        em.persist(NatureBudgetaireEntity.builder().id(produitsVeterinaires).code("IT-6043")
                .libelle("Produits vétérinaires").section(SectionBudgetaire.FONCTIONNEMENT).sens(SensBudgetaire.DEPENSE)
                .compteId(compte6043).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
        em.persist(NatureBudgetaireEntity.builder().id(ventesBovins).code("IT-7011")
                .libelle("Ventes de bovins").section(SectionBudgetaire.PRODUITS).sens(SensBudgetaire.RECETTE)
                .compteId(compte7011).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
        em.persist(SourceFinancementEntity.builder().id(ressourcesPropres).code("IT-RP").libelle("Ressources propres")
                .type(TypeSourceFinancement.RESSOURCES_PROPRES).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
    }

    /** Autre nature de dépense de fonctionnement (salaires, fournitures…), sur son propre compte. */
    public UUID ajouterNature(String code, String libelle) {
        return ajouterNature(code, libelle, SectionBudgetaire.FONCTIONNEMENT);
    }

    public UUID ajouterNature(String code, String libelle, SectionBudgetaire section) {
        UUID id = UUID.randomUUID();
        UUID compte = compteComptable("IT" + code, libelle);
        em.persist(NatureBudgetaireEntity.builder().id(id).code("IT-" + code).libelle(libelle)
                .section(section).sens(SensBudgetaire.DEPENSE).compteId(compte).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
        naturesAjoutees.add(id);
        em.flush();
        return id;
    }

    public UUID ajouterSource(String code, TypeSourceFinancement type) {
        UUID id = UUID.randomUUID();
        ajouter(id, SourceFinancementEntity.builder().id(id).code(code).libelle("Source " + code).type(type).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
        return id;
    }

    /** Rattache au poste un profil qui donne ces habilitations : ses titulaires reçoivent les messages correspondants. */
    public void habiliter(UUID poste, Permissions... permissions) {
        // Ces identifiants sont tirés à l'écriture : une entité qui a déjà le sien serait prise pour détachée.
        ProfilFonctionnelEntity profil = em.persistAndFlush(ProfilFonctionnelEntity.builder()
                .code("IT_PROFIL_" + ajouts.size()).libelle("Profil de test " + ajouts.size())
                .permissions(new HashSet<>(Set.of(permissions))).actif(true).build());
        ajouts.add(new Ajout(ProfilFonctionnelEntity.class, profil.getId()));
        ProfilPosteEntity rattachement = em.persistAndFlush(ProfilPosteEntity.builder().posteId(poste).profil(profil)
                .dateRattachement(MAINTENANT).build());
        ajouts.add(new Ajout(ProfilPosteEntity.class, rattachement.getId()));
    }

    private UUID compteComptable(String code, String intitule) {
        UUID id = UUID.randomUUID();
        comptes.add(id);
        LocalDateTime maintenant = LocalDateTime.of(2026, 11, 30, 10, 0);
        em.persist(CompteEntity.builder().id(id).code(code).intitule(intitule).niveau(4)
                .createdAt(maintenant).updatedAt(maintenant).build());
        return id;
    }

    private void exercice() {
        em.persist(ExerciceBudgetaireEntity.builder().id(exercice2027).annee(2027).etat(EtatExercice.EN_PREPARATION)
                .dateDebut(LocalDate.of(2027, 1, 1)).dateFin(LocalDate.of(2027, 12, 31))
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
    }
}
