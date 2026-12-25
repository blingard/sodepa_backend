package com.sodepa.erp.pastoral;

import com.sodepa.erp.pastoral.application.ReferentielTechniqueMetierService;
import com.sodepa.erp.pastoral.infrastructure.entities.*;
import com.sodepa.erp.pastoral.infrastructure.repo.*;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Référentiel technique (lot 3) : les sites d'exploitation et les autres
 * objets du référentiel s'ouvraient avec CREATE_BOVIN / CREATE_UNITE. Chaque
 * écriture exige désormais sa permission propre, contrôlée dans le service.
 * Les lectures, ouvertes à toute session, exigent VIEW_REFERENTIEL_TECHNIQUE.
 */
@ExtendWith(MockitoExtension.class)
class ReferentielTechniquePermissionsTest {

    @Mock private LocaliteGeographiqueRepository localiteRepository;
    @Mock private SiteExploitationRepository siteRepository;
    @Mock private EspeceAnimaleRepository especeRepository;
    @Mock private RaceAnimaleRepository raceRepository;
    @Mock private CatalogueProduitAnimalRepository produitRepository;
    @Mock private ReferentielSanitaireVeterinaireRepository sanitaireRepository;
    @Mock private ReferentielAbattageTransformationRepository abattageRepository;
    @Mock private UniteMesureRepository uniteMesureRepository;
    @Mock private RegleConversionUniteRepository regleConversionRepository;
    @Mock private UtilsService utilsService;
    @Mock private com.sodepa.erp.share.doublons.GenerateurDeCodes codes;

    private ReferentielTechniqueMetierService service;

    @BeforeEach
    void preparer() {
        service = new ReferentielTechniqueMetierService(localiteRepository, siteRepository, especeRepository,
                raceRepository, produitRepository, sanitaireRepository, abattageRepository, uniteMesureRepository,
                regleConversionRepository, utilsService);
        service.setCodes(codes);
        lenient().when(codes.attribuer(anyString(), anyString(), any())).thenAnswer(inv -> inv.getArgument(0) + "-2026-0001");
    }

    @Test
    @DisplayName("sans CREATE_REFERENTIEL_TECHNIQUE, aucun des huit objets ne s'enregistre")
    void huitCreationsRefusees() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.CREATE_REFERENTIEL_TECHNIQUE);
        List<Executable> creations = List.of(
                () -> service.creerLocalite(new LocaliteGeographiqueEntity()),
                () -> service.creerEspece(new EspeceAnimaleEntity()),
                () -> service.creerRace(new RaceAnimaleEntity()),
                () -> service.creerProduit(new CatalogueProduitAnimalEntity()),
                () -> service.creerElementSanitaire(new ReferentielSanitaireVeterinaireEntity()),
                () -> service.creerNormeAbattage(new ReferentielAbattageTransformationEntity()),
                () -> service.creerUniteMesure(new UniteMesureEntity()),
                () -> service.creerRegleConversion(new RegleConversionUniteEntity()));
        for (Executable creation : creations) {
            assertThrows(AccesRefuseException.class, creation);
        }
        verify(utilsService, times(8)).hasPermission(Permissions.CREATE_REFERENTIEL_TECHNIQUE);
        verifyNoInteractions(localiteRepository, especeRepository, raceRepository, produitRepository,
                sanitaireRepository, abattageRepository, uniteMesureRepository, regleConversionRepository);
    }

    @Test
    @DisplayName("sans VIEW_REFERENTIEL_TECHNIQUE, aucune des onze lectures ne touche aux données")
    void onzeLecturesRefusees() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.VIEW_REFERENTIEL_TECHNIQUE);
        List<Executable> lectures = List.of(
                () -> service.listerLocalites(),
                () -> service.listerSitesActifs(),
                () -> service.listerSitesParStatutValidation("VALIDE_CENTRAL"),
                () -> service.listerEspeces(),
                () -> service.listerRaces("BOVIN"),
                () -> service.listerProduits(),
                () -> service.listerElementsSanitaires(null),
                () -> service.listerNormesAbattage(null),
                () -> service.listerUnitesMesure(),
                () -> service.listerReglesConversion(),
                () -> service.convertirQuantite(java.math.BigDecimal.ONE, "KG", "T"));
        for (Executable lecture : lectures) {
            assertThrows(AccesRefuseException.class, lecture);
        }
        verify(utilsService, times(11)).hasPermission(Permissions.VIEW_REFERENTIEL_TECHNIQUE);
        verifyNoInteractions(localiteRepository, siteRepository, especeRepository, raceRepository, produitRepository,
                sanitaireRepository, abattageRepository, uniteMesureRepository, regleConversionRepository);
    }

    @Test
    @DisplayName("avec la permission, la localité s'enregistre sous le code attribué, jamais sous celui envoyé")
    void creationAcceptee() {
        LocaliteGeographiqueEntity ndokayo = new LocaliteGeographiqueEntity();
        ndokayo.setCode("NDOKAYO");
        when(localiteRepository.save(ndokayo)).thenReturn(ndokayo);

        assertSame(ndokayo, service.creerLocalite(ndokayo));
        assertEquals("LG-2026-0001", ndokayo.getCode());
        verify(utilsService).hasPermission(Permissions.CREATE_REFERENTIEL_TECHNIQUE);
    }

    @Test
    @DisplayName("sans CREATE_SITE_EXPLOITATION, aucun site ne se propose")
    void siteRefuse() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.CREATE_SITE_EXPLOITATION);
        assertThrows(AccesRefuseException.class, () -> service.proposerOuCreerSite(site(false)));
        verifyNoInteractions(siteRepository);
    }

    @Test
    @DisplayName("sans le droit de valider, un site demandé « déjà validé » reste une proposition inactive")
    void siteForceEnProposition() {
        when(utilsService.detientUnePermission(Permissions.VALIDATE_SITE_EXPLOITATION)).thenReturn(false);
        when(siteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SiteExploitationEntity enregistre = service.proposerOuCreerSite(site(false));

        assertEquals("PROPOSE_LOCALEMENT", enregistre.getStatutValidation());
        assertTrue(enregistre.isProposeParUniteLocale());
        assertFalse(enregistre.isActif());
    }

    @Test
    @DisplayName("qui peut valider crée directement un site validé et actif")
    void siteValideDirectement() {
        when(utilsService.detientUnePermission(Permissions.VALIDATE_SITE_EXPLOITATION)).thenReturn(true);
        when(siteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SiteExploitationEntity enregistre = service.proposerOuCreerSite(site(false));

        assertEquals("VALIDE_CENTRAL", enregistre.getStatutValidation());
        assertTrue(enregistre.isActif());
    }

    @Test
    @DisplayName("une proposition locale reste une proposition, même pour qui peut valider")
    void propositionLocale() {
        when(siteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SiteExploitationEntity enregistre = service.proposerOuCreerSite(site(true));

        assertEquals("PROPOSE_LOCALEMENT", enregistre.getStatutValidation());
        assertFalse(enregistre.isActif());
    }

    @Test
    @DisplayName("sans VALIDATE_SITE_EXPLOITATION, la validation centrale est refusée")
    void validationRefusee() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.VALIDATE_SITE_EXPLOITATION);
        assertThrows(AccesRefuseException.class, () -> service.validerSiteCentral(UUID.randomUUID()));
        verifyNoInteractions(siteRepository);
    }

    @Test
    @DisplayName("avec la permission, la validation active le site")
    void validationAcceptee() {
        SiteExploitationEntity propose = site(true);
        propose.setStatutValidation("PROPOSE_LOCALEMENT");
        UUID id = UUID.randomUUID();
        when(siteRepository.findById(id)).thenReturn(Optional.of(propose));
        when(siteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SiteExploitationEntity valide = service.validerSiteCentral(id);

        assertEquals("VALIDE_CENTRAL", valide.getStatutValidation());
        assertTrue(valide.isActif());
    }

    private static SiteExploitationEntity site(boolean proposeParUniteLocale) {
        SiteExploitationEntity site = new SiteExploitationEntity();
        site.setCode("SITE_NDOKAYO");
        site.setCodeLocalite("NDOKAYO");
        site.setProposeParUniteLocale(proposeParUniteLocale);
        return site;
    }
}
