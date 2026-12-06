package com.sodepa.erp.user;

import com.sodepa.erp.rh.infrastructure.entities.*;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Changelog 50.0 sur un vrai PostgreSQL : la nature d'un compte ne change par
 * aucun chemin, un employé ne se lie qu'à un compte de nature EMPLOYE, et ce
 * lien ne change plus une fois posé (US-HAB-001). Ces règles tiennent même
 * hors de JPA.
 */
class NatureCompteIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository users;

    private UtilisateurEntity compte(String username, NatureCompte nature) {
        UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID()).username(username).nom("Nom").prenom("Prénom")
                .email(username + "@it.sodepa.cm").iam(UUID.randomUUID()).actif(true).natureCompte(nature).build();
        em.persist(compte);
        return compte;
    }

    private EmployeEntity employe(String matricule, UtilisateurEntity compte) {
        EmployeEntity employe = EmployeEntity.builder().id(UUID.randomUUID()).matricule(matricule).nom("Mbarga").prenom("Paul")
                .sexe(Sexe.M).dateNaissance(LocalDate.of(1990, 1, 1)).situationMatrimoniale(SituationMatrimoniale.CELIBATAIRE)
                .nombreEnfantsACharge(0).typeContrat(TypeContrat.CDI).dateEmbauche(LocalDate.of(2026, 1, 1))
                .statutActivite(StatutActivite.EN_FONCTION).utilisateur(compte).build();
        em.persist(employe);
        return employe;
    }

    private static String messages(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (Throwable c = t; c != null; c = c.getCause()) {
            sb.append(c.getMessage()).append(" | ");
        }
        return sb.toString();
    }

    @Test
    @DisplayName("la nature d'un compte ne se modifie pas, même en SQL")
    void natureImmuable() {
        UtilisateurEntity ewane = compte("m.ewane", NatureCompte.HORS_EMPLOYE);
        em.flush();

        Exception refus = assertThrows(Exception.class,
                () -> jdbc.update("update utilisateurs set nature_compte = 'EMPLOYE' where id = ?", ewane.getId()));
        assertTrue(messages(refus).contains("La nature d'un compte ne se modifie pas"), messages(refus));
    }

    @Test
    @DisplayName("une nature inconnue est refusée")
    void natureInconnue() {
        UtilisateurEntity ewane = compte("m.ewane2", NatureCompte.HORS_EMPLOYE);
        em.flush();

        Exception refus = assertThrows(Exception.class, () -> jdbc.update(
                "insert into utilisateurs (id, username, nom, prenom, email, iam, actif, mfa_active, nature_compte) "
                        + "values (?, 'x', 'x', 'x', 'x@x.cm', ?, true, false, 'TECHNIQUE')", UUID.randomUUID(), UUID.randomUUID()));
        assertTrue(messages(refus).contains("ck_utilisateurs_nature_compte"), messages(refus));
        assertNotNull(ewane.getId());
    }

    @Test
    @DisplayName("un employé ne se lie pas à un compte hors employé")
    void employeSurCompteHorsEmploye() {
        UtilisateurEntity consultant = compte("consultant.it", NatureCompte.HORS_EMPLOYE);
        employe("IT-0001", consultant);

        Exception refus = assertThrows(Exception.class, () -> em.flush());
        assertTrue(messages(refus).contains("Seul un compte de nature EMPLOYE se lie à un employé"), messages(refus));
    }

    @Test
    @DisplayName("le compte d'un employé ne change pas ; le reste de son dossier, si")
    void compteDeLEmployeFige() {
        UtilisateurEntity paul = compte("paul.it", NatureCompte.EMPLOYE);
        UtilisateurEntity autre = compte("autre.it", NatureCompte.EMPLOYE);
        EmployeEntity dossier = employe("IT-0002", paul);
        em.flush();

        assertEquals(1, jdbc.update("update rh_employes set nom = 'Mbarga Ateba' where id = ?", dossier.getId()));
        Exception refus = assertThrows(Exception.class,
                () -> jdbc.update("update rh_employes set utilisateur_id = ? where id = ?", autre.getId(), dossier.getId()));
        assertTrue(messages(refus).contains("Le compte d'un employé ne change pas"), messages(refus));
    }

    @Test
    @DisplayName("la recherche filtre par nature, ou n'en filtre aucune quand elle est absente")
    void rechercheParNature() {
        compte("recherche.employe", NatureCompte.EMPLOYE);
        compte("recherche.consultant", NatureCompte.HORS_EMPLOYE);
        em.flush();

        Pageable page = PageRequest.of(0, 10);
        assertEquals(List.of("recherche.consultant"), users.searchUsers(null, null, "recherche.", null,
                NatureCompte.HORS_EMPLOYE, page).map(UtilisateurEntity::getUsername).getContent());
        assertEquals(2, users.searchUsers(null, null, "recherche.", null, null, page).getTotalElements());
    }

    @Test
    @DisplayName("les permissions directes et les colonnes résiduelles n'existent plus")
    void colonnesSupprimees() {
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from information_schema.tables where table_name = 'utilisateur_permissions'", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.columns where "
                + "(table_name = 'utilisateurs' and column_name in ('matricule', 'date_expiration')) "
                + "or (table_name = 'rh_employes' and column_name = 'user_id')", Integer.class));
    }
}
