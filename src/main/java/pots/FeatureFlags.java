package pots;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gestionnaire des interrupteurs (Feature Toggles) permettant d'activer ou désactiver
 * dynamiquement chacune des 8 fonctionnalités avant ou pendant un test.
 */
public class FeatureFlags {

    private final Map<Feature, Boolean> flags = new EnumMap<>(Feature.class);

    public FeatureFlags() {
        disableAll();
    }

    public void set(Feature feature, boolean enabled) {
        flags.put(feature, enabled);
    }

    public void enable(Feature feature) {
        flags.put(feature, true);
    }

    public void disable(Feature feature) {
        flags.put(feature, false);
    }

    public boolean isEnabled(Feature feature) {
        return flags.getOrDefault(feature, false);
    }

    public void disableAll() {
        for (Feature f : Feature.values()) {
            flags.put(f, false);
        }
    }

    public void enableOnly(Feature... featuresToEnable) {
        disableAll();
        for (Feature f : featuresToEnable) {
            flags.put(f, true);
        }
    }

    public Set<Feature> getEnabledFeatures() {
        return flags.entrySet().stream()
                .filter(Map.Entry::getValue)
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    /**
     * Crée une configuration à partir d'un masque binaire (0 à 255 pour les 8 features),
     * utile pour les campagnes de tests exhaustifs (2^8 = 256 combinaisons).
     */
    public static FeatureFlags fromBitmask(int mask) {
        FeatureFlags config = new FeatureFlags();
        Feature[] values = Feature.values();
        for (int i = 0; i < values.length; i++) {
            boolean active = ((mask >> i) & 1) == 1;
            config.set(values[i], active);
        }
        return config;
    }

    @Override
    public String toString() {
        return "FeatureFlags" + getEnabledFeatures();
    }
}
