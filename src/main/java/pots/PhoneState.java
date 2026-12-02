package pots;

/**
 * États possibles d'un téléphone dans le système de base POTS (Section 3.2 du cadrage).
 */
public enum PhoneState {
    /** Téléphone raccroché, au repos. */
    IDLE,
    /** Téléphone décroché, prêt à composer un numéro. */
    DIAL_TONE,
    /** Le téléphone sonne (il reçoit un appel). */
    RINGING,
    /** L'appelant attend que son correspondant décroche. */
    WAITING_ANSWER,
    /** Deux téléphones sont en communication. */
    CONNECTED,
    /** Tonalité d'occupation (numéro appelé déjà pris ou invalide). */
    BUSY_TONE,
    /** Le correspondant a raccroché, la ligne est coupée. */
    DISCONNECTED,
    /** Téléphone mis en attente (double appel ou conférence). */
    ON_HOLD
}
