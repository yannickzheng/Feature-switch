package pots;

/**
 * États possibles d'un {@link Phone}. Les transitions sont gérées par le {@link Switchboard}.
 */
public enum PhoneState {
    /** Raccroché, au repos. */
    IDLE,
    /** Décroché, prêt à composer un numéro. */
    DIAL_TONE,
    /** Le téléphone sonne sur un appel entrant. */
    RINGING,
    /** L'appelant attend que le destinataire décroche (sonnerie ou double appel). */
    WAITING_ANSWER,
    /** En communication avec un correspondant. */
    CONNECTED,
    /** Tonalité d'occupation (appel impossible ou rejeté). */
    BUSY_TONE,
    /** Le correspondant a raccroché, il faut raccrocher à son tour. */
    DISCONNECTED,
    /** Mis en attente par son correspondant (F3). */
    ON_HOLD
}
