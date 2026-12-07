package com.svg2three.svg;

/**
 * A minimal 2D affine transform stored in SVG matrix order:
 * [ a c e ]
 * [ b d f ]
 */
public final class Transform2D {

    public static final Transform2D IDENTITY = new Transform2D(1, 0, 0, 1, 0, 0);

    private final double a;
    private final double b;
    private final double c;
    private final double d;
    private final double e;
    private final double f;

    public Transform2D(double a, double b, double c, double d, double e, double f) {
        this.a = a;
        this.b = b;
        this.c = c;
        this.d = d;
        this.e = e;
        this.f = f;
    }

    /** Returns this × other, i.e. other is applied to a point first. */
    public Transform2D multiply(Transform2D other) {
        return new Transform2D(
                a * other.a + c * other.b,
                b * other.a + d * other.b,
                a * other.c + c * other.d,
                b * other.c + d * other.d,
                a * other.e + c * other.f + e,
                b * other.e + d * other.f + f
        );
    }

    public double[] apply(double x, double y) {
        return new double[]{a * x + c * y + e, b * x + d * y + f};
    }

    public double scaleX() {
        return Math.hypot(a, b);
    }

    public double scaleY() {
        return Math.hypot(c, d);
    }
}
