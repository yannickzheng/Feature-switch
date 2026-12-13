package pots;

/**
 * Téléphone relié à un {@link Switchboard}.
 * <p>
 * Le téléphone ne connaît que son propre état et ses réglages. Les actions de
 * l'utilisateur ({@link #pickUp()}, {@link #dial(String)}, {@link #hangUp()},
 * {@link #flash()}) sont transmises au central, qui décide des changements d'état.
 * Un téléphone n'a jamais de lien direct vers un autre téléphone.
 * <p>
 * Un téléphone se crée avec {@link Switchboard#registerPhone(String)}.
 */
public class Phone {

    private final String number;
    private final Switchboard switchboard;
    private PhoneState state;

    // Réglage F2 (renvoi sur occupation)
    private String forwardOnBusyNumber;

    // Réglage et signal F3 (double appel)
    private boolean callWaitingEnabled;
    private boolean callWaitingAlert;

    /**
     * Crée un téléphone au repos ({@link PhoneState#IDLE}).
     *
     * @param number      numéro du téléphone
     * @param switchboard central auquel le téléphone est relié
     */
    public Phone(String number, Switchboard switchboard) {
        this.number = number;
        this.switchboard = switchboard;
        this.state = PhoneState.IDLE;
    }

    /**
     * Décroche le combiné (donne la tonalité si le téléphone est au repos, ou répond
     * à un appel s'il sonne). Ne fait rien dans les autres états.
     */
    public void pickUp() {
        switchboard.handlePickUp(number);
    }

    /**
     * Compose un numéro (ne fait rien si le téléphone n'est pas en {@link PhoneState#DIAL_TONE}).
     *
     * @param targetNumber numéro appelé (un numéro inconnu, {@code null} ou soi-même donne occupé)
     */
    public void dial(String targetNumber) {
        switchboard.handleDial(number, targetNumber);
    }

    /**
     * Raccroche. Le téléphone revient toujours à {@link PhoneState#IDLE},
     * quel que soit son état, et ses appels en cours sont terminés.
     */
    public void hangUp() {
        switchboard.handleHangUp(number);
    }

    /**
     * Appuie sur la touche FLASH. Avec F3, prend le double appel en attente
     * ou bascule entre le correspondant actif et celui mis en attente.
     * Sans effet si F3 n'est pas activée.
     */
    public void flash() {
        switchboard.handleFlash(number);
    }

    /**
     * Renvoie le numéro de ce téléphone.
     *
     * @return le numéro du téléphone
     */
    public String getNumber() {
        return number;
    }

    /**
     * Renvoie l'état courant du téléphone.
     *
     * @return l'état courant du téléphone
     */
    public PhoneState getState() {
        return state;
    }

    /**
     * Change l'état du téléphone. Réservé au {@link Switchboard}.
     *
     * @param state le nouvel état
     */
    void setState(PhoneState state) {
        this.state = state;
    }

    /**
     * Renvoie le numéro de renvoi sur occupation (F2).
     *
     * @return le numéro de renvoi sur occupation (F2), ou {@code null} si aucun
     */
    public String getForwardOnBusyNumber() {
        return forwardOnBusyNumber;
    }

    /**
     * Règle le renvoi sur occupation (F2). Le renvoi n'est appliqué que si
     * {@link Feature#F2_CFB} est activée sur le central.
     *
     * @param forwardOnBusyNumber numéro vers lequel renvoyer les appels quand le
     *                            téléphone est occupé, ou {@code null} pour aucun renvoi
     */
    public void setForwardOnBusyNumber(String forwardOnBusyNumber) {
        this.forwardOnBusyNumber = forwardOnBusyNumber;
    }

    /**
     * Indique si l'abonné a activé le double appel (F3).
     *
     * @return {@code true} si l'abonné a activé le double appel (F3)
     */
    public boolean isCallWaitingEnabled() {
        return callWaitingEnabled;
    }

    /**
     * Active ou désactive le double appel (F3) pour ce téléphone. Il n'est appliqué
     * que si {@link Feature#F3_CW} est activée sur le central.
     *
     * @param callWaitingEnabled {@code true} pour accepter un double appel
     */
    public void setCallWaitingEnabled(boolean callWaitingEnabled) {
        this.callWaitingEnabled = callWaitingEnabled;
    }

    /**
     * Indique si un double appel (F3) est en attente de bascule.
     *
     * @return {@code true} si un double appel (F3) attend que l'abonné appuie sur FLASH
     */
    public boolean hasCallWaitingAlert() {
        return callWaitingAlert;
    }

    /**
     * Allume ou éteint le signal de double appel. Réservé au {@link Switchboard}.
     *
     * @param callWaitingAlert {@code true} si un double appel attend
     */
    void setCallWaitingAlert(boolean callWaitingAlert) {
        this.callWaitingAlert = callWaitingAlert;
    }

    @Override
    public String toString() {
        return "Phone(" + number + ", " + state + ")";
    }
}
