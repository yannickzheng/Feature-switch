package pots;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests de base du système POTS (tous les feature toggles désactivés).
 */
class PotsTest {

    private Switchboard switchboard;
    private Phone phoneA;
    private Phone phoneB;
    private Phone phoneC;

    @BeforeEach
    void setUp() {
        FeatureFlags flags = new FeatureFlags();
        switchboard = new Switchboard(flags);
        phoneA = switchboard.registerPhone("101");
        phoneB = switchboard.registerPhone("102");
        phoneC = switchboard.registerPhone("103");
    }

    @Test
    void testInitialState() {
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertEquals(PhoneState.IDLE, phoneB.getState());
        assertEquals(PhoneState.IDLE, phoneC.getState());
    }

    @Test
    void testNormalCall() {
        phoneA.pickUp();
        assertEquals(PhoneState.DIAL_TONE, phoneA.getState());

        phoneA.dial("102");
        assertEquals(PhoneState.WAITING_ANSWER, phoneA.getState());
        assertEquals(PhoneState.RINGING, phoneB.getState());

        phoneB.pickUp();
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals("102", switchboard.getConnectedPartner("101"));
        assertEquals("101", switchboard.getConnectedPartner("102"));
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC);

        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertEquals(PhoneState.DISCONNECTED, phoneB.getState());
        assertNull(switchboard.getConnectedPartner("101"));
        assertNull(switchboard.getConnectedPartner("102"));

        phoneB.hangUp();
        assertEquals(PhoneState.IDLE, phoneB.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC);
    }

    @Test
    void testCallerHangsUpWhileRinging() {
        phoneA.pickUp();
        phoneA.dial("102");
        assertEquals(PhoneState.RINGING, phoneB.getState());

        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertEquals(PhoneState.IDLE, phoneB.getState());
    }

    @Test
    void testCallBusyPhone() {
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC);
    }

    @Test
    void testHangUpReturnsToIdle() {
        phoneA.pickUp();
        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());

        phoneB.pickUp();
        phoneA.pickUp();
        phoneA.dial("102");
        assertEquals(PhoneState.BUSY_TONE, phoneA.getState());

        phoneA.hangUp();
        phoneB.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertEquals(PhoneState.IDLE, phoneB.getState());
    }

    @Test
    void testCannotCallSelf() {
        phoneA.pickUp();
        phoneA.dial("101");

        assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
        assertNull(switchboard.getConnectedPartner("101"));
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC);
    }

    @Test
    void testUnknownNumber() {
        phoneA.pickUp();
        phoneA.dial("999");

        assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC);
    }
}
