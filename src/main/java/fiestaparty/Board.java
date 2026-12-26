package fiestaparty;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** The board: a square, one block thick, over the void. Pure: which block goes in each cell. */
final class Board {

    static final int RADIUS = 12;
    static final int SIZE = 2 * RADIUS + 1;
    static final int Y = 100;
    /** Middle of a chunk, so that the whole board fits in nine. */
    static final int CENTER = 8;
    static final int VOID_Y = Y - 8;
    static final int MAX_PLAYERS = 12;
    static final List<String> COLORS = List.of("red", "orange", "yellow", "lime", "light_blue", "blue", "purple", "pink");
    private static final int PATCH = 3;
    /** Similar but not equal: the floor first, then the one to find. */
    static final List<List<String>> LOOKALIKES = List.of(List.of("stone", "andesite"), List.of("dirt", "coarse_dirt"),
            List.of("snow_block", "white_wool"), List.of("deepslate_bricks", "deepslate_tiles"), List.of("sandstone", "smooth_sandstone"),
            List.of("polished_blackstone", "blackstone"));

    /** A place to appear, in world coordinates. */
    record Spot(double x, double y, double z, float yaw) {
    }

    private Board() {
    }

    /** Cell of a world coordinate, or -1 outside the board. */
    static int cell(int world) {
        int c = world - CENTER + RADIUS;
        return c >= 0 && c < SIZE ? c : -1;
    }

    static int world(int cell) {
        return cell + CENTER - RADIUS;
    }

    /** In a circle, looking at the middle. */
    static List<Spot> spawns(int players, int radius) {
        List<Spot> spawns = new ArrayList<>();
        for (int i = 0; i < players; i++) {
            double angle = i * 2 * Math.PI / players;
            double dx = Math.round(Math.cos(angle) * radius);
            double dz = Math.round(Math.sin(angle) * radius);
            spawns.add(new Spot(CENTER + dx + 0.5, Y + 1, CENTER + dz + 0.5, (float) Math.toDegrees(Math.atan2(dx, -dz))));
        }
        return spawns;
    }

    static String[][] solid(String type) {
        String[][] board = new String[SIZE][SIZE];
        for (String[] row : board) {
            Arrays.fill(row, type);
        }
        return board;
    }

    /** A disc of that radius; nothing ({@code null}) outside. */
    static String[][] disc(String type, int radius) {
        String[][] board = new String[SIZE][SIZE];
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                board[x][z] = inside(x, z, radius) ? type : null;
            }
        }
        return board;
    }

    static boolean inside(int x, int z, int radius) {
        int dx = x - RADIUS;
        int dz = z - RADIUS;
        return dx * dx + dz * dz <= radius * radius + radius;
    }

    /** Patches of colour, evenly dealt: every colour shows up in several places. */
    static String[][] colors(Random random) {
        int side = (SIZE + PATCH - 1) / PATCH;
        List<String> bag = new ArrayList<>();
        while (bag.size() < side * side) {
            bag.addAll(COLORS);
        }
        bag = new ArrayList<>(bag.subList(0, side * side));
        Collections.shuffle(bag, random);
        String[][] board = new String[SIZE][SIZE];
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                board[x][z] = bag.get(x / PATCH * side + z / PATCH) + "_concrete";
            }
        }
        return board;
    }

    /** A plain floor with {@code hidden} cells that look almost the same, apart from each other and from the start. */
    static String[][] lookalike(Random random, int hidden, int startRadius) {
        List<String> pair = LOOKALIKES.get(random.nextInt(LOOKALIKES.size()));
        String[][] board = solid(pair.get(0));
        List<int[]> placed = new ArrayList<>();
        while (placed.size() < hidden) {
            int x = random.nextInt(SIZE);
            int z = random.nextInt(SIZE);
            double fromCenter = Math.hypot(x - RADIUS, z - RADIUS);
            boolean near = Math.abs(fromCenter - startRadius) < 2.5 || placed.stream().anyMatch(p -> Math.hypot(p[0] - x, p[1] - z) < 5);
            if (!near) {
                placed.add(new int[] {x, z});
                board[x][z] = pair.get(1);
            }
        }
        return board;
    }

    static boolean special(String type) {
        return LOOKALIKES.stream().anyMatch(pair -> pair.get(1).equals(type));
    }
}
