package pots;

public class Phone {

    private final String number;
    private final Switchboard switchboard;
    private PhoneState state;

    // Réglage F2 (renvoi sur occupation)
    private String forwardOnBusyNumber;

    // Réglage et signal F3 (double appel)
    private boolean callWaitingEnabled;
    private boolean callWaitingAlert;

    public Phone(String number, Switchboard switchboard) {
        this.number = number;
        this.switchboard = switchboard;
        this.state = PhoneState.IDLE;
    }

    public void pickUp() {
        switchboard.handlePickUp(number);
    }

    public void dial(String targetNumber) {
        switchboard.handleDial(number, targetNumber);
    }

    public void hangUp() {
        switchboard.handleHangUp(number);
    }

    public void flash() {
        switchboard.handleFlash(number);
    }

    public String getNumber() {
        return number;
    }

    public PhoneState getState() {
        return state;
    }

    void setState(PhoneState state) {
        this.state = state;
    }

    public String getForwardOnBusyNumber() {
        return forwardOnBusyNumber;
    }

    public void setForwardOnBusyNumber(String forwardOnBusyNumber) {
        this.forwardOnBusyNumber = forwardOnBusyNumber;
    }

    public boolean isCallWaitingEnabled() {
        return callWaitingEnabled;
    }

    public void setCallWaitingEnabled(boolean callWaitingEnabled) {
        this.callWaitingEnabled = callWaitingEnabled;
    }

    public boolean hasCallWaitingAlert() {
        return callWaitingAlert;
    }

    void setCallWaitingAlert(boolean callWaitingAlert) {
        this.callWaitingAlert = callWaitingAlert;
    }

    @Override
    public String toString() {
        return "Phone(" + number + ", " + state + ")";
    }
}
