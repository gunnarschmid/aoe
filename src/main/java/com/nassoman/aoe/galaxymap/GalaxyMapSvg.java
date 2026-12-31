package com.nassoman.aoe.galaxymap;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.report.TurnReportService;
import org.springframework.web.util.HtmlUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Draws a {@link GalaxyMap} as SVG on a blank canvas (UC-035 BR-06): planets in their owner's
 * colour (BR-04), paler when not seen in this turn (BR-02), fleets in orbit and in transit and
 * cargo (BR-05). Colours and layers are styled in {@code styles.css} through class names.
 */
public final class GalaxyMapSvg {

    static final int PLANET_RADIUS = 14;
    private static final int MARGIN = 28;
    private static final int NAME_GAP = 6;
    private static final int ORBIT_LINE = 17;
    static final int BADGE_RADIUS = 9;

    /** Where a planet's name goes when to its right it would run into a neighbour. */
    private enum Side { RIGHT, LEFT, ABOVE, BELOW }

    private static final Map<Integer, Side> NAME_SIDES = Map.of(
            3, Side.BELOW, 7, Side.ABOVE, 11, Side.ABOVE, 13, Side.LEFT, 15, Side.BELOW, 29, Side.BELOW, 27, Side.ABOVE, 38, Side.LEFT,
            40, Side.BELOW);

    private GalaxyMapSvg() {
    }

    public static String render(GalaxyMap map) {
        Map<Integer, GalaxyMap.Planet> planets = map.planets().stream()
                .collect(Collectors.toMap(GalaxyMap.Planet::number, p -> p));
        Map<Integer, String> owners = new HashMap<>();
        map.empires().forEach(e -> owners.put(e.playerNumber(), Texts.t("map.owner", e.rulerName(), e.playerNumber())));
        owners.put(0, Texts.t("map.neutral"));
        Layout layout = new Layout();

        StringBuilder names = new StringBuilder("<g class=\"layer-names\">");
        for (GalaxyMap.Planet p : map.planets()) {
            layout.take(Box.around(p.x(), p.y(), PLANET_RADIUS + 2));
            Side side = side(p);
            int x = switch (side) {
                case RIGHT -> p.x() + PLANET_RADIUS + NAME_GAP;
                case LEFT -> p.x() - PLANET_RADIUS - NAME_GAP;
                default -> p.x();
            };
            int y = switch (side) {
                case ABOVE -> p.y() - PLANET_RADIUS - 12;
                case BELOW -> p.y() + PLANET_RADIUS + 12;
                default -> p.y();
            };
            String anchor = switch (side) {
                case RIGHT -> "start";
                case LEFT -> "end";
                default -> "middle";
            };
            layout.take(Box.text(x, y, nameWidth(p.name()), 18, anchor));
            names.append("<text class=\"planet-name owned owner-").append(p.owner()).append("\" data-name=\"")
                    .append(p.number()).append("\" x=\"").append(x)
                    .append("\" y=\"").append(y).append("\" text-anchor=\"").append(anchor).append("\">")
                    .append(escape(p.name())).append("</text>");
        }
        names.append("</g>");

        List<Route> routes = new ArrayList<>();
        for (GalaxyMap.Cargo c : map.cargo()) {
            routes.add(new Route(planets.get(c.origin()), planets.get(c.destination()), c.turnsRemaining(), c.turns(),
                    "cargo", c.type() + "×" + c.ships() + " " + stage(c.turnsRemaining(), true),
                    Texts.t("map.cargoRoute", c.ships(), c.type(), c.good(), name(planets.get(c.origin())),
                            name(planets.get(c.destination())), stage(c.turnsRemaining(), true)), true));
        }
        for (GalaxyMap.Fleet f : map.fleets()) {
            if (!f.inOrbit()) {
                routes.add(new Route(planets.get(f.origin()), planets.get(f.destination()), f.turnsRemaining(), f.turns(),
                        "fleet owned owner-" + f.owner() + " source-" + f.source().name().toLowerCase(Locale.ROOT),
                        f.fighters() + "/" + f.transporters() + " " + stage(f.turnsRemaining(), false),
                        Texts.t("map.fleetRoute", owner(owners, f.owner()), ships(f), name(planets.get(f.origin())),
                                name(planets.get(f.destination())), stage(f.turnsRemaining(), false)) + sourceNote(f.source()), false));
            }
        }
        routes.forEach(r -> r.takeLine(layout));
        StringBuilder cargo = new StringBuilder("<g class=\"layer-cargo\">");
        StringBuilder transit = new StringBuilder("<g class=\"layer-transit\">");
        routes.forEach(r -> r.draw(r.cargo() ? cargo : transit, layout));
        cargo.append("</g>");
        transit.append("</g>");

        StringBuilder orbit = new StringBuilder("<g class=\"layer-orbit\">");
        Map<Integer, List<GalaxyMap.Fleet>> orbits = map.fleets().stream().filter(GalaxyMap.Fleet::inOrbit)
                .collect(Collectors.groupingBy(GalaxyMap.Fleet::destination, TreeMap::new, Collectors.toList()));
        orbits.forEach((planet, list) -> {
            GalaxyMap.Planet p = planets.get(planet);
            List<String> texts = list.stream()
                    .map(f -> f.source() == GalaxyMap.Source.SPIED ? Texts.t("map.orbitSpied", f.fighters(), f.transporters())
                            : f.fighters() + "/" + f.transporters())
                    .toList();
            double width = 13 + texts.stream().mapToDouble(GalaxyMapSvg::labelWidth).max().orElse(0);
            double height = ORBIT_LINE * list.size();
            Box block = layout.place(orbitCandidates(p, width, height));
            for (int i = 0; i < list.size(); i++) {
                GalaxyMap.Fleet f = list.get(i);
                double y = block.y1() + ORBIT_LINE * (i + 0.5);
                orbit.append("<g class=\"orbit owned owner-").append(f.owner()).append(" source-")
                        .append(f.source().name().toLowerCase(Locale.ROOT)).append("\"><title>")
                        .append(escape(Texts.t("map.orbitAt", owner(owners, f.owner()), ships(f), name(p)) + sourceNote(f.source())))
                        .append("</title><circle class=\"orbit-dot\" cx=\"").append(num(block.x1() + 5)).append("\" cy=\"")
                        .append(num(y)).append("\" r=\"5\"/><text class=\"orbit-label\" x=\"").append(num(block.x1() + 13))
                        .append("\" y=\"").append(num(y)).append("\">").append(escape(texts.get(i))).append("</text></g>");
            }
        });
        orbit.append("</g>");

        StringBuilder svg = new StringBuilder();
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" class=\"galaxy-map-svg\" viewBox=\"")
                .append(-MARGIN).append(' ').append(-MARGIN).append(' ')
                .append(GalaxyMap.WIDTH + 2 * MARGIN).append(' ').append(GalaxyMap.HEIGHT + 2 * MARGIN)
                .append("\" preserveAspectRatio=\"xMidYMid meet\" role=\"img\" aria-label=\"")
                .append(escape(Texts.t("map.svgLabel", map.turnNumber()))).append("\">");
        svg.append(cargo).append(transit).append("<g class=\"layer-planets\">");
        for (GalaxyMap.Planet p : map.planets()) {
            String classes = "planet owned owner-" + p.owner() + (p.current() ? "" : " stale")
                    + (map.viewer() != 0 && p.owner() == map.viewer() ? " own" : "");
            String title = p.number() + " " + p.name() + " · " + owner(owners, p.owner())
                    + (p.current() ? "" : Texts.t("map.titleLastSeen", p.lastSeen()));
            svg.append("<g class=\"").append(classes).append("\" data-planet=\"").append(p.number())
                    .append("\" data-owner=\"").append(p.owner()).append("\" tabindex=\"0\" role=\"button\" aria-label=\"")
                    .append(escape(title)).append("\"><title>").append(escape(title)).append("</title>")
                    .append("<circle class=\"planet-hit\" cx=\"").append(p.x()).append("\" cy=\"").append(p.y())
                    .append("\" r=\"").append(PLANET_RADIUS + 8).append("\"/>")
                    .append("<circle class=\"planet-body\" cx=\"").append(p.x()).append("\" cy=\"").append(p.y())
                    .append("\" r=\"").append(PLANET_RADIUS).append("\"/>")
                    .append("<text class=\"planet-number\" x=\"").append(p.x()).append("\" y=\"").append(p.y())
                    .append("\">").append(p.number()).append("</text></g>");
        }
        svg.append("</g>").append(names).append(orbit).append(travel(map, layout));
        return svg.append("</svg>").toString();
    }

    /**
     * Travel times (BR-10, BR-11): an empty badge at a free corner of every planet and an empty
     * group for the dashed line; {@code galaxy-map.js} fills them for the planet selected.
     */
    private static String travel(GalaxyMap map, Layout layout) {
        StringBuilder svg = new StringBuilder("<g class=\"layer-travel\" aria-hidden=\"true\"><g class=\"travel-line\"></g>");
        double d = (PLANET_RADIUS + 1) / Math.sqrt(2);
        for (GalaxyMap.Planet p : map.planets()) {
            List<Box> corners = new ArrayList<>();
            for (double[] c : new double[][] {{1, -1}, {-1, -1}, {1, 1}, {-1, 1}}) {
                corners.add(Box.around(p.x() + c[0] * d, p.y() + c[1] * d, BADGE_RADIUS));
            }
            Box b = layout.place(corners);
            double cx = (b.x1() + b.x2()) / 2;
            double cy = (b.y1() + b.y2()) / 2;
            svg.append("<g class=\"travel-badge owned owner-").append(p.owner()).append("\" data-badge=\"").append(p.number()).append("\"><circle cx=\"")
                    .append(num(cx)).append("\" cy=\"").append(num(cy)).append("\" r=\"").append(BADGE_RADIUS)
                    .append("\"/><text x=\"").append(num(cx)).append("\" y=\"").append(num(cy)).append("\"></text></g>");
        }
        return svg.append("</g>").toString();
    }

    /** Where the ships in orbit at a planet may go, best first: left of it, then around it. */
    private static List<Box> orbitCandidates(GalaxyMap.Planet p, double w, double h) {
        double r = PLANET_RADIUS;
        double left = p.x() - r - 4 - w;
        double below = side(p) == Side.BELOW ? p.y() + r + 22 : p.y() + r + 3;
        double above = side(p) == Side.ABOVE ? p.y() - r - 22 - h : p.y() - r - 3 - h;
        double nameEnd = side(p) == Side.RIGHT ? p.x() + r + NAME_GAP + nameWidth(p.name()) + 6 : p.x() + r + 4;
        return List.of(
                new Box(left, p.y() - h / 2, left + w, p.y() + h / 2),
                new Box(p.x() - w / 2, below, p.x() + w / 2, below + h),
                new Box(left, p.y() + r - 4, left + w, p.y() + r - 4 + h),
                new Box(left, p.y() - r + 4 - h, left + w, p.y() - r + 4),
                new Box(p.x() - w / 2, above, p.x() + w / 2, above + h),
                new Box(nameEnd, p.y() - h / 2, nameEnd + w, p.y() + h / 2),
                new Box(p.x() + r + 4, p.y() + r - 4, p.x() + r + 4 + w, p.y() + r - 4 + h));
    }

    /** A line from origin to destination with an arrowhead and a marker for where the ships are now. */
    private record Route(GalaxyMap.Planet from, GalaxyMap.Planet to, int turnsRemaining, int turns, String classes,
                         String label, String title, boolean cargo) {

        double progress() {
            return Math.clamp((turns - turnsRemaining + 0.5) / Math.max(1, turns), 0.3, 0.7);
        }

        /** The line keeps other labels off it; sampled as small boxes along its length. */
        void takeLine(Layout layout) {
            double length = Math.hypot(to.x() - from.x(), to.y() - from.y());
            for (double d = PLANET_RADIUS + 4; d < length - PLANET_RADIUS - 4; d += 6) {
                double t = d / length;
                layout.take(Box.around(from.x() + (to.x() - from.x()) * t, from.y() + (to.y() - from.y()) * t, 3));
            }
        }

        void draw(StringBuilder svg, Layout layout) {
            double dx = to.x() - from.x();
            double dy = to.y() - from.y();
            double length = Math.hypot(dx, dy);
            if (length < 1) {
                return;
            }
            double ux = dx / length;
            double uy = dy / length;
            double gap = PLANET_RADIUS + 4;
            double x1 = from.x() + ux * gap;
            double y1 = from.y() + uy * gap;
            double x2 = to.x() - ux * (gap + 2);
            double y2 = to.y() - uy * (gap + 2);
            double mx = from.x() + dx * progress();
            double my = from.y() + dy * progress();
            // the label beside the line, where it is free: right of it on the screen first, then left, then further along
            double width = labelWidth(label);
            List<Box> candidates = new ArrayList<>();
            for (double shift : new double[] {0, 0.15, -0.15}) {
                double px = mx + dx * shift;
                double py = my + dy * shift;
                for (int sideOfLine : new int[] {1, -1}) {
                    double nx = (uy <= 0 ? -uy : uy) * sideOfLine;
                    double ny = (uy <= 0 ? ux : -ux) * sideOfLine;
                    double cx = px + nx * (10 + width / 2 * Math.abs(nx));
                    double cy = py + ny * (10 + 8 * Math.abs(ny));
                    candidates.add(new Box(cx - width / 2, cy - 8, cx + width / 2, cy + 8));
                }
            }
            Box box = layout.place(candidates);
            // arrowhead at the destination end
            double hx = x2 - ux * 9;
            double hy = y2 - uy * 9;
            svg.append("<g class=\"route ").append(classes).append("\"><title>").append(escape(title)).append("</title>")
                    .append("<line class=\"route-line\" x1=\"").append(num(x1)).append("\" y1=\"").append(num(y1))
                    .append("\" x2=\"").append(num(x2)).append("\" y2=\"").append(num(y2)).append("\"/>")
                    .append("<polygon class=\"route-head\" points=\"").append(num(x2)).append(',').append(num(y2)).append(' ')
                    .append(num(hx - uy * 4.5)).append(',').append(num(hy + ux * 4.5)).append(' ')
                    .append(num(hx + uy * 4.5)).append(',').append(num(hy - ux * 4.5)).append("\"/>")
                    .append("<circle class=\"route-marker\" cx=\"").append(num(mx)).append("\" cy=\"").append(num(my))
                    .append("\" r=\"4\"/>")
                    .append("<text class=\"route-label\" x=\"").append(num((box.x1() + box.x2()) / 2)).append("\" y=\"")
                    .append(num((box.y1() + box.y2()) / 2)).append("\" text-anchor=\"middle\">").append(escape(label))
                    .append("</text></g>");
        }
    }

    /** A rectangle on the canvas that a label, a name or a planet takes. */
    private record Box(double x1, double y1, double x2, double y2) {

        static Box around(double x, double y, double r) {
            return new Box(x - r, y - r, x + r, y + r);
        }

        static Box text(double x, double y, double width, double height, String anchor) {
            double left = switch (anchor) {
                case "start" -> x;
                case "end" -> x - width;
                default -> x - width / 2;
            };
            return new Box(left, y - height / 2, left + width, y + height / 2);
        }

        boolean overlaps(Box o) {
            return x1 < o.x2 && o.x1 < x2 && y1 < o.y2 && o.y1 < y2;
        }

        boolean onCanvas() {
            return x1 >= -MARGIN && y1 >= -MARGIN && x2 <= GalaxyMap.WIDTH + MARGIN && y2 <= GalaxyMap.HEIGHT + MARGIN;
        }
    }

    /** Greedy label placement: each label takes the first candidate that is free, else the least crowded one. */
    private static final class Layout {
        private final List<Box> taken = new ArrayList<>();

        void take(Box box) {
            taken.add(box);
        }

        Box place(List<Box> candidates) {
            Box best = candidates.getFirst();
            long fewest = Long.MAX_VALUE;
            for (Box candidate : candidates) {
                long overlaps = candidate.onCanvas() ? taken.stream().filter(candidate::overlaps).count() : Long.MAX_VALUE - 1;
                if (overlaps < fewest) {
                    best = candidate;
                    fewest = overlaps;
                }
                if (overlaps == 0) {
                    break;
                }
            }
            taken.add(best);
            return best;
        }
    }

    private static double nameWidth(String name) {
        return name.length() * 8.2;
    }

    private static double labelWidth(String label) {
        return label.length() * 7.4;
    }

    private static Side side(GalaxyMap.Planet p) {
        Side side = NAME_SIDES.getOrDefault(p.number(), Side.RIGHT);
        return side == Side.RIGHT && p.x() > GalaxyMap.WIDTH - 110 ? Side.LEFT : side; // keep names on the canvas
    }

    static String stage(int turnsRemaining, boolean cargo) {
        return cargo && turnsRemaining == 0 ? "D+0" : TurnReportService.fleetStage(turnsRemaining);
    }

    static String ships(GalaxyMap.Fleet f) {
        return f.fighters() + " FI, " + f.transporters() + " TR";
    }

    private static String owner(Map<Integer, String> owners, int player) {
        return owners.getOrDefault(player, Texts.t("map.playerN", player));
    }

    static String sourceNote(GalaxyMap.Source source) {
        return switch (source) {
            case ALLY -> Texts.t("map.note.ally");
            case COMBAT -> Texts.t("map.note.combat");
            case SPIED -> Texts.t("map.note.spied");
            default -> "";
        };
    }

    private static String name(GalaxyMap.Planet p) {
        return p.number() + " " + p.name();
    }

    private static String num(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
