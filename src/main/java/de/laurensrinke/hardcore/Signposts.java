package de.laurensrinke.hardcore;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.MapDecorations;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.ItemFrame;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCursor;
import org.bukkit.map.MapView;
import org.bukkit.util.BoundingBox;

import java.util.Map;

/** Hangs a Wegweiser to every new Grab in a free Item Frame at the altar of the Kapelle. Nothing persisted: the frames are the state. */
class Signposts implements Listener {
    private final HardcorePlugin plugin;

    Signposts(HardcorePlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH) // after Graves.onDeath (NORMAL) has built the Grab
    public void onDeath(PlayerDeathEvent event) {
        var chapel = plugin.chapel();
        var owner = event.getPlayer().getUniqueId();
        var grave = plugin.graves().all().reversed().stream().filter(g -> g.owner().equals(owner)).findFirst().orElse(null);
        if (chapel == null || grave == null) return;
        // A slot is free without a frame or with an emptied one; when all are taken, this Grab gets no Wegweiser.
        var slot = chapel.frameSlots().stream().filter(s -> frameAt(s) == null || frameAt(s).getItem().isEmpty()).findFirst().orElse(null);
        if (slot == null) {
            plugin.getLogger().info("Altar voll, kein Wegweiser für " + grave.ownerName());
            return;
        }
        var frame = frameAt(slot);
        if (frame == null) frame = slot.getWorld().spawn(slot.toCenterLocation(), ItemFrame.class,
                f -> f.setFacingDirection(chapel.frameFacing(), true));
        frame.setItem(signpost(grave));
    }

    private static ItemFrame frameAt(Location slot) {
        return slot.getWorld().getNearbyEntities(BoundingBox.of(slot.getBlock()), e -> e instanceof ItemFrame)
                .stream().map(ItemFrame.class::cast).findFirst().orElse(null);
    }

    private static ItemStack signpost(Grave grave) {
        World world = grave.bukkitWorld();
        Component name = Component.text("Grab von " + grave.ownerName());
        ItemStack item;
        if (grave.lodestone() != null) {
            item = new ItemStack(Material.COMPASS);
            item.editMeta(CompassMeta.class, m -> {
                m.setLodestone(grave.lodestone().getLocation());
                m.setLodestoneTracked(true); // vanilla Lodestone Compass: needs the block, which the Grab protects
                m.customName(name);
            });
        } else {
            item = new ItemStack(Material.FILLED_MAP);
            MapView view = Bukkit.createMap(world);
            view.setCenterX(grave.x());
            view.setCenterZ(grave.z());
            view.setScale(MapView.Scale.NORMAL); // the scale of vanilla treasure maps
            view.setTrackingPosition(true);
            view.setUnlimitedTracking(true);
            item.editMeta(MapMeta.class, m -> {
                m.setMapView(view);
                m.customName(name);
            });
            item.setData(DataComponentTypes.MAP_DECORATIONS, MapDecorations.mapDecorations(Map.of("grave",
                    MapDecorations.decorationEntry(MapCursor.Type.RED_X, grave.x(), grave.z(), 180))));
        }
        return item;
    }
}
