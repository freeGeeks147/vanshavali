package com.vanshavali.core

import com.vanshavali.core.io.BackupCodec
import com.vanshavali.core.io.BackupFormatException
import com.vanshavali.core.io.FamilyBackup
import com.vanshavali.core.io.GedcomExporter
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IoTest {
    @Test fun datesTithiAndPhoneSurviveBackupAndExport() {
        val dada = Person(1, "Ramesh", isLiving = false, deathYear = 2010, deathMonth = 9, deathDay = 30,
            deathTithi = com.vanshavali.core.model.HinduDate(6, com.vanshavali.core.model.Paksha.KRISHNA, 9))
        val me = Person(2, "Anshu", fatherId = 1, phone = "+919900000000", birthYear = 1990, birthMonth = 3, birthDay = 5)
        val backup = FamilyBackup(persons = listOf(dada, me), marriages = listOf(Marriage(5, 1, 2, 1980, 2, 14)))
        assertEquals(backup.persons, BackupCodec.decode(BackupCodec.encode(backup)).persons)
        assertEquals(backup.marriages, BackupCodec.decode(BackupCodec.encode(backup)).marriages)
        val ged = GedcomExporter.export(com.vanshavali.core.graph.FamilyGraph(backup.persons, backup.marriages))
        assertTrue("1 BIRT\n2 DATE 5 MAR 1990" in ged)
        assertTrue("1 DEAT\n2 DATE 30 SEP 2010\n1 _TITHI 6K9" in ged)
        assertTrue("2 DATE 14 FEB 1980" in ged)
        assertFalse("+919900000000" in ged)
    }

    @Test fun backupRoundTrip() {
        val backup = FamilyBackup(persons = SampleFamily.persons, marriages = SampleFamily.marriages)
        val decoded = BackupCodec.decode(BackupCodec.encode(backup))
        assertEquals(SampleFamily.persons, decoded.persons)
        assertEquals(SampleFamily.marriages, decoded.marriages)
    }

    @Test fun backupIsCleanedAndValidated() {
        val text = """{"format":"vanshavali-backup","version":1,"futureField":true,
            "persons":[{"id":1,"givenName":"A","fatherId":42},{"id":2,"givenName":"B"}],
            "marriages":[{"id":1,"partner1Id":1,"partner2Id":77},{"id":2,"partner1Id":1,"partner2Id":2}]}"""
        val b = BackupCodec.decode(text)
        assertNull(b.persons[0].fatherId)
        assertEquals(1, b.marriages.size)
        assertFailsWith<BackupFormatException> { BackupCodec.decode("hello") }
        assertFailsWith<BackupFormatException> { BackupCodec.decode("""{"format":"other","persons":[],"marriages":[]}""") }
    }

    @Test fun renumberKeepsLinks() {
        val b = FamilyBackup(
            persons = listOf(Person(5, "Father"), Person(9, "Child", fatherId = 5)),
            marriages = listOf(Marriage(3, 9, 5)),
        )
        val r = BackupCodec.renumber(b, firstPersonId = 100, firstMarriageId = 50)
        assertEquals(listOf(100L, 101L), r.persons.map { it.id })
        assertEquals(100L, r.persons[1].fatherId)
        assertEquals(Marriage(50, 100, 101), r.marriages.single())
    }

    @Test fun gedcom() {
        val ged = GedcomExporter.export(SampleFamily.graph())
        assertTrue(ged.startsWith("0 HEAD\n"))
        assertTrue(ged.trimEnd().endsWith("0 TRLR"))
        assertTrue("1 NAME Ramprasad /Sharma/" in ged)
        assertTrue("1 _GOTRA Kashyap" in ged)
        assertTrue("1 DEAT\n2 DATE 1995" in ged)
        // The marriage is stored as (Geeta, Vinod) after normalising ids; the man must still be HUSB.
        val vinodFam = Regex("0 @(F\\d+)@ FAM\n1 HUSB @I8@\n1 WIFE @I5@").find(ged)
        assertTrue(vinodFam != null, ged)
        // Amit and Neha are both children of Suresh & Sunita's family.
        val fam = Regex("0 @F\\d+@ FAM\n1 HUSB @I3@\n1 WIFE @I6@\n1 CHIL @I9@\n1 CHIL @I10@\n1 MARR\n2 DATE 1973").find(ged)
        assertTrue(fam != null, ged)
        // Vikas has a father but no recorded mother: a one-parent family is created.
        assertTrue(Regex("1 HUSB @I15@\n1 CHIL @I16@").containsMatchIn(ged))
    }

    @Test fun gedcomHidesLivingPeopleWhenAsked() {
        val ged = GedcomExporter.export(SampleFamily.graph(), privatizeLiving = true)
        assertFalse("Amit" in ged)
        assertTrue("Ramprasad" in ged) // deceased people stay visible
    }
}
