package fiestaparty;

import org.bukkit.entity.Player;

/** One of the games of a party. A new one is made for each round; {@link Party} takes out whoever falls off the board. */
abstract class Game {

    final Party party;

    Game(Party party) {
        this.party = party;
    }

    /** Name of its texts: {@code game-<id>} and {@code game-<id>-how}. */
    abstract String id();

    /** The board it starts with. */
    abstract String[][] board();

    /** Distance from the middle where players appear. */
    int spawnRadius() {
        return Board.RADIUS - 5;
    }

    /** Seconds at most. */
    int seconds() {
        return 45;
    }

    /** {@code true}: only those who reach the goal score. {@code false}: those who last longest do. */
    boolean goal() {
        return false;
    }

    void start() {
    }

    /** {@code t}: ticks since the round began. */
    void tick(int t) {
    }

    /** A player hits another, both playing. {@code true}: let it push (never hurt). */
    boolean hit(Player attacker, Player victim) {
        return false;
    }

    void jump(Player player) {
    }

    /** A loose block has reached the floor at that cell. */
    void landed(int x, int z) {
    }

    /** A player breaks that cell. {@code true}: let it break. */
    boolean dig(Player player, int x, int z) {
        return false;
    }

    /** Something thrown by a player hits that cell. */
    void shot(int x, int z) {
    }

    /** Whatever has to be picked up at the end, for any reason. */
    void stop() {
    }
}
