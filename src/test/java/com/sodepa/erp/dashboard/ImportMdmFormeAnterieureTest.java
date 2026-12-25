package com.sodepa.erp.dashboard;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.dashboard.application.GouvernanceMdmService;
import com.sodepa.erp.dashboard.application.ImportFichesMdm;
import com.sodepa.erp.dashboard.application.ImportFichesMdmFormeAnterieure;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.workflow.application.operations.CatalogueOperations;
import com.sodepa.erp.workflow.application.operations.FormeAnterieureOperation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

/**
 * Import MDM : les demandes {@code MDM_IMPORT} soumises avant le lot 5
 * (trois arguments : famille, lignes, auteur) se rejouent comme les
 * nouvelles (un {@link ImportFichesMdm}).
 */
class ImportMdmFormeAnterieureTest {

    private final ApplicationContext contexte = mock(ApplicationContext.class);
    private final GouvernanceMdmService service = mock(GouvernanceMdmService.class);
    private final ObjectMapper json = new ObjectMapper();
    private CatalogueOperations catalogue;

    private final List<Map<String, String>> lignes = List.of(
            Map.of("codeFiche", "STE-0001", "libelle", "Ranch de Ndokayo"),
            Map.of("libelle", "Ranch de Ngaoundéré", "codeUnitePerimetre", "DPA"));

    @BeforeEach
    void preparer() {
        when(contexte.getBeanDefinitionNames()).thenReturn(new String[]{"gouvernanceMdmService"});
        doReturn(GouvernanceMdmService.class).when(contexte).getType("gouvernanceMdmService");
        when(contexte.getBean("gouvernanceMdmService")).thenReturn(service);
        when(contexte.getBeansOfType(FormeAnterieureOperation.class))
                .thenReturn(Map.of("importFichesMdmFormeAnterieure", new ImportFichesMdmFormeAnterieure()));
        catalogue = new CatalogueOperations(contexte, json, mock(MakerCheckerRequestJpaRepo.class),
                mock(PlatformTransactionManager.class));
        catalogue.inscrire();
    }

    private ImportFichesMdm executer(List<?> arguments) {
        MakerCheckerRequestEntity demande = new MakerCheckerRequestEntity();
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put("operation", "MDM_IMPORT");
        charge.put("libelle", "Import en masse de fiches de référentiel");
        charge.put("arguments", json.convertValue(arguments, List.class));
        demande.setPayload(charge);
        catalogue.executer(demande);
        ArgumentCaptor<ImportFichesMdm> recue = ArgumentCaptor.forClass(ImportFichesMdm.class);
        verify(service).importerFichesEnMasse(recue.capture());
        return recue.getValue();
    }

    @Test
    @DisplayName("ancienne forme (famille, lignes, auteur) : rejouée en ImportFichesMdm, sans motif")
    void ancienneForme() {
        ImportFichesMdm recu = executer(List.of("SITE", lignes, "import.operator"));
        assertThat(recu).isEqualTo(new ImportFichesMdm("SITE", lignes, "import.operator", null));
    }

    @Test
    @DisplayName("forme actuelle : rejouée telle quelle, motif compris")
    void formeActuelle() {
        ImportFichesMdm demande = new ImportFichesMdm("SITE", lignes, "jdupont", "Homonymes vérifiés");
        assertThat(executer(List.of(demande))).isEqualTo(demande);
    }

    @Test
    @DisplayName("une autre forme, inconnue, ne s'exécute pas : la demande ne peut qu'être rejetée")
    void formeInconnue() {
        MakerCheckerRequestEntity demande = new MakerCheckerRequestEntity();
        demande.setPayload(Map.of("operation", "MDM_IMPORT", "arguments", List.of("SITE", lignes)));
        assertThatThrownBy(() -> catalogue.executer(demande)).isInstanceOfSatisfying(ConflitMetierException.class,
                e -> assertThat(e.getCode()).isEqualTo("OPERATION_MODIFIEE"));
        verify(service, never()).importerFichesEnMasse(any());
    }
}
