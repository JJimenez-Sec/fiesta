package fiestaparty;

import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import java.util.Locale;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/** The rules inside a party: nobody gets hurt, and nothing from it leaves with them. Public because Bukkit asks for it. */
public final class PartyListener implements Listener {

    private final FiestaPlugin plugin;

    PartyListener(FiestaPlugin plugin) {
        this.plugin = plugin;
    }

    /** The party this player is inside of, or {@code null}. */
    private Party of(Entity entity) {
        Party party = plugin.party();
        return entity instanceof Player p && party != null && party.inside(p) ? party : null;
    }

    private void deny(Entity who, Cancellable event) {
        if (of(who) != null) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ in and out

    /** Something was left to give back: they left in the middle, or the server stopped. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (plugin.vault().has(p.getUniqueId()) && plugin.vault().restore(p, false)) {
            p.sendMessage(plugin.lang().get(p, "given-back"));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Party party = plugin.party();
        if (party != null) {
            party.leave(event.getPlayer(), true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Party party = of(event.getPlayer());
        if (party != null && !party.moving(event.getPlayer()) && !event.getTo().getWorld().equals(party.world())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.lang().get(event.getPlayer(), "leave-first"));
        }
    }

    /** Another plugin insisted: they get their things there. */
    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        Party party = of(event.getPlayer());
        if (party != null && !party.moving(event.getPlayer()) && !event.getPlayer().getWorld().equals(party.world())) {
            party.leave(event.getPlayer(), false);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (of(p) == null || p.hasPermission("fiesta.admin")) {
            return;
        }
        String name = event.getMessage().substring(1).stripLeading().split("\\s", 2)[0].toLowerCase(Locale.ROOT);
        if (!name.equals("fiesta") && !name.equals("fiesta:fiesta") && !plugin.settings().allowedCommands().contains(name)) {
            event.setCancelled(true);
            p.sendMessage(plugin.lang().get(p, "no-commands"));
        }
    }

    // ------------------------------------------------------------------ damage

    /** Nobody loses health: a hit, at most, pushes. Last word, also over plugins that turn PvP off. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent event) {
        Party party = of(event.getEntity());
        if (party == null) {
            return;
        }
        boolean push = event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Player attacker
                && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && party.isIn((Player) event.getEntity()) && party.isIn(attacker) && party.game().hit(attacker, (Player) event.getEntity());
        event.setCancelled(!push);
        if (push) {
            event.setDamage(0);
        }
    }

    /** It should not happen (/kill and the like): they stay alive and the void rule does the rest. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        deny(event.getEntity(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        deny(event.getEntity(), event);
    }

    // ------------------------------------------------------------------ games

    @EventHandler
    public void onJump(PlayerJumpEvent event) {
        Party party = of(event.getPlayer());
        if (party != null && party.isIn(event.getPlayer())) {
            party.game().jump(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreak(BlockBreakEvent event) {
        Party party = of(event.getPlayer());
        if (party == null) {
            return;
        }
        Block b = event.getBlock();
        int x = Board.cell(b.getX());
        int z = Board.cell(b.getZ());
        boolean dug = b.getY() == Board.Y && x >= 0 && z >= 0 && party.isIn(event.getPlayer()) && party.game().dig(event.getPlayer(), x, z);
        event.setCancelled(!dug);
        event.setDropItems(false);
        event.setExpToDrop(0);
    }

    @EventHandler
    public void onShot(ProjectileHitEvent event) {
        Block b = event.getHitBlock();
        if (b == null || b.getY() != Board.Y || !(event.getEntity() instanceof Snowball ball) || !(ball.getShooter() instanceof Player shooter)) {
            return;
        }
        Party party = of(shooter);
        int x = Board.cell(b.getX());
        int z = Board.cell(b.getZ());
        if (party != null && party.isIn(shooter) && b.getWorld().equals(party.world()) && x >= 0 && z >= 0) {
            party.game().shot(x, z);
        }
    }

    /** A falling block never stays on the board. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLand(EntityChangeBlockEvent event) {
        Party party = plugin.party();
        if (party == null || !(event.getEntity() instanceof FallingBlock block) || !block.getWorld().equals(party.world())) {
            return;
        }
        event.setCancelled(true);
        block.remove();
        int x = Board.cell(event.getBlock().getX());
        int z = Board.cell(event.getBlock().getZ());
        if (x >= 0 && z >= 0 && party.phase() == Party.Phase.PLAY) {
            party.game().landed(x, z);
        }
    }

    // ------------------------------------------------------------------ nothing leaves the party

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        deny(event.getWhoClicked(), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        deny(event.getWhoClicked(), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onOpen(InventoryOpenEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        deny(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onUse(PlayerInteractEntityEvent event) {
        deny(event.getPlayer(), event);
    }
}
