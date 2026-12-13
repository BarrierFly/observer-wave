package peoplecanfly.observerwave.config;

import java.util.Locale;

/**
 * Time units exposed to the user. {@code ticks} and {@code phase} are tick boundaries;
 * {@code queue}, {@code updates} and {@code steps} are client-observable event boundaries.
 *
 * <p>The names mirror MicroTimingReplay's step units, but this mod does not depend on MTR.
 * Because MTR's non-tick units describe server event boundaries that a client cannot see,
 * they are approximated with the client-side events listed in the README.
 */
public enum TimeUnit {
    TICKS,
    PHASE,
    QUEUE,
    UPDATES,
    STEPS;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean isTickBoundary() {
        return this == TICKS || this == PHASE || this == QUEUE;
    }

    public boolean isEventBoundary() {
        return this == UPDATES || this == STEPS;
    }

    public static TimeUnit parse(String value) {
        if (value != null) {
            for (TimeUnit unit : values()) {
                if (unit.name().equalsIgnoreCase(value) || unit.id().equalsIgnoreCase(value)) {
                    return unit;
                }
            }
        }
        return QUEUE;
    }
}
