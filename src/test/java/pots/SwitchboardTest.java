package pots;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests unitaires de {@link Switchboard}, regroupés méthode par méthode.
 * Ils visent en priorité les branches que les tests de scénario F2 / F3
 * n'exploraient pas (mesure JaCoCo).
 */
class SwitchboardTest {

    private FeatureFlags flags;
    private Switchboard switchboard;
    private Phone phoneA;
    private Phone phoneB;
    private Phone phoneC;
    private Phone phoneD;

    @BeforeEach
    void setUp() {
        flags = new FeatureFlags();
        switchboard = new Switchboard(flags);
        phoneA = switchboard.registerPhone("101");
        phoneB = switchboard.registerPhone("102");
        phoneC = switchboard.registerPhone("103");
        phoneD = switchboard.registerPhone("104");
    }

    /** Connecte A et B en ligne (A appelle B et B décroche). */
    private void connectAtoB() {
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();
    }

    /** Met en place un double appel F3 sur B (A et B en ligne, puis C appelle B). */
    private void callWaitingOnB() {
        flags.enable(Feature.F3_CW);
        phoneB.setCallWaitingEnabled(true);
        connectAtoB();
        phoneC.pickUp();
        phoneC.dial("102");
    }

    private void checkConsistency() {
        PotsInvariants.checkConsistency(switchboard, phoneA, phoneB, phoneC, phoneD);
    }

    @Nested
    @DisplayName("Constructeur, getFlags, getPhone")
    class Accessors {

        @Test
        @DisplayName("getFlags() renvoie les flags passés au constructeur")
        void testGetFlags() {
            assertSame(flags, switchboard.getFlags());
        }

        @Test
        @DisplayName("getPhone() renvoie le téléphone enregistré, null sinon")
        void testGetPhone() {
            assertSame(phoneA, switchboard.getPhone("101"));
            assertNull(switchboard.getPhone("999"));
        }

        @Test
        @DisplayName("Sans communication, ni correspondant ni ligne en attente")
        void testNoPartnerInitially() {
            assertNull(switchboard.getConnectedPartner("101"));
            assertNull(switchboard.getHeldPartner("101"));
        }
    }

    @Nested
    @DisplayName("registerPhone()")
    class RegisterPhone {

        @Test
        @DisplayName("Crée un téléphone IDLE avec le bon numéro")
        void testRegister() {
            Phone phone = switchboard.registerPhone("105");

            assertEquals("105", phone.getNumber());
            assertEquals(PhoneState.IDLE, phone.getState());
            assertSame(phone, switchboard.getPhone("105"));
        }

        @Test
        @DisplayName("Refuse un numéro déjà enregistré")
        void testDuplicateNumber() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> switchboard.registerPhone("101"));
            assertTrue(e.getMessage().contains("101"));
            assertSame(phoneA, switchboard.getPhone("101"));
        }
    }

    @Nested
    @DisplayName("handlePickUp()")
    class HandlePickUp {

        @Test
        @DisplayName("Décrocher en ligne ne change rien")
        void testPickUpWhileConnected() {
            connectAtoB();

            phoneA.pickUp();

            assertEquals(PhoneState.CONNECTED, phoneA.getState());
            assertEquals(PhoneState.CONNECTED, phoneB.getState());
            checkConsistency();
        }

        @Test
        @DisplayName("Décrocher deux fois reste en tonalité")
        void testPickUpTwice() {
            phoneA.pickUp();
            phoneA.pickUp();
            assertEquals(PhoneState.DIAL_TONE, phoneA.getState());
        }
    }

    @Nested
    @DisplayName("handleDial()")
    class HandleDial {

        @Test
        @DisplayName("Composer sans avoir décroché est ignoré")
        void testDialWithoutPickUp() {
            phoneA.dial("102");

            assertEquals(PhoneState.IDLE, phoneA.getState());
            assertEquals(PhoneState.IDLE, phoneB.getState());
        }

        @Test
        @DisplayName("Composer pendant une communication est ignoré")
        void testDialWhileConnected() {
            connectAtoB();

            phoneA.dial("103");

            assertEquals(PhoneState.CONNECTED, phoneA.getState());
            assertEquals(PhoneState.IDLE, phoneC.getState());
            checkConsistency();
        }

        @Test
        @DisplayName("Composer un numéro null donne la tonalité occupée")
        void testDialNull() {
            phoneA.pickUp();
            phoneA.dial(null);
            assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
        }

        @Test
        @DisplayName("F3 : cible qui sonne encore -> occupé, pas de double appel")
        void testCallWaitingTargetRinging() {
            flags.enable(Feature.F3_CW);
            phoneB.setCallWaitingEnabled(true);
            phoneA.pickUp();
            phoneA.dial("102");

            phoneC.pickUp();
            phoneC.dial("102");

            assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
            assertFalse(phoneB.hasCallWaitingAlert());
            assertEquals(PhoneState.RINGING, phoneB.getState());
        }

        @Test
        @DisplayName("F3 actif mais non souscrit par la cible -> occupé")
        void testCallWaitingNotSubscribed() {
            flags.enable(Feature.F3_CW);
            connectAtoB();

            phoneC.pickUp();
            phoneC.dial("102");

            assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
            assertFalse(phoneB.hasCallWaitingAlert());
            checkConsistency();
        }

        @Test
        @DisplayName("F3 : cible ayant déjà quelqu'un en attente -> occupé")
        void testCallWaitingTargetAlreadyHolding() {
            callWaitingOnB();
            phoneB.flash(); // A en attente, B en ligne avec C

            phoneD.pickUp();
            phoneD.dial("102");

            assertEquals(PhoneState.BUSY_TONE, phoneD.getState());
            assertFalse(phoneB.hasCallWaitingAlert());
            assertEquals("101", switchboard.getHeldPartner("102"));
            assertEquals("103", switchboard.getConnectedPartner("102"));
            checkConsistency();
        }

        @Test
        @DisplayName("F2 : renvoi vers un numéro inexistant -> occupé")
        void testForwardToUnknownNumber() {
            flags.enable(Feature.F2_CFB);
            phoneB.setForwardOnBusyNumber("999");
            connectAtoB();

            phoneC.pickUp();
            phoneC.dial("102");

            assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
            checkConsistency();
        }
    }

    @Nested
    @DisplayName("handleHangUp()")
    class HandleHangUp {

        @Test
        @DisplayName("Raccrocher au repos laisse le téléphone IDLE")
        void testHangUpWhenIdle() {
            phoneA.hangUp();
            assertEquals(PhoneState.IDLE, phoneA.getState());
        }

        @Test
        @DisplayName("F3 : le correspondant raccroche pendant un double appel -> le double appel sonne chez l'abonné")
        void testPartnerHangsUpDuringCallWaiting() {
            // Bug trouvé par RandomSimulationTest : B restait DISCONNECTED avec le signal allumé
            callWaitingOnB();

            phoneA.hangUp();

            assertEquals(PhoneState.RINGING, phoneB.getState());
            assertFalse(phoneB.hasCallWaitingAlert());
            assertEquals(PhoneState.WAITING_ANSWER, phoneC.getState());

            phoneB.pickUp();

            assertEquals(PhoneState.CONNECTED, phoneB.getState());
            assertEquals("103", switchboard.getConnectedPartner("102"));
            checkConsistency();
        }

        @Test
        @DisplayName("L'appelé rejette l'appel pendant la sonnerie -> l'appelant entend occupé")
        void testCalleeRejectsWhileRinging() {
            phoneA.pickUp();
            phoneA.dial("102");

            phoneB.hangUp();

            assertEquals(PhoneState.IDLE, phoneB.getState());
            assertEquals(PhoneState.BUSY_TONE, phoneA.getState());

            // L'appel rejeté ne doit plus pouvoir être décroché
            phoneB.pickUp();
            assertEquals(PhoneState.DIAL_TONE, phoneB.getState());
            assertEquals(PhoneState.BUSY_TONE, phoneA.getState());
            assertNull(switchboard.getConnectedPartner("102"));
        }

        @Test
        @DisplayName("F3 : l'abonné raccroche avec un double appel en attente")
        void testSubscriberHangsUpWithWaitingCall() {
            callWaitingOnB();

            phoneB.hangUp();

            assertEquals(PhoneState.IDLE, phoneB.getState());
            assertFalse(phoneB.hasCallWaitingAlert());
            assertEquals(PhoneState.DISCONNECTED, phoneA.getState());
            assertEquals(PhoneState.BUSY_TONE, phoneC.getState());
            checkConsistency();
        }

        @Test
        @DisplayName("F3 : le correspondant mis en attente raccroche")
        void testHeldPartyHangsUp() {
            callWaitingOnB();
            phoneB.flash(); // A en attente, B en ligne avec C

            phoneA.hangUp();

            assertEquals(PhoneState.IDLE, phoneA.getState());
            assertNull(switchboard.getHeldPartner("102"));
            assertEquals(PhoneState.CONNECTED, phoneB.getState());
            assertEquals(PhoneState.CONNECTED, phoneC.getState());
            checkConsistency();

            // FLASH n'a plus personne vers qui basculer
            phoneB.flash();
            assertEquals("103", switchboard.getConnectedPartner("102"));
            checkConsistency();
        }

        @Test
        @DisplayName("F3 : l'abonné raccroche avec un correspondant en attente")
        void testSubscriberHangsUpWithHeldParty() {
            callWaitingOnB();
            phoneB.flash(); // A en attente, B en ligne avec C

            phoneB.hangUp();

            assertEquals(PhoneState.IDLE, phoneB.getState());
            assertEquals(PhoneState.DISCONNECTED, phoneA.getState());
            assertEquals(PhoneState.DISCONNECTED, phoneC.getState());
            assertNull(switchboard.getHeldPartner("102"));
            checkConsistency();
        }
    }

    @Nested
    @DisplayName("handleFlash()")
    class HandleFlash {

        @Test
        @DisplayName("F3 actif : FLASH au repos ne fait rien")
        void testFlashWhenIdle() {
            flags.enable(Feature.F3_CW);

            phoneA.flash();

            assertEquals(PhoneState.IDLE, phoneA.getState());
        }

        @Test
        @DisplayName("F3 actif : FLASH en ligne sans double appel ne fait rien")
        void testFlashWithoutWaitingOrHeldCall() {
            flags.enable(Feature.F3_CW);
            connectAtoB();

            phoneB.flash();

            assertEquals(PhoneState.CONNECTED, phoneA.getState());
            assertEquals(PhoneState.CONNECTED, phoneB.getState());
            assertNull(switchboard.getHeldPartner("102"));
            checkConsistency();
        }

        @Test
        @DisplayName("F3 actif : FLASH par l'appelant en double appel ne fait rien")
        void testFlashByWaitingCaller() {
            callWaitingOnB();

            phoneC.flash();

            assertEquals(PhoneState.WAITING_ANSWER, phoneC.getState());
            assertTrue(phoneB.hasCallWaitingAlert());
            checkConsistency();
        }
    }
}
