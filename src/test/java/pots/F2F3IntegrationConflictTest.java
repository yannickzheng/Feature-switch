package pots;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Suite de tests d'intégration (Phase 2 - Objectif Présentation avant Noël) :
 * Démonstration expérimentale du conflit d'interaction (Feature Interaction)
 * entre F2 (Call Forwarding on Busy) et F3 (Call Waiting) lorsque les deux
 * Feature Toggles sont activés simultanément.
 */
class F2F3IntegrationConflictTest {

    /**
     * Prépare exactement le même scénario utilisateur quel que soit l'état des FeatureFlags :
     * - B (102) a configuré son renvoi sur occupation vers D (104) ET son double appel.
     * - A (101) et B (102) sont en communication (CONNECTED).
     * - C (103) décroche et compose le numéro de B ("102").
     */
    private Switchboard runBusyCallScenario(FeatureFlags flags) {
        Switchboard switchboard = new Switchboard(flags);
        Phone phoneA = switchboard.registerPhone("101");
        Phone phoneB = switchboard.registerPhone("102");
        Phone phoneC = switchboard.registerPhone("103");
        switchboard.registerPhone("104"); // Phone D

        // L'abonné B est abonné aux deux services sur sa ligne
        phoneB.setForwardOnBusyNumber("104");
        phoneB.setCallWaitingEnabled(true);

        // A et B sont déjà en ligne
        phoneA.pickUp();
        phoneA.dial("102");
        phoneB.pickUp();

        // C appelle B alors que B est occupé
        phoneC.pickUp();
        phoneC.dial("102");

        return switchboard;
    }

    /** Oracle de la spécification F2 : l'appel de C doit faire sonner D (104). */
    private boolean satisfiesF2Specification(Switchboard sb) {
        Phone phoneC = sb.getPhone("103");
        Phone phoneD = sb.getPhone("104");
        return phoneC.getState() == PhoneState.WAITING_ANSWER
                && phoneD.getState() == PhoneState.RINGING;
    }

    /** Oracle de la spécification F3 : B (102) doit recevoir le signal de double appel. */
    private boolean satisfiesF3Specification(Switchboard sb) {
        Phone phoneB = sb.getPhone("102");
        Phone phoneC = sb.getPhone("103");
        return phoneC.getState() == PhoneState.WAITING_ANSWER
                && phoneB.hasCallWaitingAlert();
    }

    @Test
    @DisplayName("1. Feature F2 isolée (F2=true, F3=false) : la spécification de F2 est 100% respectée")
    void f2IsolatedSatisfiesItsSpecification() {
        FeatureFlags flags = new FeatureFlags();
        flags.enableOnly(Feature.F2_CFB);

        Switchboard sb = runBusyCallScenario(flags);

        assertTrue(satisfiesF2Specification(sb), "F2 isolée devrait renvoyer l'appel vers D (104)");
    }

    @Test
    @DisplayName("2. Feature F3 isolée (F2=false, F3=true) : la spécification de F3 est 100% respectée")
    void f3IsolatedSatisfiesItsSpecification() {
        FeatureFlags flags = new FeatureFlags();
        flags.enableOnly(Feature.F3_CW);

        Switchboard sb = runBusyCallScenario(flags);

        assertTrue(satisfiesF3Specification(sb), "F3 isolée devrait déclencher le bip de double appel sur B (102)");
    }

    @Test
    @DisplayName("3. Test Pairwise (F2=true, F3=true) : détection du bug d'interaction entre F2 et F3")
    void pairwiseF2AndF3_detectsFeatureInteractionConflict() {
        FeatureFlags flags = new FeatureFlags();
        flags.enableOnly(Feature.F2_CFB, Feature.F3_CW);

        Switchboard sb = runBusyCallScenario(flags);

        boolean f2Ok = satisfiesF2Specification(sb);
        boolean f3Ok = satisfiesF3Specification(sb);

        System.out.println("=== DIAGNOSTIC PAIRWISE [F2_CFB=true, F3_CW=true] ===");
        System.out.println("État de B (102) : " + sb.getPhone("102").getState()
                + " | Bip double appel (F3) = " + sb.getPhone("102").hasCallWaitingAlert());
        System.out.println("État de D (104) : " + sb.getPhone("104").getState());
        System.out.println("Contrat F2 respecté ? " + f2Ok + " | Contrat F3 respecté ? " + f3Ok);
        System.out.println("-> CONFLIT DÉTECTÉ : F2 dévie l'appel vers D avant que F3 ne puisse notifier B !");

        // Preuve formelle du conflit : F2 masque (shadow) complètement F3 !
        assertTrue(f2Ok, "F2 s'exécute en premier dans le routage et dévie l'appel vers D");
        assertFalse(f3Ok, "Conflit d'intégration : F3 est masquée par F2 (B ne reçoit jamais le double appel)");
        assertNotEquals(f2Ok, f3Ok, "Les deux spécifications sont mutuellement incompatibles simultanément");
    }

    @Test
    @DisplayName("4. [Mode Démo Live] Échec brut JUnit quand on exige F2 et F3 simultanément (-Ddemo.failOnConflict=true)")
    void liveDemo_naiveCombinedAssertionFails() {
        Assumptions.assumeTrue(Boolean.getBoolean("demo.failOnConflict"),
                "Test ignoré par défaut. Lancer avec -Ddemo.failOnConflict=true pour montrer l'échec JUnit rouge en direct.");

        FeatureFlags flags = new FeatureFlags();
        flags.enableOnly(Feature.F2_CFB, Feature.F3_CW);

        Switchboard sb = runBusyCallScenario(flags);

        assertEquals(PhoneState.RINGING, sb.getPhone("104").getState(),
                "Spécification F2 : D (104) doit sonner");
        assertTrue(sb.getPhone("102").hasCallWaitingAlert(),
                "CONFLIT F2 vs F3 : B (102) aurait dû recevoir un signal de double appel (F3), mais F2 a dévié l'appel vers 104 !");
    }
}
