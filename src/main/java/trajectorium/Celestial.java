package trajectorium;

import javafx.scene.paint.Color;

import java.util.List;

/** Небесное тело: масса, положение и состояние метода Верле. */
public class Celestial {
    private double mass;
    private String name;
    private double xPos;
    private double yPos;
    private double xPrev;
    private double yPrev;
    private double canvasRadius;
    private double realRadius;
    private Color col;

    private final Trail trail;

    public Celestial(String n, double m, double x, double y, double vx, double vy,
              double canvRad, Color col, List<Celestial> other, double dt, double scale) {
        Check.text(n, "имя тела", Limits.MAX_NAME_LENGTH);
        Check.positiveAtMost(m, Limits.MAX_ABS, "масса");
        Check.inRange(x, -Limits.MAX_ABS, Limits.MAX_ABS, "координата x");
        Check.inRange(y, -Limits.MAX_ABS, Limits.MAX_ABS, "координата y");
        Check.inRange(vx, -Limits.MAX_ABS, Limits.MAX_ABS, "скорость vx");
        Check.inRange(vy, -Limits.MAX_ABS, Limits.MAX_ABS, "скорость vy");
        Check.positiveAtMost(canvRad, Limits.MAX_RADIUS_PX, "радиус на экране");
        Check.notNull(col, "цвет");
        Check.notNull(other, "список тел");
        Check.positive(dt, "шаг dt");
        Check.positive(scale, "масштаб");

        this.name = n;
        this.mass = m;
        this.xPos = x;
        this.yPos = y;
        this.canvasRadius = canvRad;
        this.realRadius = canvasRadius / scale;
        this.col = col;

        this.trail = new Trail(150);

        double[] a0 = acceleration(this, other);
        this.xPrev = x - vx * dt + a0[0] * dt * dt / 2;
        this.yPrev = y - vy * dt + a0[1] * dt * dt / 2;
    }

    static double[] acceleration(Celestial target, List<Celestial> others) {
        double ax = 0;
        double ay = 0;
        for (Celestial c: others) {
            if (c == target) continue;
            double dx = c.getPos()[0] - target.getPos()[0];
            double dy = c.getPos()[1] - target.getPos()[1];
            double r = Math.sqrt(dx * dx + dy * dy);
            double factor = CelestialFactory.G * c.mass / Math.pow(r, 3);
            ax += factor * dx;
            ay += factor * dy;
        }
        return new double[]{ax, ay};
    }

    void setState(double x, double y, double xPrev, double yPrev) {
        this.xPos = x;
        this.yPos = y;
        this.xPrev = xPrev;
        this.yPrev = yPrev;
        trail.addPoint(xPos, yPos);
    }

    public double screenX(double origX, double scale) {
        return origX + xPos * scale;
    }

    public double screenY(double origY, double scale) {
        return origY + yPos * scale;
    }

    public double getMass() {
        return mass;
    }
    public void setMass(double newMass) {
        mass = Check.positiveAtMost(newMass, Limits.MAX_ABS, "масса");
    }

    public String getName() {
        return name;
    }
    public void setName(String newName) {
        name = newName;
    }

    public double[] getPos() {
        return new double[]{xPos, yPos};
    }
    public void setPos(double x, double y) {
        xPos = Check.inRange(x, -Limits.MAX_ABS, Limits.MAX_ABS, "координата x");
        yPos = Check.inRange(y, -Limits.MAX_ABS, Limits.MAX_ABS, "координата y");
    }

    public double[] getPrevPos() {
        return new double[]{xPrev, yPrev};
    }

    public double[] getVelocity(double dt, List<Celestial> all) {
        double[] a = acceleration(this, all);
        return new double[] {(xPos - xPrev) / dt + a[0] * dt / 2,
                             (yPos - yPrev) / dt + a[1] * dt / 2};
    }

    public double[] getVelocity(double dt) {
        double vx = (xPos - xPrev) / dt;
        double vy = (yPos - yPrev) / dt;
        return new double[]{vx, vy};
    }

    public void setVelocity(double vx, double vy, List<Celestial> all, double dt) {
        double[] a = acceleration(this, all);
        xPrev = xPos - vx * dt + a[0] * dt * dt / 2;
        yPrev = yPos - vy * dt + a[1] * dt * dt / 2;
    }

    public double getCanvasRadius() {
        return canvasRadius;
    }
    public void setCanvasRadius(double newRad) {
        canvasRadius = newRad;
    }

    public double getRealRadius() { return realRadius; }
    public void setRealRadius(double realRadius) { this.realRadius = realRadius; }

    public Color getColor() { return col; }
    public void setColor(Color col) { this.col = col; }

    public Trail getTrail() {
        return trail;
    }
}
