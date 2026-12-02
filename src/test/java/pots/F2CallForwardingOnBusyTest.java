package pots;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Tests unitaires et de non-régression pour la fonctionnalité F2 :
 * Call Forwarding on Busy (CFB - Renvoi sur occupation).
 */
class F2CallForwardingOnBusyTest {

    private FeatureFlags flags;
    private Switchboard switchboard;
    private Phone phoneA; // 101
    private Phone phoneB; // 102
    private Phone phoneC; // 103
    private Phone phoneD; // 104

    @BeforeEach
    void setUp() {
        flags = new FeatureFlags();
        flags.enable(Feature.F2_CFB); // Activation du Feature Toggle F2

        switchboard = new Switchboard(flags);
        phoneA = switchboard.registerPhone("101");
        phoneB = switchboard.registerPhone("102");
        phoneC = switchboard.registerPhone("103");
        phoneD = switchboard.registerPhone("104");
    }

    @Test
    @DisplayName("Toggle F2 désactivé : même si B a configuré un renvoi, C reçoit BUSY_TONE")
    void whenToggleDisabled_callToBusyPhoneIsNotForwarded() {
        flags.disable(Feature.F2_CFB);
        phoneB.setForwardOnBusyNumber("104");

        // A et B sont en communication
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        // C appelle B : F2 étant désactivé, pas de renvoi vers D
        phoneC.pickUp();
        phoneC.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
        assertEquals(PhoneState.IDLE, phoneD.getState());
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Toggle F2 activé mais B est libre (IDLE) : B sonne directement sans renvoi vers D")
    void whenCalleeIsIdle_callIsNotForwarded() {
        phoneB.setForwardOnBusyNumber("104");

        // B est libre (IDLE) : F2 ne concerne que le cas où B est occupé
        phoneA.pickUp();
        phoneA.dial("102");

        assertEquals(PhoneState.WAITING_ANSWER, phoneA.getState());
        assertEquals(PhoneState.RINGING, phoneB.getState());
        assertEquals(PhoneState.IDLE, phoneD.getState());
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Cas nominal F2 : B est en ligne avec A, C appelle B -> l'appel est renvoyé vers D")
    void whenCalleeIsConnected_callIsForwardedToTarget() {
        phoneB.setForwardOnBusyNumber("104");

        // A et B sont en ligne
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());

        // C appelle B (occupé) -> renvoi automatique vers D (104)
        phoneC.pickUp();
        phoneC.dial("102");

        assertEquals(PhoneState.WAITING_ANSWER, phoneC.getState());
        assertEquals(PhoneState.RINGING, phoneD.getState());

        // D décroche : C et D sont connectés, tandis que A et B restent connectés entre eux
        phoneD.pickUp();
        assertEquals(PhoneState.CONNECTED, phoneC.getState());
        assertEquals(PhoneState.CONNECTED, phoneD.getState());
        assertEquals("104", switchboard.getConnectedPartner("103"));
        assertEquals("103", switchboard.getConnectedPartner("104"));

        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals("102", switchboard.getConnectedPartner("101"));

        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Renvoi en cascade : B (occupé) renvoie vers C (occupé) qui renvoie vers D (libre)")
    void chainedForwardingOnBusyReachesAvailableTarget() {
        phoneB.setForwardOnBusyNumber("103");
        phoneC.setForwardOnBusyNumber("104");

        // B et C ont chacun décroché leur combiné (donc non IDLE / occupés)
        phoneB.pickUp();
        phoneC.pickUp();

        // A appelle B -> renvoyé vers C -> renvoyé vers D
        phoneA.pickUp();
        phoneA.dial("102");

        assertEquals(PhoneState.WAITING_ANSWER, phoneA.getState());
        assertEquals(PhoneState.RINGING, phoneD.getState());
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Cible du renvoi également occupée (sans renvoi) : l'appelant reçoit BUSY_TONE")
    void whenForwardedTargetIsAlsoBusyWithoutForward_callerGetsBusyTone() {
        phoneB.setForwardOnBusyNumber("104");

        phoneB.pickUp(); // B occupé
        phoneD.pickUp(); // D également occupé

        phoneA.pickUp();
        phoneA.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Non-régression POTS #4 : boucle de renvoi (B -> C -> B) détectée sans boucle infinie")
    void forwardingLoopTerminatesImmediatelyWithBusyTone() {
        phoneB.setForwardOnBusyNumber("103");
        phoneC.setForwardOnBusyNumber("102");

        // B et C sont occupés ensemble
        phoneB.pickUp();
        phoneB.dial("103");
        phoneC.pickUp();

        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
            phoneA.pickUp();
            phoneA.dial("102");

            assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
            // La communication B <-> C reste intacte
            assertEquals(PhoneState.CONNECTED, phoneB.getState());
            assertEquals(PhoneState.CONNECTED, phoneC.getState());
            PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
        });
    }

    @Test
    @DisplayName("Non-régression POTS #2 : un renvoi vers l'appelant lui-même (A appelle B occupé -> renvoie vers A) échoue en BUSY_TONE")
    void forwardingBackToCallerCannotMakePhoneCallItself() {
        phoneB.setForwardOnBusyNumber("101"); // B renvoie vers A
        phoneB.pickUp(); // B occupé

        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
            phoneA.pickUp();
            phoneA.dial("102");

            assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
            PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
        });
    }

    @Test
    @DisplayName("Non-régression POTS #1 : hangUp après un appel renvoyé remet immédiatement à IDLE")
    void hangUpAfterForwardedCallReturnsImmediatelyToIdle() {
        phoneB.setForwardOnBusyNumber("104");
        phoneB.pickUp(); // B occupé

        phoneA.pickUp();
        phoneA.dial("102"); // Renvoyé vers D (104)
        phoneD.pickUp();
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneD.getState());

        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertEquals(PhoneState.DISCONNECTED, phoneD.getState());

        phoneD.hangUp();
        assertEquals(PhoneState.IDLE, phoneD.getState());
        phoneB.hangUp();
        assertEquals(PhoneState.IDLE, phoneB.getState());
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }
}
