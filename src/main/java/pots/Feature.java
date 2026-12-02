package pots;

/**
 * Catalogue des 8 fonctionnalités téléphoniques du projet (Table 1 du cadrage).
 */
public enum Feature {
    F1_CFU("Call Forwarding Unconditional (Renvoi inconditionnel)"),
    F2_CFB("Call Forwarding on Busy (Renvoi sur occupation)"),
    F3_CW("Call Waiting (Double appel)"),
    F4_TWC("Three-Way Calling (Appel à 3)"),
    F5_OCS("Originating Call Screening (Liste noire sortante)"),
    F6_TCS("Terminating Call Screening (Liste noire entrante)"),
    F7_CND("Caller ID (Affichage du numéro appelant)"),
    F8_AR("Automatic Recall (Rappel automatique)");

    private final String description;

    Feature(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
