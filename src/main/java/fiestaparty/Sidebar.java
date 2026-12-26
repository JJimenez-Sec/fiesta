package fiestaparty;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

/** The panel on the right, one per player. It puts back whatever they were seeing before. */
final class Sidebar {

    private final Player player;
    private final Scoreboard before;
    private final Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
    private final Objective objective;
    private int shown;

    Sidebar(Player player, Component title) {
        this.player = player;
        this.before = player.getScoreboard();
        objective = board.registerNewObjective("fiesta", Criteria.DUMMY, title);
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        objective.numberFormat(NumberFormat.blank());
        player.setScoreboard(board);
    }

    void lines(List<Component> lines) {
        for (int i = 0; i < lines.size(); i++) {
            Score score = objective.getScore("l" + i);
            score.setScore(100 - i);
            score.customName(lines.get(i));
        }
        for (int i = lines.size(); i < shown; i++) {
            board.resetScores("l" + i);
        }
        shown = lines.size();
    }

    void close() {
        if (player.getScoreboard() == board) {
            player.setScoreboard(before);
        }
    }
}
