package com.sodepa.erp.rh;

import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.rh.infrastructure.entities.ContratTravailEntity;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.GrilleSalarialeEntity;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.repo.ContratTravailRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.rh.presentation.responses.ContratTravailResponse;
import com.sodepa.erp.rh.presentation.responses.EmployeChoixResponse;
import com.sodepa.erp.rh.presentation.responses.EmployeResponse;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Le salaire et le RIB d'un employé se lisent dans son dossier, jamais dans une liste. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ListesSansSalaireTest {

    private static final BigDecimal SALAIRE = new BigDecimal("391535");

    @Mock
    private UtilsService utilsService;
    @Mock
    private EmployeRepository employes;
    @Mock
    private ContratTravailRepository contrats;
    @Mock
    private WorkflowStateService etats;
    @Mock
    private PostesOccupes postesOccupes;

    @InjectMocks
    private RhService rh;

    private EmployeEntity amina;

    @BeforeEach
    void preparer() {
        GrilleSalarialeEntity grille = new GrilleSalarialeEntity();
        grille.setCategorie(12);
        grille.setSalaireBase(SALAIRE);
        grille.setTauxHoraire(BigDecimal.TEN);
        amina = employe("Bello", "Amina", "MAT-0002");
        amina.setGrilleSalariale(grille);
        amina.setCompteBancaireRib("10005 00001 12345678901 23");
        amina.setBanqueNom("Afriland");
        amina.setNumeroCnps("01-12345678-A");
        EmployeEntity zoe = employe("Abena", "Zoe", "MAT-0001");

        PosteEntity poste = new PosteEntity();
        poste.setId(UUID.randomUUID());
        poste.setIntitule("Chef de ranch");
        when(employes.findAll()).thenReturn(List.of(zoe, amina));
        when(employes.findByStatutActivite(StatutActivite.EN_FONCTION)).thenReturn(List.of(amina));
        when(employes.findById(amina.getId())).thenReturn(Optional.of(amina));
        when(postesOccupes.postesActuels(any())).thenReturn(Map.of(amina.getId(), poste));
        when(postesOccupes.posteActuel(any())).thenReturn(Optional.of(poste));
        when(contrats.findFirstByEmployeIdOrderByDateCreationDesc(any())).thenReturn(Optional.empty());
        when(etats.findActiveInstancesByEntityUuid(any())).thenReturn(Map.of());
        when(etats.findActiveInstanceForEntity(any(), any(UUID.class))).thenReturn(Optional.empty());
    }

    @Test
    @DisplayName("la liste du personnel tait salaire, banque, RIB et CNPS ; le dossier les garde")
    void listeDuPersonnel() {
        assertThat(rh.listerEmployes(null, null, null)).hasSize(2).allSatisfy(e -> {
            assertThat(e.getSalaireBase()).isNull();
            assertThat(e.getTauxHoraire()).isNull();
            assertThat(e.getCompteBancaireRib()).isNull();
            assertThat(e.getBanqueNom()).isNull();
            assertThat(e.getNumeroCnps()).isNull();
        });
        EmployeResponse dossier = rh.getEmployeById(amina.getId());
        assertThat(dossier.getSalaireBase()).isEqualByComparingTo(SALAIRE);
        assertThat(dossier.getCompteBancaireRib()).isNotBlank();
        assertThat(dossier.getNumeroCnps()).isNotBlank();
    }

    @Test
    @DisplayName("la liste des contrats tait le salaire ; le contrat le garde")
    void listeDesContrats() {
        ContratTravailEntity contrat = new ContratTravailEntity();
        contrat.setId(UUID.randomUUID());
        contrat.setEmploye(amina);
        contrat.setSalaireBase(SALAIRE);
        when(contrats.findAll()).thenReturn(List.of(contrat));
        when(contrats.findById(contrat.getId())).thenReturn(Optional.of(contrat));

        assertThat(rh.listerContrats(null, null)).hasSize(1)
                .extracting(ContratTravailResponse::getSalaireBase).containsOnlyNulls();
        assertThat(rh.getContratById(contrat.getId()).getSalaireBase()).isEqualByComparingTo(SALAIRE);
    }

    @Test
    @DisplayName("choisir un employé ne montre que son identité professionnelle")
    void choisirUnEmploye() {
        assertThat(Arrays.stream(EmployeChoixResponse.class.getRecordComponents()).map(RecordComponent::getName))
                .containsExactly("id", "utilisateurId", "matricule", "nomComplet", "posteId", "posteIntitule",
                        "uniteId", "uniteIntitule");

        assertThat(rh.employesAAffecter()).isEqualTo(rh.employesAReclasser()).singleElement().satisfies(e -> {
            assertThat(e.id()).isEqualTo(amina.getId());
            assertThat(e.nomComplet()).isEqualTo("Amina Bello");
            assertThat(e.posteIntitule()).isEqualTo("Chef de ranch");
        });
    }

    private static EmployeEntity employe(String nom, String prenom, String matricule) {
        EmployeEntity employe = new EmployeEntity();
        employe.setId(UUID.randomUUID());
        employe.setNom(nom);
        employe.setPrenom(prenom);
        employe.setMatricule(matricule);
        employe.setStatutActivite(StatutActivite.EN_FONCTION);
        return employe;
    }
}
