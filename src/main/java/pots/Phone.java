package pots;

import java.util.Objects;

/**
 * Représente un téléphone individuel (Section 3.1 et 5.1 du cadrage).
 *
 * Règle d'architecture : un téléphone ne connaît que son propre numéro, son état,
 * son écran et ses propres réglages utilisateur. Il ne possède aucune référence
 * directe vers d'autres téléphones et passe systématiquement par le Switchboard.
 */
public class Phone {

    private final String number;
    private final Switchboard switchboard;
    private PhoneState state;
    private String display;

    // Réglage pour F2 : Call Forwarding on Busy (numéro vers lequel renvoyer si occupé)
    private String forwardOnBusyNumber;

    // Réglage et signal pour F3 : Call Waiting (Double appel)
    private boolean callWaitingEnabled;
    private boolean callWaitingAlert;

    public Phone(String number, Switchboard switchboard) {
        this.number = Objects.requireNonNull(number, "Le numéro ne peut pas être null");
        this.switchboard = Objects.requireNonNull(switchboard, "Le central ne peut pas être null");
        this.state = PhoneState.IDLE;
        this.display = "";
    }

    // --- Actions utilisateur (Section 3.2) ---

    /** Décrocher le combiné. */
    public void pickUp() {
        switchboard.handlePickUp(number);
    }

    /** Composer un numéro. */
    public void dial(String targetNumber) {
        switchboard.handleDial(number, targetNumber);
    }

    /** Raccrocher le combiné. */
    public void hangUp() {
        switchboard.handleHangUp(number);
    }

    /** Appuyer sur la touche spéciale FLASH (utilisée par F3 / F4). */
    public void flash() {
        switchboard.handleFlash(number);
    }

    // --- Réglages utilisateur pour F2 (Call Forwarding on Busy) ---

    public String getForwardOnBusyNumber() {
        return forwardOnBusyNumber;
    }

    public void setForwardOnBusyNumber(String forwardOnBusyNumber) {
        this.forwardOnBusyNumber = forwardOnBusyNumber;
    }

    public void clearForwardOnBusyNumber() {
        this.forwardOnBusyNumber = null;
    }

    // --- Réglages et signal pour F3 (Call Waiting - Double appel) ---

    public boolean isCallWaitingEnabled() {
        return callWaitingEnabled;
    }

    public void setCallWaitingEnabled(boolean callWaitingEnabled) {
        this.callWaitingEnabled = callWaitingEnabled;
    }

    /**
     * Indique si le téléphone reçoit actuellement le signal (bip) d'un double appel en attente.
     */
    public boolean hasCallWaitingAlert() {
        return callWaitingAlert;
    }

    void setCallWaitingAlert(boolean callWaitingAlert) {
        this.callWaitingAlert = callWaitingAlert;
    }

    // --- Accesseurs d'état (contrôlés par le Switchboard) ---

    public String getNumber() {
        return number;
    }

    public PhoneState getState() {
        return state;
    }

    void setState(PhoneState state) {
        this.state = state;
    }

    public String getDisplay() {
        return display;
    }

    void setDisplay(String display) {
        this.display = display != null ? display : "";
    }

    @Override
    public String toString() {
        return "Phone{" + number + ", state=" + state + "}";
    }
}
