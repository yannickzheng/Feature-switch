package pots;

import java.util.HashSet;
import java.util.Set;

/**
 * Gère les feature toggles actifs sur le central.
 */
public class FeatureFlags {

    private final Set<Feature> enabledFeatures = new HashSet<>();

    public void enable(Feature feature) {
        enabledFeatures.add(feature);
    }

    public void disable(Feature feature) {
        enabledFeatures.remove(feature);
    }

    public boolean isEnabled(Feature feature) {
        return enabledFeatures.contains(feature);
    }

    public void disableAll() {
        enabledFeatures.clear();
    }

    public void enableOnly(Feature... features) {
        disableAll();
        for (Feature f : features) {
            enable(f);
        }
    }

    @Override
    public String toString() {
        return enabledFeatures.toString();
    }
}
