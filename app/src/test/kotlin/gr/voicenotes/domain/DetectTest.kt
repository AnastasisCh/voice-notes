package gr.voicenotes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetectTest {
    private fun time(text: String) = findTime(text)?.value?.label()

    @Test fun `finds spoken and written times`() {
        assertEquals("11:00", time("Στις έντεκα να ελέγξω το Key Vault"))
        assertEquals("11:00", time("Να ελέγξω το Key Vault στις 11"))
        assertEquals("11:31", time("Κλήση στις 11:31"))
        assertEquals("11:30", time("Κλήση στις 11.30."))
        assertEquals("11:30", time("Συνάντηση στις έντεκα και μισή"))
        assertEquals("19:30", time("Προπόνηση στις εφτάμισι το απόγευμα"))
        assertEquals("16:30", time("Στις τεσσερισήμισι ραντεβού"))
        assertEquals("11:45", time("Στις 12 παρά τέταρτο"))
        assertEquals("12:45", time("Στη μία παρά τέταρτο το μεσημέρι"))
        assertEquals("10:25", time("Στις δέκα και είκοσι πέντε"))
        assertEquals("11:00", time("gym κατά τις 11"))
        assertEquals("00:30", time("Πτήση στις 0:30"))
    }

    @Test fun `understands parts of the day`() {
        assertEquals("17:00", time("Στις πέντε καφές με τη Μαρία"))
        assertEquals("05:00", time("Στις πέντε το πρωί φεύγω"))
        assertEquals("22:00", time("Στις δέκα το βράδυ ταινία"))
        assertEquals("02:00", time("Τα reports φεύγουν στις δύο το βράδυ"))
        assertEquals("23:59", time("Στις δώδεκα το βράδυ"))
        assertEquals("13:00", time("Στη μία το μεσημέρι φαγητό"))
        assertEquals("13:00", time("Στη μία φαγητό"))
    }

    @Test fun `does not take dates, places and amounts for times`() {
        assertNull(time("Στις 5 Μαΐου έχω εξετάσεις"))
        assertNull(time("Στις 5 του μήνα πληρώνομαι"))
        assertNull(time("Στις 25/12 κλειστά"))
        assertNull(time("Να πάω στη δουλειά με 2 φακέλους"))
        assertNull(time("Στις 2026 προτάσεις"))
        assertNull(time("Στις 45 σελίδες"))
        assertEquals("18:00", time("Στις 5 Μαΐου στις έξι"))
    }

    @Test fun `quotes the original words`() {
        assertEquals("στις έντεκα και μισή", findTime("Αύριο Στις Έντεκα και μισή, κλήση")!!.because)
    }

    @Test fun `a note is something the person called a note`() {
        assertEquals(Found(Kind.NOTE, "σημείωση"), findKind("Σημείωση: η παρουσίαση πάει καλά"))
        assertEquals(Kind.NOTE, findKind("Αρχιτεκτονική ΑΠΟΦΑΣΗ, πάμε με Event Hub")!!.value)
        assertNull(findKind("Να πάρω γάλα"))
        assertNull(findKind("Να μαζέψω τις σημειώσεις"))
    }

    @Test fun `drops what whisper invents in silence`() {
        assertEquals("", cleanTranscript(" Υπότιτλοι AUTHORWAVE"))
        assertEquals("", cleanTranscript(" ... "))
        assertEquals("Να πάρω γάλα.", cleanTranscript("  Να πάρω\n γάλα. "))
        assertEquals("Μαΐου", cleanTranscript("Μαι\u0308\u0301ου"))
    }
}
