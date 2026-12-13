package pots;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Central téléphonique qui gère les appels entre téléphones
 * selon les feature toggles activés.
 *
 * Il garde l'annuaire des téléphones et l'état des appels en cours
 * (sonneries, communications, doubles appels et mises en attente).
 * C'est lui qui met à jour l'état des {@link Phone} après chaque action
 * et qui consulte {@link FeatureFlags} avant d'appliquer F2 ou F3.
 *
 * Les appels actifs restent toujours symétriques (A en ligne avec B si et seulement
 * si B est en ligne avec A), aucun téléphone ne peut être connecté à lui-même
 * et {@code hangUp()} ramène toujours à {@link PhoneState#IDLE}.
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
     * @param flags feature toggles consultés par le central (le central lit toujours leur état courant)
     */
    public Switchboard(FeatureFlags flags) {
        this.flags = flags;
    }

    /**
     * Renvoie les feature toggles utilisés par le central.
     *
     * @return les feature toggles du central
     */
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
     * Recherche un téléphone dans l'annuaire du central.
     *
     * @param number numéro recherché
     * @return le téléphone enregistré sous ce numéro, ou {@code null} s'il n'existe pas
     */
    public Phone getPhone(String number) {
        return phones.get(number);
    }

    /**
     * Renvoie le numéro du correspondant actuellement en ligne avec ce téléphone.
     *
     * @param number numéro d'un téléphone
     * @return le numéro du correspondant en ligne avec ce téléphone,
     *         ou {@code null} s'il n'est pas en communication
     */
    public String getConnectedPartner(String number) {
        return activeCalls.get(number);
    }

    /**
     * Renvoie le numéro du correspondant mis en attente (F3) par cet abonné.
     *
     * @param number numéro d'un abonné F3
     * @return le numéro du correspondant que cet abonné a mis en attente
     *         ({@link PhoneState#ON_HOLD}), ou {@code null} s'il n'y en a pas
     */
    public String getHeldPartner(String number) {
        return heldCalls.get(number);
    }

    /**
     * Gère le décroché d'un téléphone (appelé par {@link Phone#pickUp()}).
     * Passe en {@link PhoneState#DIAL_TONE} si le téléphone est au repos,
     * ou répond à l'appel s'il sonne (les deux passent en {@link PhoneState#CONNECTED}).
     * Ne fait rien dans les autres états.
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
     * Gère la composition d'un numéro (appelé par {@link Phone#dial(String)}).
     * L'appelant doit être en {@link PhoneState#DIAL_TONE}, sinon l'action est ignorée.
     * Le central suit d'abord les renvois F2, puis fait sonner la cible si elle est libre,
     * déclenche le signal de double appel F3 si elle est en ligne et disponible,
     * ou renvoie {@link PhoneState#BUSY_TONE} dans tous les autres cas
     * (numéro inconnu, {@code null}, soi-même, boucle de renvoi ou cible occupée).
     * Comme F2 passe avant F3, un abonné avec les deux options activées a son appel renvoyé
     * sans recevoir de double appel (conflit F2 / F3).
     *
     * @param callerNumber numéro de l'appelant
     * @param targetNumber numéro composé (peut être {@code null} ou inconnu)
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
     * Gère le raccrochage d'un téléphone (appelé par {@link Phone#hangUp()}).
     * Le téléphone revient toujours à {@link PhoneState#IDLE} et libère ses appels en cours
     * (sonnerie annulée ou rejetée, double appel annulé, correspondant en ligne ou en attente
     * passé en {@link PhoneState#DISCONNECTED}). Si le correspondant en ligne avait un double
     * appel F3 en attente, ce double appel passe en {@link PhoneState#RINGING} chez lui.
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
     * Gère un appui sur la touche FLASH (appelé par {@link Phone#flash()}).
     * Ne fait rien si {@link Feature#F3_CW} est désactivée ou si le téléphone n'est pas en ligne.
     * Prend le double appel en attente en mettant le correspondant actuel en {@link PhoneState#ON_HOLD},
     * ou bascule entre la ligne active et la ligne en attente.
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
