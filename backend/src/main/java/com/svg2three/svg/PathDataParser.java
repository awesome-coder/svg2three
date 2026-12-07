package com.svg2three.svg;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Flattens SVG path data into polylines. Supports the full set of path
 * commands used by industrial drawings: M L H V C S Q T A Z (absolute and
 * relative). Curves are sampled densely enough for extrusion at demo scale.
 */
public final class PathDataParser {

    private static final int CUBIC_STEPS = 18;
    private static final int QUAD_STEPS = 14;

    private final String data;
    private int index;
    private final List<List<double[]>> subpaths = new ArrayList<>();

    private double x;
    private double y;
    private double startX;
    private double startY;
    private double lastControlX;
    private double lastControlY;
    private char lastCommand;
    private List<double[]> current;

    private PathDataParser(String data) {
        this.data = data;
    }

    public static List<List<double[]>> parse(String d) {
        if (d == null || d.isBlank()) {
            return List.of();
        }
        PathDataParser parser = new PathDataParser(d);
        parser.run();
        return parser.subpaths;
    }

    private void run() {
        char command = 0;
        while (true) {
            skipSeparators();
            if (index >= data.length()) {
                break;
            }
            char ch = data.charAt(index);
            if (Character.isLetter(ch)) {
                command = ch;
                index++;
            } else if (command == 0) {
                throw error("Path data must start with a command");
            } else if (command == 'M') {
                command = 'L';
            } else if (command == 'm') {
                command = 'l';
            }
            if (command == 'Z' || command == 'z') {
                close();
                lastCommand = command;
                continue;
            }
            readCommand(command);
            lastCommand = command;
        }
    }

    private void readCommand(char command) {
        switch (Character.toUpperCase(command)) {
            case 'M' -> move(command == 'm');
            case 'L' -> line(command == 'l');
            case 'H' -> horizontal(command == 'h');
            case 'V' -> vertical(command == 'v');
            case 'C' -> cubic(command == 'c');
            case 'S' -> smoothCubic(command == 's');
            case 'Q' -> quad(command == 'q');
            case 'T' -> smoothQuad(command == 't');
            case 'A' -> arc(command == 'a');
            default -> throw error("Unsupported path command: " + command);
        }
    }

    private void move(boolean relative) {
        double nx = number();
        double ny = number();
        if (relative) {
            nx += x;
            ny += y;
        }
        x = nx;
        y = ny;
        startX = nx;
        startY = ny;
        current = new ArrayList<>();
        current.add(new double[]{x, y});
        subpaths.add(current);
        lastControlX = x;
        lastControlY = y;
    }

    private void line(boolean relative) {
        double nx = number();
        double ny = number();
        if (relative) {
            nx += x;
            ny += y;
        }
        ensureSubpath();
        current.add(new double[]{nx, ny});
        x = nx;
        y = ny;
        lastControlX = x;
        lastControlY = y;
    }

    private void horizontal(boolean relative) {
        double nx = number() + (relative ? x : 0);
        ensureSubpath();
        current.add(new double[]{nx, y});
        x = nx;
        lastControlX = x;
        lastControlY = y;
    }

    private void vertical(boolean relative) {
        double ny = number() + (relative ? y : 0);
        ensureSubpath();
        current.add(new double[]{x, ny});
        y = ny;
        lastControlX = x;
        lastControlY = y;
    }

    private void cubic(boolean relative) {
        double x1 = number() + (relative ? x : 0);
        double y1 = number() + (relative ? y : 0);
        double x2 = number() + (relative ? x : 0);
        double y2 = number() + (relative ? y : 0);
        double nx = number() + (relative ? x : 0);
        double ny = number() + (relative ? y : 0);
        ensureSubpath();
        sampleCubic(x, y, x1, y1, x2, y2, nx, ny);
        x = nx;
        y = ny;
        lastControlX = x2;
        lastControlY = y2;
    }

    private void smoothCubic(boolean relative) {
        double x1;
        double y1;
        if (lastCommand == 'C' || lastCommand == 'c' || lastCommand == 'S' || lastCommand == 's') {
            x1 = 2 * x - lastControlX;
            y1 = 2 * y - lastControlY;
        } else {
            x1 = x;
            y1 = y;
        }
        double x2 = number() + (relative ? x : 0);
        double y2 = number() + (relative ? y : 0);
        double nx = number() + (relative ? x : 0);
        double ny = number() + (relative ? y : 0);
        ensureSubpath();
        sampleCubic(x, y, x1, y1, x2, y2, nx, ny);
        x = nx;
        y = ny;
        lastControlX = x2;
        lastControlY = y2;
    }

    private void quad(boolean relative) {
        double qx = number() + (relative ? x : 0);
        double qy = number() + (relative ? y : 0);
        double nx = number() + (relative ? x : 0);
        double ny = number() + (relative ? y : 0);
        ensureSubpath();
        sampleQuad(x, y, qx, qy, nx, ny);
        x = nx;
        y = ny;
        lastControlX = qx;
        lastControlY = qy;
    }

    private void smoothQuad(boolean relative) {
        double qx;
        double qy;
        if (lastCommand == 'Q' || lastCommand == 'q' || lastCommand == 'T' || lastCommand == 't') {
            qx = 2 * x - lastControlX;
            qy = 2 * y - lastControlY;
        } else {
            qx = x;
            qy = y;
        }
        double nx = number() + (relative ? x : 0);
        double ny = number() + (relative ? y : 0);
        ensureSubpath();
        sampleQuad(x, y, qx, qy, nx, ny);
        x = nx;
        y = ny;
        lastControlX = qx;
        lastControlY = qy;
    }

    private void arc(boolean relative) {
        double rx = number();
        double ry = number();
        double rotation = number();
        boolean largeArc = number() != 0;
        boolean sweep = number() != 0;
        double nx = number() + (relative ? x : 0);
        double ny = number() + (relative ? y : 0);
        ensureSubpath();
        sampleArc(x, y, rx, ry, rotation, largeArc, sweep, nx, ny);
        x = nx;
        y = ny;
        lastControlX = x;
        lastControlY = y;
    }

    private void close() {
        if (current != null && !current.isEmpty()) {
            double[] first = current.get(0);
            double[] last = current.get(current.size() - 1);
            if (Math.abs(first[0] - last[0]) > 1e-6 || Math.abs(first[1] - last[1]) > 1e-6) {
                current.add(new double[]{first[0], first[1]});
            }
        }
        x = startX;
        y = startY;
        lastControlX = x;
        lastControlY = y;
        current = null;
    }

    private void ensureSubpath() {
        if (current == null) {
            current = new ArrayList<>();
            current.add(new double[]{x, y});
            subpaths.add(current);
            startX = x;
            startY = y;
        }
    }

    private void sampleCubic(double x0, double y0, double x1, double y1,
                             double x2, double y2, double x3, double y3) {
        for (int i = 1; i <= CUBIC_STEPS; i++) {
            double t = (double) i / CUBIC_STEPS;
            double mt = 1 - t;
            double px = mt * mt * mt * x0 + 3 * mt * mt * t * x1 + 3 * mt * t * t * x2 + t * t * t * x3;
            double py = mt * mt * mt * y0 + 3 * mt * mt * t * y1 + 3 * mt * t * t * y2 + t * t * t * y3;
            current.add(new double[]{px, py});
        }
    }

    private void sampleQuad(double x0, double y0, double x1, double y1, double x2, double y2) {
        for (int i = 1; i <= QUAD_STEPS; i++) {
            double t = (double) i / QUAD_STEPS;
            double mt = 1 - t;
            double px = mt * mt * x0 + 2 * mt * t * x1 + t * t * x2;
            double py = mt * mt * y0 + 2 * mt * t * y1 + t * t * y2;
            current.add(new double[]{px, py});
        }
    }

    /**
     * Endpoint to centre parameterisation, following the implementation notes
     * in the SVG specification.
     */
    private void sampleArc(double x1, double y1, double rx, double ry, double rotation,
                           boolean largeArc, boolean sweep, double x2, double y2) {
        rx = Math.abs(rx);
        ry = Math.abs(ry);
        if (rx < 1e-9 || ry < 1e-9 || (Math.abs(x1 - x2) < 1e-9 && Math.abs(y1 - y2) < 1e-9)) {
            current.add(new double[]{x2, y2});
            return;
        }
        double phi = Math.toRadians(rotation % 360);
        double cosPhi = Math.cos(phi);
        double sinPhi = Math.sin(phi);

        double dx = (x1 - x2) / 2;
        double dy = (y1 - y2) / 2;
        double x1p = cosPhi * dx + sinPhi * dy;
        double y1p = -sinPhi * dx + cosPhi * dy;

        double lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry);
        if (lambda > 1) {
            double factor = Math.sqrt(lambda);
            rx *= factor;
            ry *= factor;
        }

        double rx2 = rx * rx;
        double ry2 = ry * ry;
        double num = rx2 * ry2 - rx2 * y1p * y1p - ry2 * x1p * x1p;
        double den = rx2 * y1p * y1p + ry2 * x1p * x1p;
        double coefficient = den < 1e-12 ? 0 : Math.sqrt(Math.max(0, num / den));
        if (largeArc == sweep) {
            coefficient = -coefficient;
        }
        double cxp = coefficient * (rx * y1p / ry);
        double cyp = coefficient * (-ry * x1p / rx);
        double cx = cosPhi * cxp - sinPhi * cyp + (x1 + x2) / 2;
        double cy = sinPhi * cxp + cosPhi * cyp + (y1 + y2) / 2;

        double ux = (x1p - cxp) / rx;
        double uy = (y1p - cyp) / ry;
        double vx = (-x1p - cxp) / rx;
        double vy = (-y1p - cyp) / ry;
        double theta1 = Math.atan2(uy, ux);
        double delta = Math.atan2(ux * vy - uy * vx, ux * vx + uy * vy);
        if (!sweep && delta > 0) {
            delta -= 2 * Math.PI;
        } else if (sweep && delta < 0) {
            delta += 2 * Math.PI;
        }

        int segments = Math.max(6, (int) Math.ceil(Math.abs(delta) / (Math.PI / 24)));
        for (int i = 1; i <= segments; i++) {
            double theta = theta1 + delta * i / segments;
            double px = cx + rx * Math.cos(theta) * cosPhi - ry * Math.sin(theta) * sinPhi;
            double py = cy + rx * Math.cos(theta) * sinPhi + ry * Math.sin(theta) * cosPhi;
            current.add(new double[]{px, py});
        }
    }

    private double number() {
        skipSeparators();
        int start = index;
        if (index < data.length() && (data.charAt(index) == '-' || data.charAt(index) == '+')) {
            index++;
        }
        boolean digits = false;
        while (index < data.length() && Character.isDigit(data.charAt(index))) {
            index++;
            digits = true;
        }
        if (index < data.length() && data.charAt(index) == '.') {
            index++;
            while (index < data.length() && Character.isDigit(data.charAt(index))) {
                index++;
                digits = true;
            }
        }
        if (!digits) {
            throw error("Expected a number");
        }
        if (index < data.length() && (data.charAt(index) == 'e' || data.charAt(index) == 'E')) {
            int save = index;
            index++;
            if (index < data.length() && (data.charAt(index) == '-' || data.charAt(index) == '+')) {
                index++;
            }
            boolean expDigits = false;
            while (index < data.length() && Character.isDigit(data.charAt(index))) {
                expDigits = true;
                index++;
            }
            if (!expDigits) {
                index = save;
            }
        }
        try {
            return Double.parseDouble(data.substring(start, index));
        } catch (NumberFormatException ex) {
            throw error("Invalid number '" + data.substring(start, index) + "'");
        }
    }

    private void skipSeparators() {
        while (index < data.length()) {
            char ch = data.charAt(index);
            if (Character.isWhitespace(ch) || ch == ',') {
                index++;
            } else {
                break;
            }
        }
    }

    private IllegalArgumentException error(String message) {
        return new IllegalArgumentException(String.format(Locale.ROOT,
                "%s at offset %d in path data", message, index));
    }
}
