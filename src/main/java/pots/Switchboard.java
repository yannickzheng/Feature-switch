package pots;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Central téléphonique qui gère les appels entre téléphones
 * selon les feature toggles activés.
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

    public Switchboard(FeatureFlags flags) {
        this.flags = flags;
    }

    public FeatureFlags getFlags() {
        return flags;
    }

    public Phone registerPhone(String number) {
        if (phones.containsKey(number)) {
            throw new IllegalArgumentException("Numéro déjà enregistré : " + number);
        }
        Phone phone = new Phone(number, this);
        phones.put(number, phone);
        return phone;
    }

    public Phone getPhone(String number) {
        return phones.get(number);
    }

    public String getConnectedPartner(String number) {
        return activeCalls.get(number);
    }

    public String getHeldPartner(String number) {
        return heldCalls.get(number);
    }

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
                partner.setState(PhoneState.DISCONNECTED);
            }
        }

        phone.setCallWaitingAlert(false);
        phone.setState(PhoneState.IDLE);
    }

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
