package pots;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests unitaires de {@link FeatureFlags}, méthode par méthode.
 */
class FeatureFlagsTest {

    private FeatureFlags flags;

    @BeforeEach
    void setUp() {
        flags = new FeatureFlags();
    }

    @Test
    @DisplayName("Par défaut, aucune feature n'est activée")
    void testNoFeatureEnabledByDefault() {
        for (Feature f : Feature.values()) {
            assertFalse(flags.isEnabled(f), f + " ne devrait pas être activée");
        }
    }

    @Test
    @DisplayName("enable() active uniquement la feature demandée")
    void testEnable() {
        flags.enable(Feature.F2_CFB);

        assertTrue(flags.isEnabled(Feature.F2_CFB));
        assertFalse(flags.isEnabled(Feature.F3_CW));
    }

    @Test
    @DisplayName("enable() deux fois de suite ne change rien")
    void testEnableTwice() {
        flags.enable(Feature.F3_CW);
        flags.enable(Feature.F3_CW);
        assertTrue(flags.isEnabled(Feature.F3_CW));

        flags.disable(Feature.F3_CW);
        assertFalse(flags.isEnabled(Feature.F3_CW));
    }

    @Test
    @DisplayName("disable() désactive la feature sans toucher aux autres")
    void testDisable() {
        flags.enable(Feature.F2_CFB);
        flags.enable(Feature.F3_CW);

        flags.disable(Feature.F2_CFB);

        assertFalse(flags.isEnabled(Feature.F2_CFB));
        assertTrue(flags.isEnabled(Feature.F3_CW));
    }

    @Test
    @DisplayName("disable() sur une feature non activée ne fait rien")
    void testDisableNotEnabled() {
        assertDoesNotThrow(() -> flags.disable(Feature.F1_CFU));
        assertFalse(flags.isEnabled(Feature.F1_CFU));
    }

    @Test
    @DisplayName("disableAll() désactive toutes les features")
    void testDisableAll() {
        for (Feature f : Feature.values()) {
            flags.enable(f);
        }

        flags.disableAll();

        for (Feature f : Feature.values()) {
            assertFalse(flags.isEnabled(f));
        }
    }

    @Test
    @DisplayName("enableOnly() remplace l'ensemble des features actives")
    void testEnableOnly() {
        flags.enable(Feature.F1_CFU);

        flags.enableOnly(Feature.F2_CFB, Feature.F3_CW);

        assertFalse(flags.isEnabled(Feature.F1_CFU));
        assertTrue(flags.isEnabled(Feature.F2_CFB));
        assertTrue(flags.isEnabled(Feature.F3_CW));
    }

    @Test
    @DisplayName("enableOnly() sans argument revient à tout désactiver")
    void testEnableOnlyWithoutArgument() {
        flags.enable(Feature.F2_CFB);

        flags.enableOnly();

        assertFalse(flags.isEnabled(Feature.F2_CFB));
        assertEquals("[]", flags.toString());
    }

    @Test
    @DisplayName("toString() liste les features actives")
    void testToString() {
        assertEquals("[]", flags.toString());

        flags.enable(Feature.F3_CW);
        assertEquals("[F3_CW]", flags.toString());
    }
}
