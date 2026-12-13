package pots;

import java.util.HashSet;
import java.util.Set;

/**
 * Gère les feature toggles actifs sur le central.
 * <p>
 * Toutes les features sont désactivées à la création. Le {@link Switchboard}
 * consulte {@link #isEnabled(Feature)} avant d'appliquer le comportement d'une feature.
 */
public class FeatureFlags {

    private final Set<Feature> enabledFeatures = new HashSet<>();

    /**
     * Crée un gestionnaire avec toutes les features désactivées.
     */
    public FeatureFlags() {
    }

    /**
     * Active une feature. Sans effet si elle est déjà active.
     *
     * @param feature la feature à activer
     */
    public void enable(Feature feature) {
        enabledFeatures.add(feature);
    }

    /**
     * Désactive une feature. Sans effet si elle est déjà inactive.
     *
     * @param feature la feature à désactiver
     */
    public void disable(Feature feature) {
        enabledFeatures.remove(feature);
    }

    /**
     * Indique si une feature est active.
     *
     * @param feature la feature à tester
     * @return {@code true} si la feature est active
     */
    public boolean isEnabled(Feature feature) {
        return enabledFeatures.contains(feature);
    }

    /**
     * Désactive toutes les features (comportement POTS de base).
     */
    public void disableAll() {
        enabledFeatures.clear();
    }

    /**
     * Active exactement les features données et désactive toutes les autres
     * (pratique pour préparer une configuration de test).
     *
     * @param features les features à activer (aucune pour le POTS de base)
     */
    public void enableOnly(Feature... features) {
        disableAll();
        for (Feature f : features) {
            enable(f);
        }
    }

    /**
     * @return la liste des features actives, par exemple {@code [F2_CFB, F3_CW]}
     */
    @Override
    public String toString() {
        return enabledFeatures.toString();
    }
}
