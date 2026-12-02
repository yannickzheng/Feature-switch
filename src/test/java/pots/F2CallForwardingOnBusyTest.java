package pots;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests pour la feature F2 : Call Forwarding on Busy (renvoi sur occupation).
 */
class F2CallForwardingOnBusyTest {

    private FeatureFlags flags;
    private Switchboard switchboard;
    private Phone phoneA;
    private Phone phoneB;
    private Phone phoneC;
    private Phone phoneD;

    @BeforeEach
    void setUp() {
        flags = new FeatureFlags();
        flags.enable(Feature.F2_CFB);

        switchboard = new Switchboard(flags);
        phoneA = switchboard.registerPhone("101");
        phoneB = switchboard.registerPhone("102");
        phoneC = switchboard.registerPhone("103");
        phoneD = switchboard.registerPhone("104");
    }

    @Test
    void testFlagDisabled() {
        flags.disable(Feature.F2_CFB);
        phoneB.setForwardOnBusyNumber("104");

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
        assertEquals(PhoneState.IDLE, phoneD.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testNoForwardWhenIdle() {
        phoneB.setForwardOnBusyNumber("104");

        phoneA.pickUp();
        phoneA.dial("102");

        assertEquals(PhoneState.WAITING_ANSWER, phoneA.getState());
        assertEquals(PhoneState.RINGING, phoneB.getState());
        assertEquals(PhoneState.IDLE, phoneD.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testForwardOnBusy() {
        phoneB.setForwardOnBusyNumber("104");

        // A et B sont en ligne
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        // C appelle B -> renvoyé vers D
        phoneC.pickUp();
        phoneC.dial("102");
        assertEquals(PhoneState.WAITING_ANSWER, phoneC.getState());
        assertEquals(PhoneState.RINGING, phoneD.getState());

        // D décroche
        phoneD.pickUp();
        assertEquals(PhoneState.CONNECTED, phoneC.getState());
        assertEquals(PhoneState.CONNECTED, phoneD.getState());
        assertEquals("104", switchboard.getConnectedPartner("103"));
        assertEquals("102", switchboard.getConnectedPartner("101"));
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testChainedForward() {
        phoneB.setForwardOnBusyNumber("103");
        phoneC.setForwardOnBusyNumber("104");

        phoneB.pickUp();
        phoneC.pickUp();

        phoneA.pickUp();
        phoneA.dial("102");

        assertEquals(PhoneState.WAITING_ANSWER, phoneA.getState());
        assertEquals(PhoneState.RINGING, phoneD.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testForwardTargetAlsoBusy() {
        phoneB.setForwardOnBusyNumber("104");
        phoneB.pickUp();
        phoneD.pickUp();

        phoneA.pickUp();
        phoneA.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @Timeout(1)
    void testForwardLoop() {
        // Boucle B -> C -> B
        phoneB.setForwardOnBusyNumber("103");
        phoneC.setForwardOnBusyNumber("102");

        phoneB.pickUp();
        phoneB.dial("103");
        phoneC.pickUp();

        phoneA.pickUp();
        phoneA.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals(PhoneState.CONNECTED, phoneC.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @Timeout(1)
    void testForwardBackToCaller() {
        phoneB.setForwardOnBusyNumber("101");
        phoneB.pickUp();

        phoneA.pickUp();
        phoneA.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    void testHangUpAfterForward() {
        phoneB.setForwardOnBusyNumber("104");
        phoneB.pickUp();

        phoneA.pickUp();
        phoneA.dial("102");
        phoneD.pickUp();

        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertEquals(PhoneState.DISCONNECTED, phoneD.getState());

        phoneD.hangUp();
        phoneB.hangUp();
        assertEquals(PhoneState.IDLE, phoneD.getState());
        assertEquals(PhoneState.IDLE, phoneB.getState());
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }
}
