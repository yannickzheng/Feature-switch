package pots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Assertions réutilisables vérifiant les invariants de non-régression de POTS (Section 3.3 du cadrage).
 * Ces règles doivent rester vraies quelle que soit la combinaison de FeatureFlags activée.
 */
public final class PotsInvariants {

    private PotsInvariants() {
    }

    /**
     * Vérifie la cohérence globale du central pour un ensemble de téléphones :
     * - Aucun téléphone n'est connecté à lui-même.
     * - Symétrie des connexions : si A est CONNECTED à B, alors B est CONNECTED à A.
     */
    public static void assertSystemConsistency(Switchboard switchboard, Phone... phones) {
        for (Phone phone : phones) {
            String number = phone.getNumber();
            String partnerNumber = switchboard.getConnectedPartner(number);

            if (phone.getState() == PhoneState.CONNECTED) {
                assertNotNull(partnerNumber,
                        "Le téléphone " + number + " est CONNECTED mais n'a pas de correspondant dans le Switchboard");
                assertNotEquals(number, partnerNumber,
                        "Invariant violé : le téléphone " + number + " est connecté à lui-même");

                Phone partner = switchboard.getPhone(partnerNumber);
                assertNotNull(partner, "Le correspondant " + partnerNumber + " est introuvable");
                assertEquals(PhoneState.CONNECTED, partner.getState(),
                        "Invariant de symétrie violé : " + number + " est CONNECTED mais " + partnerNumber + " est " + partner.getState());
                assertEquals(number, switchboard.getConnectedPartner(partnerNumber),
                        "Invariant de symétrie violé : " + number + " -> " + partnerNumber + " n'est pas réciproque");
            }
        }
    }
}
