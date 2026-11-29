package de.laurensrinke.hardcore;

import org.bukkit.Bukkit;
import org.bukkit.EntityEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Wiederbelebung: a Lebender right-clicks a Grab with a Totem of Undying.
 * Persisted under "revivals" in data.yml: revivals.&lt;uuid&gt;.day (in-game day of the Wiederbelebung, kept)
 * and revivals.&lt;uuid&gt;.spawn (where the reviver stood; removed once the revived player has joined there).
 */
class Revivals implements Listener {
    private static final String KEY = "revivals";
    private final HardcorePlugin plugin;

    Revivals(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteractBlock(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        tryRevive(event.getPlayer(), plugin.graves().at(event.getClickedBlock()), event);
    }

    /** In the real client the click on the Player Head usually hits the invisible name tag. */
    @EventHandler
    public void onInteractNameTag(PlayerInteractAtEntityEvent event) {
        var id = event.getRightClicked().getUniqueId();
        tryRevive(event.getPlayer(), plugin.graves().all().stream().filter(g -> g.nameTag().equals(id)).findFirst().orElse(null), event);
    }

    // The client sends one click per hand; after the first revive the Grab is gone, so the second click finds nothing.
    private void tryRevive(Player reviver, Grave grave, Cancellable event) {
        if (grave == null || plugin.worldEnd().hasEnded() || plugin.isDead(reviver.getUniqueId())) return;
        EquipmentSlot hand = handWithTotem(reviver);
        if (hand == null) return;
        event.setCancelled(true);

        reviver.playEffect(EntityEffect.PROTECTED_FROM_DEATH); // before consuming: the client animates the totem it sees in hand
        reviver.getWorld().playSound(reviver.getLocation(), Sound.ITEM_TOTEM_USE, 1, 1);
        reviver.getInventory().getItem(hand).subtract();

        var world = reviver.getWorld();
        plugin.data().set(KEY + "." + grave.owner() + ".day", world.getFullTime() / 24000 + 1);
        plugin.data().set(KEY + "." + grave.owner() + ".spawn", reviver.getLocation());
        plugin.revive(grave.owner()); // saves data.yml
        removeCross(grave);
    }

    private static EquipmentSlot handWithTotem(Player p) {
        if (p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING) return EquipmentSlot.HAND;
        if (p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING) return EquipmentSlot.OFF_HAND;
        return null;
    }

    /** Kreuz, Player Head and name tag go; the Grabkiste stays. The Kreuz moves to the Friedhof. */
    private void removeCross(Grave grave) {
        plugin.cemetery().bury(grave, plugin.data().getLong(KEY + "." + grave.owner() + ".day"));
        grave.cross().forEach(b -> b.setType(Material.AIR));
        grave.head().setType(Material.AIR);
        var tag = Bukkit.getEntity(grave.nameTag());
        if (tag != null) tag.remove();
        plugin.graves().remove(grave);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        String path = KEY + "." + player.getUniqueId() + ".spawn";
        Location spawn = plugin.data().getLocation(path);
        if (spawn == null) return;
        if (player.isDead()) player.spigot().respawn(); // was kicked on the death screen
        player.teleport(spawn);
        player.getInventory().clear();
        player.setGameMode(GameMode.SURVIVAL);
        player.setHealth(player.getAttribute(Attribute.MAX_HEALTH).getValue());
        plugin.data().set(path, null);
        plugin.saveData();
    }
}
