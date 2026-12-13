package peoplecanfly.observerwave.model;

import java.util.Objects;

/** Dimension plus block position. Kept free of Minecraft types so the model can be unit-tested. */
public record ObserverKey(String dimension, int x, int y, int z) {

    public ObserverKey {
        Objects.requireNonNull(dimension, "dimension");
    }

    public String posString() {
        return this.x + " " + this.y + " " + this.z;
    }
}
