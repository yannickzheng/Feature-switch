package pots;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests unitaires de {@link Phone}, méthode par méthode.
 * Le téléphone délègue ses actions au central : on utilise un vrai {@link Switchboard}.
 */
class PhoneTest {

    private FeatureFlags flags;
    private Switchboard switchboard;
    private Phone phoneA;
    private Phone phoneB;

    @BeforeEach
    void setUp() {
        flags = new FeatureFlags();
        switchboard = new Switchboard(flags);
        phoneA = switchboard.registerPhone("101");
        phoneB = switchboard.registerPhone("102");
    }

    @Test
    @DisplayName("Un nouveau téléphone est IDLE, sans renvoi ni double appel")
    void testInitialValues() {
        assertEquals("101", phoneA.getNumber());
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertNull(phoneA.getForwardOnBusyNumber());
        assertFalse(phoneA.isCallWaitingEnabled());
        assertFalse(phoneA.hasCallWaitingAlert());
    }

    @Test
    @DisplayName("pickUp() passe par le central : IDLE -> DIAL_TONE")
    void testPickUp() {
        phoneA.pickUp();
        assertEquals(PhoneState.DIAL_TONE, phoneA.getState());
    }

    @Test
    @DisplayName("dial() passe par le central : la cible sonne")
    void testDial() {
        phoneA.pickUp();
        phoneA.dial("102");

        assertEquals(PhoneState.WAITING_ANSWER, phoneA.getState());
        assertEquals(PhoneState.RINGING, phoneB.getState());
    }

    @Test
    @DisplayName("hangUp() passe par le central : retour à IDLE")
    void testHangUp() {
        phoneA.pickUp();
        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());
    }

    @Test
    @DisplayName("flash() sans F3 ne change rien")
    void testFlashWithoutF3() {
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneB.flash();

        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
    }

    @Test
    @DisplayName("Réglage du renvoi sur occupation (F2)")
    void testForwardOnBusyNumber() {
        phoneA.setForwardOnBusyNumber("102");
        assertEquals("102", phoneA.getForwardOnBusyNumber());

        phoneA.setForwardOnBusyNumber(null);
        assertNull(phoneA.getForwardOnBusyNumber());
    }

    @Test
    @DisplayName("Réglage du double appel (F3)")
    void testCallWaitingEnabled() {
        phoneA.setCallWaitingEnabled(true);
        assertTrue(phoneA.isCallWaitingEnabled());

        phoneA.setCallWaitingEnabled(false);
        assertFalse(phoneA.isCallWaitingEnabled());
    }

    @Test
    @DisplayName("Le signal de double appel est posé par le central")
    void testCallWaitingAlert() {
        flags.enable(Feature.F3_CW);
        phoneB.setCallWaitingEnabled(true);
        Phone phoneC = switchboard.registerPhone("103");

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();
        phoneC.pickUp();
        phoneC.dial("102");

        assertTrue(phoneB.hasCallWaitingAlert());
    }

    @Test
    @DisplayName("Un téléphone non enregistré au central est refusé")
    void testUnregisteredPhone() {
        Phone stranger = new Phone("999", switchboard);

        assertThrows(IllegalArgumentException.class, stranger::pickUp);
        assertThrows(IllegalArgumentException.class, () -> stranger.dial("101"));
        assertThrows(IllegalArgumentException.class, stranger::hangUp);
        assertThrows(IllegalArgumentException.class, stranger::flash);
    }

    @Test
    @DisplayName("toString() affiche le numéro et l'état")
    void testToString() {
        assertEquals("Phone(101, IDLE)", phoneA.toString());

        phoneA.pickUp();
        assertEquals("Phone(101, DIAL_TONE)", phoneA.toString());
    }
}
