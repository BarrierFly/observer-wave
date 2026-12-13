package peoplecanfly.observerwave.client;

/** An axis-aligned marker box around a selected observer. */
public record Marker(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, int argb) {
}
