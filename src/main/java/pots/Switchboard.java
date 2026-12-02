package pots;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Central téléphonique (Switchboard) orchestrant tous les appels entre téléphones
 * et vérifiant les FeatureFlags actifs (Section 3.1 et 5.1 du cadrage).
 */
public class Switchboard {

    private final FeatureFlags flags;
    private final Map<String, Phone> directory = new HashMap<>();

    /**
     * Appels en cours de sonnerie : numéro de l'appelant (WAITING_ANSWER) -> numéro de l'appelé (RINGING).
     */
    private final Map<String, String> ringingCallsByCaller = new HashMap<>();

    /**
     * Index inverse des appels en cours de sonnerie : numéro de l'appelé (RINGING) -> numéro de l'appelant.
     */
    private final Map<String, String> ringingCallsByCallee = new HashMap<>();

    /**
     * Communications établies (symétriques : si A -> B alors B -> A).
     */
    private final Map<String, String> activeConnections = new HashMap<>();

    /**
     * F3 (Double appel) : appels entrants signalés par un bip et en attente d'un appui sur FLASH.
     * abonné déjà en ligne (B) -> nouvel appelant (C en WAITING_ANSWER).
     */
    private final Map<String, String> waitingCallerBySubscriber = new HashMap<>();
    private final Map<String, String> waitingTargetByCaller = new HashMap<>();

    /**
     * F3 (Double appel) : correspondants mis en attente (ON_HOLD) après appui sur FLASH.
     * abonné maître (B) -> correspondant mis en attente (A en ON_HOLD).
     */
    private final Map<String, String> heldPartnerBySubscriber = new HashMap<>();
    private final Map<String, String> holdingSubscriberByHeldPhone = new HashMap<>();

    public Switchboard(FeatureFlags flags) {
        this.flags = Objects.requireNonNull(flags, "FeatureFlags ne peut pas être null");
    }

    public FeatureFlags getFlags() {
        return flags;
    }

    /**
     * Crée et enregistre un nouveau téléphone sur ce central.
     */
    public Phone registerPhone(String number) {
        if (directory.containsKey(number)) {
            throw new IllegalArgumentException("Numéro déjà enregistré : " + number);
        }
        Phone phone = new Phone(number, this);
        directory.put(number, phone);
        return phone;
    }

    public Phone getPhone(String number) {
        return directory.get(number);
    }

    /**
     * Retourne le numéro du correspondant actuellement en communication (CONNECTED) avec ce numéro,
     * ou null s'il n'est pas en communication établie.
     */
    public String getConnectedPartner(String number) {
        return activeConnections.get(number);
    }

    /**
     * Retourne le numéro du correspondant actuellement mis en attente (ON_HOLD) par cet abonné,
     * ou null s'il n'a mis personne en attente.
     */
    public String getHeldPartner(String number) {
        return heldPartnerBySubscriber.get(number);
    }

    // --- Traitement des actions téléphoniques ---

    void handlePickUp(String number) {
        Phone phone = requireRegisteredPhone(number);

        if (phone.getState() == PhoneState.IDLE) {
            phone.setState(PhoneState.DIAL_TONE);
        } else if (phone.getState() == PhoneState.RINGING) {
            String callerNumber = ringingCallsByCallee.remove(number);
            if (callerNumber != null) {
                ringingCallsByCaller.remove(callerNumber);
                Phone caller = directory.get(callerNumber);
                if (caller != null && caller.getState() == PhoneState.WAITING_ANSWER) {
                    connect(caller, phone);
                }
            }
        }
    }

    void handleDial(String callerNumber, String rawTargetNumber) {
        Phone caller = requireRegisteredPhone(callerNumber);

        // En POTS de base, on ne peut composer un numéro que depuis l'état DIAL_TONE
        if (caller.getState() != PhoneState.DIAL_TONE) {
            return;
        }

        if (rawTargetNumber == null || callerNumber.equals(rawTargetNumber)) {
            // Règle POTS 3.3 : un téléphone ne peut pas s'appeler lui-même
            caller.setState(PhoneState.BUSY_TONE);
            return;
        }

        String effectiveTargetNumber = resolveTargetNumber(callerNumber, rawTargetNumber);
        if (effectiveTargetNumber == null) {
            caller.setState(PhoneState.BUSY_TONE);
            return;
        }

        Phone target = directory.get(effectiveTargetNumber);
        if (target == null) {
            caller.setState(PhoneState.BUSY_TONE);
            return;
        }

        if (target.getState() != PhoneState.IDLE) {
            // --- Feature Toggle F3 : Call Waiting (CW - Double appel) ---
            if (flags.isEnabled(Feature.F3_CW)
                    && target.getState() == PhoneState.CONNECTED
                    && target.isCallWaitingEnabled()
                    && !waitingCallerBySubscriber.containsKey(effectiveTargetNumber)
                    && !heldPartnerBySubscriber.containsKey(effectiveTargetNumber)) {
                waitingCallerBySubscriber.put(effectiveTargetNumber, callerNumber);
                waitingTargetByCaller.put(callerNumber, effectiveTargetNumber);
                caller.setState(PhoneState.WAITING_ANSWER);
                target.setCallWaitingAlert(true);
                return;
            }

            caller.setState(PhoneState.BUSY_TONE);
            return;
        }

        // Le destinataire final est IDLE : la sonnerie démarre
        ringingCallsByCaller.put(callerNumber, effectiveTargetNumber);
        ringingCallsByCallee.put(effectiveTargetNumber, callerNumber);
        caller.setState(PhoneState.WAITING_ANSWER);
        target.setState(PhoneState.RINGING);
    }

    /**
     * Résout le destinataire effectif d'un appel en appliquant les règles de routage actives
     * tout en garantissant l'absence de boucle infinie et d'auto-appel (Règle 3.3).
     *
     * Retourne le numéro du destinataire final, ou null si la résolution échoue (numéro inconnu,
     * boucle de renvoi ou renvoi vers l'appelant lui-même).
     */
    private String resolveTargetNumber(String callerNumber, String initialTargetNumber) {
        Set<String> visited = new HashSet<>();
        // Empêche qu'un renvoi ne ramène l'appel sur l'appelant lui-même
        visited.add(callerNumber);

        String currentNumber = initialTargetNumber;
        while (currentNumber != null) {
            if (!visited.add(currentNumber)) {
                // Cycle détecté (ex: B -> C -> B ou A -> B -> A) : arrêt immédiat
                return null;
            }

            Phone currentPhone = directory.get(currentNumber);
            if (currentPhone == null) {
                return null;
            }

            // --- Feature Toggle F2 : Call Forwarding on Busy (CFB) ---
            if (flags.isEnabled(Feature.F2_CFB)
                    && currentPhone.getState() != PhoneState.IDLE
                    && currentPhone.getForwardOnBusyNumber() != null) {
                currentNumber = currentPhone.getForwardOnBusyNumber();
                continue;
            }

            return currentNumber;
        }
        return null;
    }

    void handleHangUp(String number) {
        Phone phone = requireRegisteredPhone(number);

        // Cas 1a : l'appelant raccroche pendant que ça sonne chez le destinataire
        String ringingTargetNumber = ringingCallsByCaller.remove(number);
        if (ringingTargetNumber != null) {
            ringingCallsByCallee.remove(ringingTargetNumber);
            Phone target = directory.get(ringingTargetNumber);
            if (target != null && target.getState() == PhoneState.RINGING) {
                target.setState(PhoneState.IDLE);
                target.setDisplay("");
            }
        }

        // Cas 1b : le téléphone appelé rejette/raccroche pendant qu'il sonne
        String ringingCallerNumber = ringingCallsByCallee.remove(number);
        if (ringingCallerNumber != null) {
            ringingCallsByCaller.remove(ringingCallerNumber);
            Phone caller = directory.get(ringingCallerNumber);
            if (caller != null && caller.getState() == PhoneState.WAITING_ANSWER) {
                caller.setState(PhoneState.BUSY_TONE);
            }
        }

        // Cas 2a (F3) : l'appelant en double appel (C) raccroche avant que B n'appuie sur FLASH
        String busyTargetNumber = waitingTargetByCaller.remove(number);
        if (busyTargetNumber != null) {
            waitingCallerBySubscriber.remove(busyTargetNumber);
            Phone busyTarget = directory.get(busyTargetNumber);
            if (busyTarget != null) {
                busyTarget.setCallWaitingAlert(false);
            }
        }

        // Cas 2b (F3) : l'abonné B raccroche alors qu'un appelant C attendait en double appel
        String waitingCallerNumber = waitingCallerBySubscriber.remove(number);
        if (waitingCallerNumber != null) {
            waitingTargetByCaller.remove(waitingCallerNumber);
            Phone waitingCaller = directory.get(waitingCallerNumber);
            if (waitingCaller != null && waitingCaller.getState() == PhoneState.WAITING_ANSWER) {
                waitingCaller.setState(PhoneState.BUSY_TONE);
            }
        }

        // Cas 3a (F3) : un téléphone mis en attente (A en ON_HOLD) raccroche
        String holdingSubscriberNumber = holdingSubscriberByHeldPhone.remove(number);
        if (holdingSubscriberNumber != null) {
            heldPartnerBySubscriber.remove(holdingSubscriberNumber);
        }

        // Cas 3b (F3) : l'abonné B raccroche alors qu'il avait mis A en attente (ON_HOLD)
        String heldPartnerNumber = heldPartnerBySubscriber.remove(number);
        if (heldPartnerNumber != null) {
            holdingSubscriberByHeldPhone.remove(heldPartnerNumber);
            Phone heldPartner = directory.get(heldPartnerNumber);
            if (heldPartner != null && heldPartner.getState() == PhoneState.ON_HOLD) {
                heldPartner.setState(PhoneState.DISCONNECTED);
            }
        }

        // Cas 4 : un téléphone est en communication établie (CONNECTED)
        String partnerNumber = activeConnections.remove(number);
        if (partnerNumber != null) {
            activeConnections.remove(partnerNumber);
            Phone partner = directory.get(partnerNumber);
            if (partner != null && partner.getState() == PhoneState.CONNECTED) {
                partner.setState(PhoneState.DISCONNECTED);
            }
        }

        // Règle de non-régression POTS 3.3 : un téléphone qui raccroche revient toujours immédiatement à IDLE
        phone.setCallWaitingAlert(false);
        phone.setState(PhoneState.IDLE);
        phone.setDisplay("");
    }

    void handleFlash(String number) {
        Phone phone = requireRegisteredPhone(number);

        // --- Feature Toggle F3 : Call Waiting (CW - Double appel) ---
        if (!flags.isEnabled(Feature.F3_CW)) {
            return;
        }

        // Cas 1 : B est CONNECTED avec A et reçoit un double appel de C -> met A en ON_HOLD et prend C
        if (phone.getState() == PhoneState.CONNECTED && waitingCallerBySubscriber.containsKey(number)) {
            String waitingCallerNumber = waitingCallerBySubscriber.remove(number);
            waitingTargetByCaller.remove(waitingCallerNumber);
            phone.setCallWaitingAlert(false);

            String currentPartnerNumber = activeConnections.remove(number);
            if (currentPartnerNumber != null) {
                activeConnections.remove(currentPartnerNumber);
                Phone currentPartner = directory.get(currentPartnerNumber);
                if (currentPartner != null) {
                    currentPartner.setState(PhoneState.ON_HOLD);
                    heldPartnerBySubscriber.put(number, currentPartnerNumber);
                    holdingSubscriberByHeldPhone.put(currentPartnerNumber, number);
                }
            }

            Phone waitingCaller = directory.get(waitingCallerNumber);
            if (waitingCaller != null && waitingCaller.getState() == PhoneState.WAITING_ANSWER) {
                connect(phone, waitingCaller);
            }
            return;
        }

        // Cas 2 : B est CONNECTED avec C et a déjà A en ON_HOLD -> bascule (va-et-vient) entre C et A
        if (phone.getState() == PhoneState.CONNECTED && heldPartnerBySubscriber.containsKey(number)) {
            String heldNumber = heldPartnerBySubscriber.remove(number);
            holdingSubscriberByHeldPhone.remove(heldNumber);

            String activePartnerNumber = activeConnections.remove(number);
            if (activePartnerNumber != null) {
                activeConnections.remove(activePartnerNumber);
                Phone activePartner = directory.get(activePartnerNumber);
                if (activePartner != null) {
                    activePartner.setState(PhoneState.ON_HOLD);
                    heldPartnerBySubscriber.put(number, activePartnerNumber);
                    holdingSubscriberByHeldPhone.put(activePartnerNumber, number);
                }
            }

            Phone heldPhone = directory.get(heldNumber);
            if (heldPhone != null && heldPhone.getState() == PhoneState.ON_HOLD) {
                connect(phone, heldPhone);
            }
            return;
        }

        // Cas 3 : le correspondant actif de B a raccroché (B est DISCONNECTED), mais A est toujours ON_HOLD -> reprend A
        if (phone.getState() == PhoneState.DISCONNECTED && heldPartnerBySubscriber.containsKey(number)) {
            String heldNumber = heldPartnerBySubscriber.remove(number);
            holdingSubscriberByHeldPhone.remove(heldNumber);
            Phone heldPhone = directory.get(heldNumber);
            if (heldPhone != null && heldPhone.getState() == PhoneState.ON_HOLD) {
                connect(phone, heldPhone);
            }
        }
    }

    private void connect(Phone a, Phone b) {
        activeConnections.put(a.getNumber(), b.getNumber());
        activeConnections.put(b.getNumber(), a.getNumber());
        a.setState(PhoneState.CONNECTED);
        b.setState(PhoneState.CONNECTED);
    }

    private Phone requireRegisteredPhone(String number) {
        Phone phone = directory.get(number);
        if (phone == null) {
            throw new IllegalArgumentException("Téléphone non enregistré au central : " + number);
        }
        return phone;
    }
}
