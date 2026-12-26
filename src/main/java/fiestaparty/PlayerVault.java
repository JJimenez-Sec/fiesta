package fiestaparty;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Vector;

/**
 * What each player had before the party. It is written to disk before anything is taken away and deleted only after it
 * has been given back, so a crash in the middle loses nothing: it is given back when the player next joins.
 */
final class PlayerVault {

    private final Path folder;
    private final Logger log;

    PlayerVault(Path folder, Logger log) throws IOException {
        this.folder = Files.createDirectories(folder);
        this.log = log;
    }

    private Path file(UUID id) {
        return folder.resolve(id + ".yml");
    }

    boolean has(UUID id) {
        return Files.exists(file(id));
    }

    /** Never overwrites: if there is something not given back yet, that is the good one. */
    void save(Player p) throws IOException {
        if (has(p.getUniqueId())) {
            throw new IOException("There is already something saved for " + p.getUniqueId());
        }
        YamlConfiguration y = new YamlConfiguration();
        Location at = p.getLocation();
        y.set("name", p.getName());
        y.set("world", at.getWorld().getKey().toString());
        y.set("x", at.getX());
        y.set("y", at.getY());
        y.set("z", at.getZ());
        y.set("yaw", (double) at.getYaw());
        y.set("pitch", (double) at.getPitch());
        y.set("inventory", Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(p.getInventory().getContents())));
        y.set("slot", p.getInventory().getHeldItemSlot());
        y.set("game-mode", p.getGameMode().name());
        y.set("allow-flight", p.getAllowFlight());
        y.set("flying", p.isFlying());
        y.set("health", p.getHealth());
        y.set("absorption", p.getAbsorptionAmount());
        y.set("food", p.getFoodLevel());
        y.set("saturation", (double) p.getSaturation());
        y.set("exhaustion", (double) p.getExhaustion());
        y.set("fire", p.getFireTicks());
        y.set("glowing", p.isGlowing());
        y.set("effects", new ArrayList<>(p.getActivePotionEffects()));

        Path tmp = folder.resolve(p.getUniqueId() + ".tmp");
        Files.writeString(tmp, y.saveToString(), StandardCharsets.UTF_8);
        try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
            ch.force(true);
        }
        Files.move(tmp, file(p.getUniqueId()), StandardCopyOption.ATOMIC_MOVE);
    }

    /**
     * Gives everything back. {@code leaving}: the player is disconnecting, so they cannot be moved now; the file stays
     * and the rest is done when they come back. Returns {@code false} if there was nothing or it could not be read.
     */
    boolean restore(Player p, boolean leaving) {
        Path file = file(p.getUniqueId());
        if (!Files.exists(file)) {
            return false;
        }
        YamlConfiguration y = new YamlConfiguration();
        ItemStack[] items;
        try {
            y.loadFromString(Files.readString(file));
            items = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(y.getString("inventory", "")));
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            log.log(Level.SEVERE, "Could not read what " + p.getName() + " had before the party. The file is kept: " + file, e);
            return false;
        }
        if (!leaving) {
            p.teleport(place(y));
            p.setVelocity(new Vector());
        }
        p.setGameMode(GameMode.valueOf(y.getString("game-mode", "SURVIVAL")));
        p.setAllowFlight(y.getBoolean("allow-flight"));
        p.setFlying(y.getBoolean("allow-flight") && y.getBoolean("flying"));
        p.clearActivePotionEffects();
        for (Object o : y.getList("effects", List.of())) {
            if (o instanceof PotionEffect effect) {
                p.addPotionEffect(effect);
            }
        }
        p.getInventory().setContents(items);
        p.getInventory().setHeldItemSlot(y.getInt("slot"));
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(Math.clamp(y.getDouble("health"), 0.5, max == null ? 20 : max.getValue()));
        var maxAbsorption = p.getAttribute(Attribute.MAX_ABSORPTION);
        p.setAbsorptionAmount(Math.clamp(y.getDouble("absorption"), 0, maxAbsorption == null ? 0 : maxAbsorption.getValue()));
        p.setFoodLevel(y.getInt("food"));
        p.setSaturation((float) y.getDouble("saturation"));
        p.setExhaustion((float) y.getDouble("exhaustion"));
        p.setFireTicks(y.getInt("fire"));
        p.setGlowing(y.getBoolean("glowing"));
        p.setFallDistance(0);
        if (!leaving) {
            p.saveData();   // on disk before the copy goes away
            try {
                Files.delete(file);
            } catch (IOException e) {
                log.log(Level.SEVERE, "Delete this file by hand, or " + p.getName() + " will get the same items again: " + file, e);
            }
        }
        return true;
    }

    private static Location place(YamlConfiguration y) {
        NamespacedKey key = NamespacedKey.fromString(y.getString("world", ""));
        World world = key == null ? null : Bukkit.getWorld(key);
        if (world == null) {
            return Bukkit.getWorlds().getFirst().getSpawnLocation();   // that world is gone
        }
        return new Location(world, y.getDouble("x"), y.getDouble("y"), y.getDouble("z"), (float) y.getDouble("yaw"), (float) y.getDouble("pitch"));
    }
}
