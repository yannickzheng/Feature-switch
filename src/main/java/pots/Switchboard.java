package pots;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Central téléphonique qui gère les appels entre téléphones
 * selon les feature toggles activés.
 * <p>
 * Le central tient l'annuaire des téléphones et l'état de tous les appels
 * (sonneries, communications, doubles appels et mises en attente). C'est lui qui
 * change l'état des {@link Phone} en réponse à leurs actions, et qui consulte les
 * {@link FeatureFlags} avant d'appliquer F2 (renvoi sur occupation) ou F3 (double appel).
 * <p>
 * Invariants maintenus : une communication est toujours symétrique (A en ligne avec B
 * si et seulement si B est en ligne avec A), aucun téléphone n'est en ligne avec
 * lui-même, et {@code hangUp()} ramène toujours le téléphone à {@link PhoneState#IDLE}.
 */
public class Switchboard {

    private final FeatureFlags flags;
    private final Map<String, Phone> phones = new HashMap<>();

    // appelant -> appelé (pendant la sonnerie)
    private final Map<String, String> ringingCalls = new HashMap<>();

    // Connexions actives (symétrique : A -> B et B -> A)
    private final Map<String, String> activeCalls = new HashMap<>();

    // F3 : abonné en ligne -> nouvel appelant en attente de FLASH
    private final Map<String, String> waitingCalls = new HashMap<>();

    // F3 : abonné -> correspondant mis en attente (ON_HOLD)
    private final Map<String, String> heldCalls = new HashMap<>();

    /**
     * Crée un central sans téléphone.
     *
     * @param flags feature toggles consultés par le central ; ils peuvent être
     *              modifiés ensuite, le central lit toujours leur valeur courante
     */
    public Switchboard(FeatureFlags flags) {
        this.flags = flags;
    }

    /** @return les feature toggles du central */
    public FeatureFlags getFlags() {
        return flags;
    }

    /**
     * Crée un téléphone au repos et l'enregistre dans l'annuaire du central.
     *
     * @param number numéro du nouveau téléphone
     * @return le téléphone créé
     * @throws IllegalArgumentException si le numéro est déjà enregistré
     */
    public Phone registerPhone(String number) {
        if (phones.containsKey(number)) {
            throw new IllegalArgumentException("Numéro déjà enregistré : " + number);
        }
        Phone phone = new Phone(number, this);
        phones.put(number, phone);
        return phone;
    }

    /**
     * @param number numéro recherché
     * @return le téléphone enregistré sous ce numéro, ou {@code null} s'il n'existe pas
     */
    public Phone getPhone(String number) {
        return phones.get(number);
    }

    /**
     * @param number numéro d'un téléphone
     * @return le numéro du correspondant en ligne avec ce téléphone,
     *         ou {@code null} s'il n'est pas en communication
     */
    public String getConnectedPartner(String number) {
        return activeCalls.get(number);
    }

    /**
     * @param number numéro d'un abonné F3
     * @return le numéro du correspondant que cet abonné a mis en attente
     *         ({@link PhoneState#ON_HOLD}), ou {@code null} s'il n'y en a pas
     */
    public String getHeldPartner(String number) {
        return heldCalls.get(number);
    }

    /**
     * Traite un décroché, appelé par {@link Phone#pickUp()}.
     * <ul>
     *   <li>{@code IDLE} : passe en {@link PhoneState#DIAL_TONE}.</li>
     *   <li>{@code RINGING} : répond, l'appelé et l'appelant passent en
     *       {@link PhoneState#CONNECTED} si l'appelant attend toujours.</li>
     *   <li>Autres états : sans effet.</li>
     * </ul>
     *
     * @param number numéro du téléphone qui décroche
     * @throws IllegalArgumentException si le numéro n'est pas enregistré
     */
    void handlePickUp(String number) {
        Phone phone = getRegisteredPhone(number);

        if (phone.getState() == PhoneState.IDLE) {
            phone.setState(PhoneState.DIAL_TONE);
        } else if (phone.getState() == PhoneState.RINGING) {
            String callerNumber = findKeyByValue(ringingCalls, number);
            if (callerNumber != null) {
                ringingCalls.remove(callerNumber);
                Phone caller = phones.get(callerNumber);
                if (caller != null && caller.getState() == PhoneState.WAITING_ANSWER) {
                    connect(caller, phone);
                }
            }
        }
    }

    /**
     * Traite la composition d'un numéro, appelé par {@link Phone#dial(String)}.
     * <p>
     * Précondition : l'appelant est en {@link PhoneState#DIAL_TONE}, sinon l'appel
     * est ignoré. La cible est d'abord résolue en suivant les renvois F2. Ensuite :
     * <ul>
     *   <li>cible libre : elle sonne et l'appelant passe en {@link PhoneState#WAITING_ANSWER} ;</li>
     *   <li>cible en ligne avec F3 activée chez elle et aucun double appel en cours :
     *       elle reçoit le signal de double appel et l'appelant attend ;</li>
     *   <li>sinon (numéro {@code null}, inconnu, soi-même, boucle de renvois, cible
     *       occupée) : l'appelant passe en {@link PhoneState#BUSY_TONE}.</li>
     * </ul>
     * F2 étant appliquée avant F3, un abonné ayant les deux features voit ses appels
     * renvoyés et ne reçoit jamais de double appel (conflit F2 / F3).
     *
     * @param callerNumber numéro de l'appelant
     * @param targetNumber numéro composé, éventuellement {@code null} ou inconnu
     * @throws IllegalArgumentException si l'appelant n'est pas enregistré
     */
    void handleDial(String callerNumber, String targetNumber) {
        Phone caller = getRegisteredPhone(callerNumber);

        if (caller.getState() != PhoneState.DIAL_TONE) {
            return;
        }

        if (targetNumber == null || callerNumber.equals(targetNumber)) {
            caller.setState(PhoneState.BUSY_TONE);
            return;
        }

        String finalTarget = resolveTarget(callerNumber, targetNumber);
        if (finalTarget == null) {
            caller.setState(PhoneState.BUSY_TONE);
            return;
        }

        // resolveTarget ne renvoie que le numéro d'un téléphone enregistré
        Phone target = phones.get(finalTarget);

        if (target.getState() != PhoneState.IDLE) {
            // F3 : double appel si la cible est déjà en communication
            if (flags.isEnabled(Feature.F3_CW)
                    && target.getState() == PhoneState.CONNECTED
                    && target.isCallWaitingEnabled()
                    && !waitingCalls.containsKey(finalTarget)
                    && !heldCalls.containsKey(finalTarget)) {
                waitingCalls.put(finalTarget, callerNumber);
                caller.setState(PhoneState.WAITING_ANSWER);
                target.setCallWaitingAlert(true);
                return;
            }

            caller.setState(PhoneState.BUSY_TONE);
            return;
        }

        ringingCalls.put(callerNumber, finalTarget);
        caller.setState(PhoneState.WAITING_ANSWER);
        target.setState(PhoneState.RINGING);
    }

    // Suit les renvois F2 tout en bloquant les boucles et le retour vers l'appelant.
    // Renvoie le numéro d'un téléphone enregistré, ou null si l'appel est impossible.
    // targetNumber n'est jamais null (vérifié par handleDial) et un renvoi n'est suivi
    // que s'il est non null : la boucle ne se termine que par un return.
    private String resolveTarget(String callerNumber, String targetNumber) {
        Set<String> visited = new HashSet<>();
        visited.add(callerNumber);

        String current = targetNumber;
        while (true) {
            if (visited.contains(current)) {
                return null;
            }
            visited.add(current);

            Phone phone = phones.get(current);
            if (phone == null) {
                return null;
            }

            if (flags.isEnabled(Feature.F2_CFB)
                    && phone.getState() != PhoneState.IDLE
                    && phone.getForwardOnBusyNumber() != null) {
                current = phone.getForwardOnBusyNumber();
                continue;
            }

            return current;
        }
    }

    /**
     * Traite un raccroché, appelé par {@link Phone#hangUp()}.
     * <p>
     * Le téléphone revient toujours à {@link PhoneState#IDLE} et tous ses appels
     * sont terminés : sonnerie annulée ou rejetée (l'autre côté passe en
     * {@link PhoneState#IDLE} ou {@link PhoneState#BUSY_TONE}), double appel annulé,
     * correspondant en ligne ou en attente passé en {@link PhoneState#DISCONNECTED}.
     * Exception F3 : si le correspondant en ligne avait un double appel en attente,
     * ce double appel sonne chez lui ({@link PhoneState#RINGING}).
     *
     * @param number numéro du téléphone qui raccroche
     * @throws IllegalArgumentException si le numéro n'est pas enregistré
     */
    void handleHangUp(String number) {
        Phone phone = getRegisteredPhone(number);

        // L'appelant raccroche pendant la sonnerie
        String ringingTarget = ringingCalls.remove(number);
        if (ringingTarget != null) {
            Phone target = phones.get(ringingTarget);
            if (target != null && target.getState() == PhoneState.RINGING) {
                target.setState(PhoneState.IDLE);
            }
        }

        // L'appelé rejette pendant la sonnerie
        String ringingCaller = findKeyByValue(ringingCalls, number);
        if (ringingCaller != null) {
            ringingCalls.remove(ringingCaller);
            Phone caller = phones.get(ringingCaller);
            if (caller != null && caller.getState() == PhoneState.WAITING_ANSWER) {
                caller.setState(PhoneState.BUSY_TONE);
            }
        }

        // L'appelant en double appel raccroche avant FLASH
        String waitingSubscriber = findKeyByValue(waitingCalls, number);
        if (waitingSubscriber != null) {
            waitingCalls.remove(waitingSubscriber);
            Phone sub = phones.get(waitingSubscriber);
            if (sub != null) {
                sub.setCallWaitingAlert(false);
            }
        }

        // L'abonné raccroche alors qu'un double appel attendait
        String waitingCaller = waitingCalls.remove(number);
        if (waitingCaller != null) {
            Phone caller = phones.get(waitingCaller);
            if (caller != null && caller.getState() == PhoneState.WAITING_ANSWER) {
                caller.setState(PhoneState.BUSY_TONE);
            }
        }

        // Un correspondant mis en attente (ON_HOLD) raccroche
        String holder = findKeyByValue(heldCalls, number);
        if (holder != null) {
            heldCalls.remove(holder);
        }

        // L'abonné raccroche alors qu'il avait quelqu'un en attente
        String heldPartner = heldCalls.remove(number);
        if (heldPartner != null) {
            Phone held = phones.get(heldPartner);
            if (held != null && held.getState() == PhoneState.ON_HOLD) {
                held.setState(PhoneState.DISCONNECTED);
            }
        }

        // Fin d'une communication active
        String partnerNumber = activeCalls.remove(number);
        if (partnerNumber != null) {
            activeCalls.remove(partnerNumber);
            Phone partner = phones.get(partnerNumber);
            if (partner != null && partner.getState() == PhoneState.CONNECTED) {
                // F3 : un double appel en attente sonne alors chez l'abonné
                String waitingCallerOfPartner = waitingCalls.remove(partnerNumber);
                if (waitingCallerOfPartner != null) {
                    partner.setCallWaitingAlert(false);
                    ringingCalls.put(waitingCallerOfPartner, partnerNumber);
                    partner.setState(PhoneState.RINGING);
                } else {
                    partner.setState(PhoneState.DISCONNECTED);
                }
            }
        }

        phone.setCallWaitingAlert(false);
        phone.setState(PhoneState.IDLE);
    }

    /**
     * Traite un appui sur FLASH, appelé par {@link Phone#flash()}. Sans effet si
     * {@link Feature#F3_CW} est désactivée ou si le téléphone n'est pas en ligne.
     * <ul>
     *   <li>Double appel en attente : le correspondant actuel est mis en
     *       {@link PhoneState#ON_HOLD} et l'abonné prend le nouvel appelant.</li>
     *   <li>Correspondant déjà en attente : l'abonné bascule entre les deux.</li>
     * </ul>
     *
     * @param number numéro du téléphone qui appuie sur FLASH
     * @throws IllegalArgumentException si le numéro n'est pas enregistré
     */
    void handleFlash(String number) {
        Phone phone = getRegisteredPhone(number);

        if (!flags.isEnabled(Feature.F3_CW)) {
            return;
        }

        // Prendre le double appel entrant et mettre le correspondant actuel en attente
        if (phone.getState() == PhoneState.CONNECTED && waitingCalls.containsKey(number)) {
            String waitingCallerNumber = waitingCalls.remove(number);
            phone.setCallWaitingAlert(false);

            putActivePartnerOnHold(number);

            Phone waitingCaller = phones.get(waitingCallerNumber);
            if (waitingCaller != null && waitingCaller.getState() == PhoneState.WAITING_ANSWER) {
                connect(phone, waitingCaller);
            }
            return;
        }

        // Basculer entre la ligne active et la ligne en attente
        if (phone.getState() == PhoneState.CONNECTED && heldCalls.containsKey(number)) {
            String heldNumber = heldCalls.remove(number);

            putActivePartnerOnHold(number);

            Phone heldPhone = phones.get(heldNumber);
            if (heldPhone != null && heldPhone.getState() == PhoneState.ON_HOLD) {
                connect(phone, heldPhone);
            }
        }
    }

    private void putActivePartnerOnHold(String subscriberNumber) {
        String partnerNumber = activeCalls.remove(subscriberNumber);
        if (partnerNumber != null) {
            activeCalls.remove(partnerNumber);
            Phone partner = phones.get(partnerNumber);
            if (partner != null) {
                partner.setState(PhoneState.ON_HOLD);
                heldCalls.put(subscriberNumber, partnerNumber);
            }
        }
    }

    private void connect(Phone a, Phone b) {
        activeCalls.put(a.getNumber(), b.getNumber());
        activeCalls.put(b.getNumber(), a.getNumber());
        a.setState(PhoneState.CONNECTED);
        b.setState(PhoneState.CONNECTED);
    }

    private String findKeyByValue(Map<String, String> map, String value) {
        for (Map.Entry<String, String> entry : map.entrySet()) {
            if (entry.getValue().equals(value)) {
                return entry.getKey();
            }
        }
        return null;
    }

    private Phone getRegisteredPhone(String number) {
        Phone phone = phones.get(number);
        if (phone == null) {
            throw new IllegalArgumentException("Téléphone inconnu : " + number);
        }
        return phone;
    }
}
