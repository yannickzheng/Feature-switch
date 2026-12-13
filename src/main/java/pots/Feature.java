package pots;

/**
 * Catalogue des features téléphoniques pouvant être activées par feature toggle.
 * <p>
 * Une feature n'a d'effet que si elle est activée dans les {@link FeatureFlags}
 * du {@link Switchboard}. Seules F2 et F3 sont implémentées pour l'instant.
 */
public enum Feature {
    /** Renvoi d'appel inconditionnel (Call Forwarding Unconditional). Non implémenté. */
    F1_CFU,
    /** Renvoi d'appel sur occupation (Call Forwarding on Busy). */
    F2_CFB,
    /** Double appel (Call Waiting). */
    F3_CW,
    /** Conférence à trois (Three-Way Calling). Non implémenté. */
    F4_TWC,
    /** Filtrage des appels sortants (Originating Call Screening). Non implémenté. */
    F5_OCS,
    /** Filtrage des appels entrants (Terminating Call Screening). Non implémenté. */
    F6_TCS,
    /** Présentation du numéro (Caller ID). Non implémenté. */
    F7_CND,
    /** Rappel automatique (Automatic Recall). Non implémenté. */
    F8_AR
}
