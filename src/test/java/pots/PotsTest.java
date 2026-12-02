package pots;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Tests unitaires et de non-régression du système de base POTS (Section 3.2 et 3.3 du cadrage),
 * avec tous les FeatureFlags désactivés.
 */
class PotsTest {

    private FeatureFlags flags;
    private Switchboard switchboard;
    private Phone phoneA;
    private Phone phoneB;
    private Phone phoneC;

    @BeforeEach
    void setUp() {
        flags = new FeatureFlags(); // Tous les interrupteurs à false
        switchboard = new Switchboard(flags);
        phoneA = switchboard.registerPhone("101");
        phoneB = switchboard.registerPhone("102");
        phoneC = switchboard.registerPhone("103");
    }

    @Test
    @DisplayName("État initial : tous les téléphones démarrent à IDLE")
    void initialStateIsIdle() {
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertEquals(PhoneState.IDLE, phoneB.getState());
        assertEquals(PhoneState.IDLE, phoneC.getState());
    }

    @Test
    @DisplayName("Cycle complet d'un appel normal : IDLE -> DIAL_TONE -> RINGING -> CONNECTED -> DISCONNECTED -> IDLE")
    void completeNormalCallLifecycle() {
        // 1. A décroche
        phoneA.pickUp();
        assertEquals(PhoneState.DIAL_TONE, phoneA.getState());

        // 2. A compose le numéro de B
        phoneA.dial("102");
        assertEquals(PhoneState.WAITING_ANSWER, phoneA.getState());
        assertEquals(PhoneState.RINGING, phoneB.getState());

        // 3. B décroche : communication établie symétriquement
        phoneB.pickUp();
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals("102", switchboard.getConnectedPartner("101"));
        assertEquals("101", switchboard.getConnectedPartner("102"));
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC);

        // 4. A raccroche : A revient immédiatement à IDLE, B passe en DISCONNECTED
        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertEquals(PhoneState.DISCONNECTED, phoneB.getState());
        assertNull(switchboard.getConnectedPartner("101"));
        assertNull(switchboard.getConnectedPartner("102"));

        // 5. B raccroche à son tour : revient à IDLE
        phoneB.hangUp();
        assertEquals(PhoneState.IDLE, phoneB.getState());
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC);
    }

    @Test
    @DisplayName("Appel abandonné avant réponse : le téléphone appelé s'arrête de sonner")
    void callerHangsUpWhileRinging() {
        phoneA.pickUp();
        phoneA.dial("102");
        assertEquals(PhoneState.RINGING, phoneB.getState());

        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());
        assertEquals(PhoneState.IDLE, phoneB.getState());
    }

    @Test
    @DisplayName("Appel vers un téléphone déjà occupé en POTS de base -> BUSY_TONE")
    void callBusyPhoneProducesBusyTone() {
        // A et B sont en ligne
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        // C tente d'appeler B
        phoneC.pickUp();
        phoneC.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
        // La conversation entre A et B n'est pas perturbée
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC);
    }

    @Test
    @DisplayName("Non-régression POTS #1 : hangUp ramène toujours immédiatement à IDLE depuis n'importe quel état")
    void hangUpAlwaysReturnsImmediatelyToIdle() {
        // Depuis DIAL_TONE
        phoneA.pickUp();
        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());

        // Depuis BUSY_TONE
        phoneB.pickUp(); // B occupé (en DIAL_TONE)
        phoneA.pickUp();
        phoneA.dial("102");
        assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
        phoneA.hangUp();
        assertEquals(PhoneState.IDLE, phoneA.getState());
        phoneB.hangUp();
        assertEquals(PhoneState.IDLE, phoneB.getState());
    }

    @Test
    @DisplayName("Non-régression POTS #2 : un téléphone ne peut pas s'appeler lui-même")
    void phoneCannotCallItself() {
        phoneA.pickUp();
        phoneA.dial("101");

        assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
        assertNull(switchboard.getConnectedPartner("101"));
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC);
    }

    @Test
    @DisplayName("Non-régression POTS #3 et #4 : appel vers numéro inconnu sans blocage ni boucle")
    void callUnknownNumberProducesBusyToneWithoutHanging() {
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
            phoneA.pickUp();
            phoneA.dial("999");
            assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
            PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC);
        });
    }
}
