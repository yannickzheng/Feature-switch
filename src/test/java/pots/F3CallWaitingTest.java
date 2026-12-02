package pots;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests unitaires et de non-régression pour la fonctionnalité F3 :
 * Call Waiting (CW - Double appel).
 */
class F3CallWaitingTest {

    private FeatureFlags flags;
    private Switchboard switchboard;
    private Phone phoneA; // 101
    private Phone phoneB; // 102
    private Phone phoneC; // 103
    private Phone phoneD; // 104

    @BeforeEach
    void setUp() {
        flags = new FeatureFlags();
        flags.enable(Feature.F3_CW); // Activation du Feature Toggle F3 uniquement

        switchboard = new Switchboard(flags);
        phoneA = switchboard.registerPhone("101");
        phoneB = switchboard.registerPhone("102");
        phoneC = switchboard.registerPhone("103");
        phoneD = switchboard.registerPhone("104");
    }

    @Test
    @DisplayName("Toggle F3 désactivé : même si B a activé l'option, C reçoit BUSY_TONE et FLASH n'a aucun effet")
    void whenToggleDisabled_callWaitingDoesNotTrigger() {
        flags.disable(Feature.F3_CW);
        phoneB.setCallWaitingEnabled(true);

        // A et B sont en ligne
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        // C appelle B : F3 désactivé -> BUSY_TONE
        phoneC.pickUp();
        phoneC.dial("102");

        assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
        assertFalse(phoneB.hasCallWaitingAlert());

        phoneB.flash();
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Cas nominal F3 : B est en ligne avec A, C appelle B -> bip sur B -> FLASH met A en ON_HOLD et connecte B à C")
    void whenCalleeIsConnected_callWaitingAlertsAndFlashSwitchesToNewCaller() {
        phoneB.setCallWaitingEnabled(true);

        // 1. A et B sont en communication
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());

        // 2. C appelle B -> B reçoit un bip de double appel, C attend la réponse
        phoneC.pickUp();
        phoneC.dial("102");
        assertEquals(PhoneState.WAITING_ANSWER, phoneC.getState());
        assertTrue(phoneB.hasCallWaitingAlert());
        // Tant que B n'a pas appuyé sur FLASH, A et B restent connectés
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());

        // 3. B appuie sur FLASH -> A passe en ON_HOLD, B et C sont CONNECTED
        phoneB.flash();
        assertFalse(phoneB.hasCallWaitingAlert());
        assertEquals(PhoneState.ON_HOLD, phoneA.getState());
        assertEquals("101", switchboard.getHeldPartner("102"));
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals(PhoneState.CONNECTED, phoneC.getState());
        assertEquals("103", switchboard.getConnectedPartner("102"));
        assertEquals("102", switchboard.getConnectedPartner("103"));
        assertNull(switchboard.getConnectedPartner("101"));

        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Va-et-vient avec FLASH : B bascule plusieurs fois entre C et A")
    void flashTogglesBackAndForthBetweenActiveAndHeldCall() {
        phoneB.setCallWaitingEnabled(true);

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");
        phoneB.flash(); // A -> ON_HOLD, B <-> C CONNECTED

        // Deuxième appui sur FLASH : C -> ON_HOLD, B <-> A CONNECTED
        phoneB.flash();
        assertEquals(PhoneState.CONNECTED, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals(PhoneState.ON_HOLD, phoneC.getState());
        assertEquals("101", switchboard.getConnectedPartner("102"));
        assertEquals("103", switchboard.getHeldPartner("102"));
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);

        // Troisième appui sur FLASH : A -> ON_HOLD, B <-> C CONNECTED
        phoneB.flash();
        assertEquals(PhoneState.ON_HOLD, phoneA.getState());
        assertEquals(PhoneState.CONNECTED, phoneB.getState());
        assertEquals(PhoneState.CONNECTED, phoneC.getState());
        assertEquals("103", switchboard.getConnectedPartner("102"));
        assertEquals("101", switchboard.getHeldPartner("102"));
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Limite de capacité : un 4e appelant D reçoit BUSY_TONE si B gère déjà un double appel")
    void fourthCallerGetsBusyToneWhenCallWaitingSlotAlreadyUsed() {
        phoneB.setCallWaitingEnabled(true);

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102"); // C occupe le créneau de double appel de B

        phoneD.pickUp();
        phoneD.dial("102"); // D doit recevoir BUSY_TONE
        assertEquals(PhoneState.BUSY_TONE, phoneD.getState());
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Abandon du double appel : si C raccroche avant FLASH, le bip s'arrête sur B")
    void waitingCallerHangsUpBeforeFlashClearsAlert() {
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
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Test
    @DisplayName("Non-régression POTS #1 : si B raccroche pendant un double appel, B revient immédiatement à IDLE")
    void hangUpBySubscriberReturnsImmediatelyToIdleAndDisconnectsOthers() {
        phoneB.setCallWaitingEnabled(true);

        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        phoneC.pickUp();
        phoneC.dial("102");
        phoneB.flash(); // A est ON_HOLD, C est CONNECTED avec B

        // B raccroche : retour immédiat à IDLE, A et C passent en DISCONNECTED
        phoneB.hangUp();
        assertEquals(PhoneState.IDLE, phoneB.getState());
        assertEquals(PhoneState.DISCONNECTED, phoneA.getState());
        assertEquals(PhoneState.DISCONNECTED, phoneC.getState());
        assertNull(switchboard.getHeldPartner("102"));
        assertNull(switchboard.getConnectedPartner("102"));
        PotsInvariants.assertSystemConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }
}
