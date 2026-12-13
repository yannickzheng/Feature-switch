package pots;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Utilisateur simulé qui joue des actions aléatoires sur un ensemble de téléphones.
 * <p>
 * À chaque appel de {@link #step()}, il choisit un téléphone au hasard et lui fait
 * faire une action parmi {@code pickUp}, {@code dial}, {@code hangUp} et {@code flash}.
 * Les numéros composés incluent le numéro du téléphone lui-même et un numéro inconnu,
 * pour explorer aussi les cas d'erreur.
 * <p>
 * Le générateur est initialisé avec une graine : une simulation qui échoue peut donc
 * être rejouée à l'identique. Les dernières actions sont gardées dans un historique
 * pour expliquer un échec.
 */
public class TelephoneUser {

    /** Numéro composé qui ne correspond à aucun téléphone enregistré. */
    static final String UNKNOWN_NUMBER = "999";

    private static final int HISTORY_SIZE = 20;

    private final Random random;
    private final List<Phone> phones;
    private final Deque<String> history = new ArrayDeque<>();

    private Phone lastPhone;
    private String lastAction;

    /**
     * @param seed   graine du générateur aléatoire (pour rejouer une simulation)
     * @param phones téléphones pilotés par l'utilisateur, non vide
     */
    public TelephoneUser(long seed, List<Phone> phones) {
        if (phones.isEmpty()) {
            throw new IllegalArgumentException("Il faut au moins un téléphone");
        }
        this.random = new Random(seed);
        this.phones = List.copyOf(phones);
    }

    /**
     * Donne des réglages F2 / F3 aléatoires à chaque téléphone : renvoi sur occupation
     * vers un autre numéro (ou aucun) et double appel activé ou non.
     */
    public void randomizeSettings() {
        for (Phone phone : phones) {
            phone.setForwardOnBusyNumber(random.nextBoolean() ? randomNumber() : null);
            phone.setCallWaitingEnabled(random.nextBoolean());
        }
    }

    /**
     * Joue une action aléatoire sur un téléphone choisi au hasard.
     */
    public void step() {
        lastPhone = phones.get(random.nextInt(phones.size()));
        switch (random.nextInt(4)) {
            case 0 -> {
                lastAction = "pickUp";
                lastPhone.pickUp();
            }
            case 1 -> {
                String target = randomNumber();
                lastAction = "dial(" + target + ")";
                lastPhone.dial(target);
            }
            case 2 -> {
                lastAction = "hangUp";
                lastPhone.hangUp();
            }
            default -> {
                lastAction = "flash";
                lastPhone.flash();
            }
        }

        if (history.size() == HISTORY_SIZE) {
            history.removeFirst();
        }
        history.addLast(lastPhone.getNumber() + "." + lastAction + " -> " + phones);
    }

    /** @return le téléphone utilisé par la dernière action */
    public Phone getLastPhone() {
        return lastPhone;
    }

    /** @return la dernière action jouée, par exemple {@code "dial(102)"} */
    public String getLastAction() {
        return lastAction;
    }

    /** @return les dernières actions jouées, une par ligne, avec l'état des téléphones */
    public String getHistory() {
        return String.join("\n", history);
    }

    private String randomNumber() {
        int index = random.nextInt(phones.size() + 1);
        return index == phones.size() ? UNKNOWN_NUMBER : phones.get(index).getNumber();
    }
}
