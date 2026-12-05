package com.sodepa.erp.workflow.application;

import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * Une demande maker-checker ne se tranche que par la route de son type. Les
 * décisions ouvraient la demande par son seul identifiant : la permission de
 * décider sur un type (une dépense de régie, un tiers…) permettait de valider
 * ou rejeter la demande de n'importe quel autre domaine.
 */
@ExtendWith(MockitoExtension.class)
class DecisionsParTypeTest {

    /**
     * Seul appel admis sans type : le ticket du contrat, que le service a lui-même
     * enregistré, jamais un identifiant reçu dans la requête.
     */
    private static final List<String> SANS_TYPE_ADMIS = List.of(
            "rh/application/RhService.java : workflowService.findById(contrat.getMakerCheckerTicketId())");

    @Mock
    private MakerCheckerRequestJpaRepo demandes;

    @InjectMocks
    private WorkflowService workflowService;

    @Test
    @DisplayName("une demande d'un autre type est introuvable")
    void demandeDUnAutreTypeIntrouvable() {
        UUID id = UUID.randomUUID();
        when(demandes.findById(id)).thenReturn(Optional.of(demande(id, MakerCheckerEntityName.TIERS)));

        assertThrows(RessourceIntrouvableException.class,
                () -> workflowService.findById(id, MakerCheckerEntityName.REGIE_DEPENSE));
    }

    @Test
    @DisplayName("une demande du type attendu est rendue")
    void demandeDuTypeAttenduRendue() {
        UUID id = UUID.randomUUID();
        when(demandes.findById(id)).thenReturn(Optional.of(demande(id, MakerCheckerEntityName.REGIE_DEPENSE)));

        MakerCheckerOutput sortie = workflowService.findById(id, MakerCheckerEntityName.REGIE_DEPENSE);

        assertEquals(id, sortie.id());
        assertEquals(MakerCheckerEntityName.REGIE_DEPENSE, sortie.entityName());
    }

    @Test
    @DisplayName("chaque décision ouvre la demande avec le type de sa route")
    void chaqueDecisionOuvreLaDemandeAvecSonType() throws IOException {
        Path sources = Path.of("src/main/java/com/sodepa/erp");
        Pattern appel = Pattern.compile("workflowService\\.findById\\(([^;]*)\\);");
        List<String> sansType = new ArrayList<>();
        try (Stream<Path> fichiers = Files.walk(sources)) {
            for (Path f : fichiers.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher m = appel.matcher(Files.readString(f));
                while (m.find()) {
                    if (!m.group(1).contains(",")) {
                        String rel = sources.relativize(f).toString().replace('\\', '/');
                        sansType.add(rel + " : workflowService.findById(" + m.group(1) + ")");
                    }
                }
            }
        }
        assertEquals(SANS_TYPE_ADMIS, sansType);
    }

    private static MakerCheckerRequestEntity demande(UUID id, MakerCheckerEntityName type) {
        MakerCheckerRequestEntity demande = new MakerCheckerRequestEntity();
        demande.setId(id);
        demande.setEntityName(type);
        demande.setMakerId("SYSTEM");
        demande.setStatus(MakerCheckerStatus.PENDING);
        return demande;
    }
}
