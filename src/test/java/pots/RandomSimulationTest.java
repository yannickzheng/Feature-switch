package pots;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test aléatoire par simulation : un {@link TelephoneUser} joue un grand nombre
 * d'actions sur 4 téléphones et on vérifie les invariants POTS après chaque action.
 * <p>
 * Le test est lancé pour chaque configuration de flags (aucune, F2, F3, F2 + F3)
 * avec des graines fixes, ce qui le rend reproductible.
 */
class RandomSimulationTest {

    private static final int STEPS = 100_000;
    private static final long[] SEEDS = {1L, 2L, 3L};

    static Stream<Arguments> configurations() {
        List<Feature[]> configs = List.of(
                new Feature[]{},
                new Feature[]{Feature.F2_CFB},
                new Feature[]{Feature.F3_CW},
                new Feature[]{Feature.F2_CFB, Feature.F3_CW});

        List<Arguments> args = new ArrayList<>();
        for (Feature[] config : configs) {
            for (long seed : SEEDS) {
                args.add(Arguments.of(config, seed));
            }
        }
        return args.stream();
    }

    @ParameterizedTest(name = "flags={0}, graine={1}")
    @MethodSource("configurations")
    void testInvariantsHoldUnderRandomActions(Feature[] features, long seed) {
        FeatureFlags flags = new FeatureFlags();
        flags.enableOnly(features);
        Switchboard sb = new Switchboard(flags);

        List<Phone> phones = List.of(
                sb.registerPhone("101"),
                sb.registerPhone("102"),
                sb.registerPhone("103"),
                sb.registerPhone("104"));

        TelephoneUser user = new TelephoneUser(seed, phones);
        user.randomizeSettings();

        Set<List<PhoneState>> visitedStates = new HashSet<>();

        for (int step = 1; step <= STEPS; step++) {
            user.step();
            int currentStep = step;
            assertAll("étape " + currentStep + ", graine " + seed + "\n" + user.getHistory(),
                    () -> checkInvariants(sb, phones, user));
            visitedStates.add(phones.stream().map(Phone::getState).toList());
        }

        System.out.printf("flags=%s graine=%d : %d états globaux distincts sur %d étapes%n",
                flags, seed, visitedStates.size(), STEPS);
    }

    private static void checkInvariants(Switchboard sb, List<Phone> phones, TelephoneUser user) {
        // Connexions symétriques et jamais vers soi-même
        PotsInvariants.checkConsistency(sb, phones.toArray(new Phone[0]));

        // Invariant 1 : hangUp() ramène toujours à IDLE
        if (user.getLastAction().equals("hangUp")) {
            assertEquals(PhoneState.IDLE, user.getLastPhone().getState(), "hangUp() doit ramener à IDLE");
        }

        for (Phone phone : phones) {
            String num = phone.getNumber();

            // Le signal de double appel n'a de sens que pendant une communication
            if (phone.hasCallWaitingAlert()) {
                assertEquals(PhoneState.CONNECTED, phone.getState(),
                        num + " a un signal de double appel sans être en ligne");
            }

            // Un correspondant en attente n'est jamais aussi le correspondant actif
            String held = sb.getHeldPartner(num);
            if (held != null) {
                assertNotEquals(held, sb.getConnectedPartner(num),
                        num + " a " + held + " à la fois en ligne et en attente");
            }

            // Un téléphone ON_HOLD est bien mis en attente par un abonné
            if (phone.getState() == PhoneState.ON_HOLD) {
                assertTrue(phones.stream().anyMatch(p -> num.equals(sb.getHeldPartner(p.getNumber()))),
                        num + " est ON_HOLD mais personne ne le met en attente");
            }
        }
    }
}
