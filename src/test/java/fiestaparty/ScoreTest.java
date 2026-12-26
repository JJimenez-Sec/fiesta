package fiestaparty;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ScoreTest {

    @Test
    void lastingLongerGivesMoreAndTiesTakeTheBestPlace() {
        Score<String> score = new Score<>();
        assertEquals(Map.of("a", 3, "b", 2, "c", 1, "d", 0), score.round(List.of(Set.of("a"), Set.of("b"), Set.of("c"), Set.of("d")), Set.of()));
        assertEquals(Map.of("a", 0, "b", 3, "c", 3, "d", 1), score.round(List.of(Set.of("b", "c"), Set.of("d"), Set.of("a")), Set.of()));
        assertEquals(List.of("b", "c", "a", "d"), score.ranking(Set.of("a", "b", "c", "d")));
        assertEquals(0, Score.points(2, 2));
        assertEquals(1, Score.points(2, 3));
    }

    @Test
    void whoeverFailsTheGoalNeverScores() {
        Score<String> score = new Score<>();
        assertEquals(Map.of("a", 0, "b", 0, "c", 0), score.round(List.of(), Set.of("a", "b", "c")), "nobody made it");
        assertEquals(Map.of("a", 3, "b", 0, "c", 0, "d", 0), score.round(List.of(Set.of("a")), Set.of("b", "c", "d")), "only one did");
        assertEquals(3, score.of("a"));
    }

    @Test
    void aTieGoesToWhoeverWonTheLastRound() {
        Score<String> score = new Score<>();
        score.round(List.of(Set.of("a"), Set.of("b")), Set.of());
        score.round(List.of(Set.of("b"), Set.of("a")), Set.of());
        assertEquals(List.of("b", "a"), score.ranking(Set.of("a", "b")));
    }
}
