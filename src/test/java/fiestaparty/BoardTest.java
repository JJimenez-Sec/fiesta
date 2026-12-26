package fiestaparty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class BoardTest {

    private static int cell(double at) {
        return Board.cell((int) Math.floor(at));
    }

    @Test
    void everyColorIsWithinReachFromAnywhere() {
        for (int seed = 0; seed < 50; seed++) {
            String[][] board = Board.colors(new Random(seed));
            for (String color : Board.COLORS) {
                assertNotNull(Material.matchMaterial(color + "_concrete"));
                double worst = 0;
                for (int x = 0; x < Board.SIZE; x++) {
                    for (int z = 0; z < Board.SIZE; z++) {
                        worst = Math.max(worst, nearest(board, x, z, color + "_concrete"));
                    }
                }
                assertTrue(worst < Games.Colors.TIMES[0] / 20.0 * 5.6, "seed " + seed + ", " + color + ": " + worst);
            }
        }
    }

    private static double nearest(String[][] board, int fromX, int fromZ, String type) {
        double best = Double.MAX_VALUE;
        for (int x = 0; x < Board.SIZE; x++) {
            for (int z = 0; z < Board.SIZE; z++) {
                if (type.equals(board[x][z])) {
                    best = Math.min(best, Math.hypot(x - fromX, z - fromZ));
                }
            }
        }
        return best;
    }

    @Test
    void playersAppearApartAndOnTheFloorOfEveryBoard() {
        String[][] sumo = Board.disc("stone", 9);
        String[][] podium = Board.disc("stone", 6);
        for (int players = 2; players <= Board.MAX_PLAYERS; players++) {
            for (Board.Spot s : Board.spawns(players, 7)) {
                assertTrue(cell(s.x()) >= 0 && cell(s.z()) >= 0);
            }
            assertEquals(players, new HashSet<>(Board.spawns(players, 6)).size());
            Board.spawns(players, 6).forEach(s -> assertNotNull(sumo[cell(s.x())][cell(s.z())]));
            Board.spawns(players, 4).forEach(s -> assertNotNull(podium[cell(s.x())][cell(s.z())]));
        }
    }

    @Test
    void theOddBlockIsThereAndNotWherePlayersStart() {
        for (int seed = 0; seed < 100; seed++) {
            String[][] board = Board.lookalike(new Random(seed), 3, 7);
            assertEquals(3, Arrays.stream(board).flatMap(Arrays::stream).filter(Board::special).count());
            for (Board.Spot s : Board.spawns(12, 7)) {
                assertFalse(Board.special(board[cell(s.x())][cell(s.z())]));
            }
        }
        for (List<String> pair : Board.LOOKALIKES) {
            pair.forEach(type -> assertNotNull(Material.matchMaterial(type), type));
            assertFalse(Board.special(pair.get(0)));
        }
    }

    @Test
    void theRulesOfEachGameMakeSense() {
        for (int players = 2; players <= Board.MAX_PLAYERS; players++) {
            int bombs = Games.Bomb.holders(players);
            assertTrue(bombs >= 1 && bombs < players);
            assertTrue(Games.Hidden.spots(players) < players);
        }
        assertEquals(0, Games.Bomb.holders(1));
        assertTrue(Games.Anvils.rate(0) >= 4 && Games.Anvils.rate(10_000) == 20);
        assertTrue(Games.Simon.window(0) > Games.Simon.window(5) && Games.Simon.window(100) == 30);
    }
}
