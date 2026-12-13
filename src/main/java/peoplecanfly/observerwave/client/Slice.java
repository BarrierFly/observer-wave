package peoplecanfly.observerwave.client;

/** One horizontal spectrum slice, independent of any renderer API. */
public record Slice(double x, double y, double z, float thickness, int argb) {

    public double distanceSq(double cameraX, double cameraY, double cameraZ) {
        double dx = this.x - cameraX;
        double dy = this.y - cameraY;
        double dz = this.z - cameraZ;
        return dx * dx + dy * dy + dz * dz;
    }
}
