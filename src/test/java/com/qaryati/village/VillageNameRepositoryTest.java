package com.qaryati.village;

import com.qaryati.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@Import(PostgresTestConfiguration.class)
@Transactional
class VillageNameRepositoryTest {

    @Autowired
    private VillageRepository villages;

    @Autowired
    private VillageNameRepository names;

    @Test
    void savesNameWithItsVillageAndOptionalFields() {
        Village village = villages.saveAndFlush(
                new Village("قرية اختبار")
        );

        VillageName name = new VillageName(village, "اسم تاريخي للاختبار");
        name.setLanguageCode("ar");
        name.setNameType("HISTORICAL");
        name.setNotes("ملاحظة للاختبار");

        VillageName saved = names.saveAndFlush(name);

        VillageName found = names.findByIdAndVillageId(
                saved.getId(),
                village.getId()
        ).orElseThrow();

        assertNotNull(found.getId());
        assertEquals(village.getId(), found.getVillage().getId());
        assertEquals("اسم تاريخي للاختبار", found.getName());
        assertEquals("ar", found.getLanguageCode());
        assertEquals("HISTORICAL", found.getNameType());
        assertEquals("ملاحظة للاختبار", found.getNotes());
    }

    @Test
    void listsOnlyNamesBelongingToTheRequestedVillage() {
        Village firstVillage = villages.saveAndFlush(
                new Village("قرية الاختبار الأولى")
        );

        Village secondVillage = villages.saveAndFlush(
                new Village("قرية الاختبار الثانية")
        );

        VillageName firstName = names.saveAndFlush(
                new VillageName(firstVillage, "الاسم الأول")
        );

        VillageName secondName = names.saveAndFlush(
                new VillageName(firstVillage, "الاسم الثاني")
        );

        names.saveAndFlush(
                new VillageName(secondVillage, "اسم لقرية ثانية")
        );

        List<VillageName> result =
                names.findByVillageIdOrderByIdAsc(firstVillage.getId());

        assertEquals(
                List.of(firstName.getId(), secondName.getId()),
                result.stream().map(VillageName::getId).toList()
        );

        assertTrue(
                names.findByIdAndVillageId(
                        firstName.getId(),
                        secondVillage.getId()
                ).isEmpty()
        );
    }

    @Test
    void duplicateCheckCanExcludeTheRecordBeingUpdated() {
        Village village = villages.saveAndFlush(
                new Village("قرية اختبار")
        );

        VillageName name = new VillageName(village, "اسم سابق");
        name.setNameType("FORMER");
        VillageName saved = names.saveAndFlush(name);

        assertTrue(
                names.existsByVillageIdAndNameAndNameTypeAndIdNot(
                        village.getId(),
                        "اسم سابق",
                        "FORMER",
                        0L
                )
        );

        assertFalse(
                names.existsByVillageIdAndNameAndNameTypeAndIdNot(
                        village.getId(),
                        "اسم سابق",
                        "FORMER",
                        saved.getId()
                )
        );
    }

    @Test
    void databaseRejectsDuplicateNameAndTypeForTheSameVillage() {
        Village village = villages.saveAndFlush(
                new Village("قرية اختبار")
        );

        VillageName first = new VillageName(village, "اسم مكرر");
        first.setNameType("ALTERNATIVE");
        names.saveAndFlush(first);

        VillageName duplicate = new VillageName(village, "اسم مكرر");
        duplicate.setNameType("ALTERNATIVE");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> names.saveAndFlush(duplicate)
        );
    }
}