package fiestaparty;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;

/** Fiesta: quick party games that build their own arenas. One party at a time. */
public final class FiestaPlugin extends JavaPlugin {

    private Settings settings;
    private Lang lang;
    private PlayerVault vault;
    private World world;
    private Party party;

    @Override
    public void onEnable() {
        try {
            vault = new PlayerVault(getDataPath().resolve("saved"), getLogger());
            load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        world = createWorld();
        getServer().getPluginManager().registerEvents(new PartyListener(this), this);
        FiestaCommand command = new FiestaCommand(this);
        getCommand("fiesta").setExecutor(command);
        getCommand("fiesta").setTabCompleter(command);
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (party != null) {
                party.tick();
            }
        }, 1L, 1L);
        // After a /reload there may be players online with things to be given back.
        for (Player p : List.copyOf(Bukkit.getOnlinePlayers())) {
            if (vault.has(p.getUniqueId())) {
                vault.restore(p, false);
            }
        }
    }

    @Override
    public void onDisable() {
        if (party != null) {
            party.close();
        }
        if (world != null) {
            Bukkit.unloadWorld(world, false);
        }
    }

    /** Reads config.yml and the texts. A party in progress keeps its own settings. */
    void load() throws IOException {
        saveDefaultConfig();
        reloadConfig();
        for (String l : Lang.LANGUAGES) {
            if (!getDataPath().resolve("lang/" + l + ".properties").toFile().exists()) {
                saveResource("lang/" + l + ".properties", false);
            }
        }
        List<String> warnings = new ArrayList<>();
        settings = Settings.read(getConfig(), warnings);
        warnings.forEach(w -> getLogger().warning("config.yml - " + w));
        lang = new Lang(getDataPath().resolve("lang"), settings.language());
    }

    /** Empty and never saved: every board is painted again. */
    private World createWorld() {
        World w = new WorldCreator(new NamespacedKey(this, "board")).generator(new Empty()).generateStructures(false).createWorld();
        if (w == null) {
            throw new IllegalStateException("Could not create the world of the party");
        }
        w.setAutoSave(false);
        w.setDifficulty(Difficulty.NORMAL);
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.LOCATOR_BAR, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setTime(6000);
        w.setStorm(false);
        for (int x = Board.world(0) >> 4; x <= Board.world(Board.SIZE - 1) >> 4; x++) {
            for (int z = Board.world(0) >> 4; z <= Board.world(Board.SIZE - 1) >> 4; z++) {
                w.addPluginChunkTicket(x, z, this);
            }
        }
        return w;
    }

    private static final class Empty extends ChunkGenerator {
        @Override
        public Location getFixedSpawnLocation(World world, Random random) {
            return new Location(world, Board.CENTER + 0.5, Board.Y + 1, Board.CENTER + 0.5);
        }
    }

    Settings settings() {
        return settings;
    }

    Lang lang() {
        return lang;
    }

    PlayerVault vault() {
        return vault;
    }

    /** The one in progress, or {@code null}. */
    Party party() {
        return party;
    }

    Party open() {
        party = new Party(this, settings, world);
        return party;
    }

    void closed(Party which) {
        if (party == which) {
            party = null;
        }
    }
}
