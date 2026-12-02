package pots;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test d'intégration entre F2 (Call Forwarding on Busy) et F3 (Call Waiting).
 * Montre le conflit quand les deux features sont activées en même temps.
 */
class F2F3IntegrationConflictTest {

    // Scénario commun : B a F2 vers D et F3 activés, A appelle B, puis C appelle B
    private Switchboard runScenario(FeatureFlags flags) {
        Switchboard sb = new Switchboard(flags);
        Phone phoneA = sb.registerPhone("101");
        Phone phoneB = sb.registerPhone("102");
        Phone phoneC = sb.registerPhone("103");
        sb.registerPhone("104"); // D

        phoneB.setForwardOnBusyNumber("104");
        phoneB.setCallWaitingEnabled(true);

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");

        return sb;
    }

    @Test
    void testF2AloneWorks() {
        FeatureFlags flags = new FeatureFlags();
        flags.enableOnly(Feature.F2_CFB);

        Switchboard sb = runScenario(flags);

        assertEquals(PhoneState.WAITING_ANSWER, sb.getPhone("103").getState());
        assertEquals(PhoneState.RINGING, sb.getPhone("104").getState());
    }

    @Test
    void testF3AloneWorks() {
        FeatureFlags flags = new FeatureFlags();
        flags.enableOnly(Feature.F3_CW);

        Switchboard sb = runScenario(flags);

        assertEquals(PhoneState.WAITING_ANSWER, sb.getPhone("103").getState());
        assertTrue(sb.getPhone("102").hasCallWaitingAlert());
    }

    @Test
    void testF2AndF3Conflict() {
        FeatureFlags flags = new FeatureFlags();
        flags.enableOnly(Feature.F2_CFB, Feature.F3_CW);

        Switchboard sb = runScenario(flags);

        // F2 dévie l'appel vers D avant que F3 ne puisse prévenir B
        boolean f2Applied = sb.getPhone("104").getState() == PhoneState.RINGING;
        boolean f3Applied = sb.getPhone("102").hasCallWaitingAlert();

        assertTrue(f2Applied);
        assertFalse(f3Applied);
    }
}
