package pots;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests pour la feature F3 : Call Waiting (double appel).
 */
class F3CallWaitingTest {

    private FeatureFlags flags;
    private Switchboard switchboard;
    private Phone phoneA;
    private Phone phoneB;
    private Phone phoneC;
    private Phone phoneD;

    @BeforeEach
    void setUp() {
        flags = new FeatureFlags();
        flags.enable(Feature.F3_CW);

        switchboard = new Switchboard(flags);
        phoneA = switchboard.registerPhone("101");
        phoneB = switchboard.registerPhone("102");
        phoneC = switchboard.registerPhone("103");
        phoneD = switchboard.registerPhone("104");
    }

    @Test
    void testFlagDisabled() {
        flags.disable(Feature.F3_CW);
        phoneB.setCallWaitingEnabled(true);

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
        assertFalse(phoneB.hasCallWaitingAlert());

        phoneB.flash();
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testCallWaitingAndFlash() {
        phoneB.setCallWaitingEnabled(true);

        // A et B sont en ligne
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        // C appelle B -> B reçoit l'alerte de double appel
        phoneC.pickUp();
        phoneC.dial("102");
        assertEquals(PhoneState.WAITING_ANSWER, phoneC.getState());
        assertTrue(phoneB.hasCallWaitingAlert());
        assertEquals(PhoneState.CONNECTED, phoneA.getState());

        // B appuie sur FLASH -> A passe en ON_HOLD, B parle avec C
        phoneB.flash();
        assertFalse(phoneB.hasCallWaitingAlert());
        assertEquals(PhoneState.ON_HOLD, phoneA.getState());
        assertEquals("101", switchboard.getHeldPartner("102"));
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals(PhoneState.CONNECTED, phoneC.getState());
        assertEquals("103", switchboard.getConnectedPartner("102"));
        assertNull(switchboard.getConnectedPartner("101"));
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testFlashSwitchBackAndForth() {
        phoneB.setCallWaitingEnabled(true);

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");
        phoneB.flash(); // B <-> C, A en attente

        phoneB.flash(); // B <-> A, C en attente
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals(PhoneState.ON_HOLD, phoneC.getState());
        assertEquals("101", switchboard.getConnectedPartner("102"));
        assertEquals("103", switchboard.getHeldPartner("102"));

        phoneB.flash(); // retour B <-> C, A en attente
        assertEquals(PhoneState.ON_HOLD, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals(PhoneState.CONNECTED, phoneC.getState());
        assertEquals("103", switchboard.getConnectedPartner("102"));
        assertEquals("101", switchboard.getHeldPartner("102"));
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testFourthCallerGetsBusyTone() {
        phoneB.setCallWaitingEnabled(true);

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");

        phoneD.pickUp();
        phoneD.dial("102");
        assertEquals(PhoneState.BUSY_TONE, phoneD.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testWaitingCallerHangsUp() {
        phoneB.setCallWaitingEnabled(true);

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");
        assertTrue(phoneB.hasCallWaitingAlert());

        phoneC.hangUp();
        assertEquals(PhoneState.IDLE, phoneC.getState());
        assertFalse(phoneB.hasCallWaitingAlert());
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testHangUpDuringCallWaiting() {
        phoneB.setCallWaitingEnabled(true);

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");
        phoneB.flash();

        phoneB.hangUp();
        assertEquals(PhoneState.IDLE, phoneB.getState());
        assertEquals(PhoneState.DISCONNECTED, phoneA.getState());
        assertEquals(PhoneState.DISCONNECTED, phoneC.getState());
        assertNull(switchboard.getHeldPartner("102"));
        assertNull(switchboard.getConnectedPartner("102"));
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }
}
