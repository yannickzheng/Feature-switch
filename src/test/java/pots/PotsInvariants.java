package pots;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Vérifications de cohérence sur l'état des connexions du central.
 */
public class PotsInvariants {

    public static void checkConsistency(Switchboard sb, Phone... phones) {
        for (Phone phone : phones) {
            if (phone.getState() == PhoneState.CONNECTED) {
                String num = phone.getNumber();
                String partnerNum = sb.getConnectedPartner(num);

                assertNotNull(partnerNum, num + " est CONNECTED mais n'a pas de correspondant");
                assertNotEquals(num, partnerNum, num + " ne peut pas être connecté à lui-même");

                Phone partner = sb.getPhone(partnerNum);
                assertNotNull(partner);
                assertEquals(PhoneState.CONNECTED, partner.getState());
                assertEquals(num, sb.getConnectedPartner(partnerNum));
            }
        }
    }
}
