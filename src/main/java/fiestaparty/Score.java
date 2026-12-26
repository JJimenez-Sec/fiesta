package fiestaparty;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The points of a party. Pure. {@code T}: whatever identifies a player. */
final class Score<T> {

    private final Map<T, Integer> points = new HashMap<>();
    private final Map<T, Integer> firsts = new HashMap<>();
    /** Place in the last round, to break ties. */
    private final Map<T, Integer> last = new HashMap<>();

    /** Points for that place among {@code players}: someone is always left without any. */
    static int points(int place, int players) {
        return switch (place) {
            case 1 -> 3;
            case 2 -> players >= 4 ? 2 : players == 3 ? 1 : 0;
            case 3 -> players >= 4 ? 1 : 0;
            default -> 0;
        };
    }

    /**
     * Adds a round. {@code tiers}: best to worst; those in the same group are tied and take the highest place.
     * {@code failed}: did not reach the goal, so they never score. Returns what each one gets.
     */
    Map<T, Integer> round(List<Set<T>> tiers, Set<T> failed) {
        int players = tiers.stream().mapToInt(Set::size).sum() + failed.size();
        Map<T, Integer> gained = new HashMap<>();
        int place = 1;
        for (Set<T> tier : tiers) {
            for (T player : tier) {
                int won = points(place, players);
                gained.put(player, won);
                points.merge(player, won, Integer::sum);
                if (place == 1) {
                    firsts.merge(player, 1, Integer::sum);
                }
                last.put(player, place);
            }
            place += tier.size();
        }
        for (T player : failed) {
            gained.put(player, 0);
            last.put(player, place);
        }
        return gained;
    }

    int of(T player) {
        return points.getOrDefault(player, 0);
    }

    /** Best to worst: points, rounds won and place in the last one. */
    List<T> ranking(Collection<T> players) {
        List<T> list = new ArrayList<>(players);
        list.sort(Comparator.<T>comparingInt(p -> -of(p)).thenComparingInt(p -> -firsts.getOrDefault(p, 0))
                .thenComparingInt(p -> last.getOrDefault(p, Integer.MAX_VALUE)));
        return list;
    }
}
