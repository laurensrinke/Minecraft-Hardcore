package de.laurensrinke.hardcore;

import com.destroystokyo.paper.profile.PlayerProfile;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Skull;
import org.bukkit.block.data.Rotatable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A Grab. (x, y, z) is the bottom Obsidian of the Kreuz; the Player Head looks towards {@code facing}.
 * The Kreuz arms and the second Grabkiste half sit in the direction clockwise of {@code facing}.
 */
record Grave(UUID owner, String ownerName, String world, int x, int y, int z, BlockFace facing,
             long deathDay, UUID nameTag) {

    /** The in-game day, counted from 1; deathDay and the day of a Wiederbelebung. */
    static long today(World world) { return world.getFullTime() / 24000 + 1; }

    World bukkitWorld() { return Bukkit.getWorld(world); }

    BlockFace side() {
        return switch (facing) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            default -> BlockFace.NORTH;
        };
    }

    private Block base() { return bukkitWorld().getBlockAt(x, y, z); }

    /** The five Obsidian of the Kreuz. */
    List<Block> cross() {
        Block top = base().getRelative(0, 2, 0);
        return List.of(base(), base().getRelative(0, 1, 0), top, top.getRelative(side()), top.getRelative(side().getOppositeFace()));
    }

    Block head() { return base().getRelative(0, 3, 0); }

    /** Puts the Player Head of {@code profile} on the Kreuz, looking towards {@link #facing}. */
    void placeHead(PlayerProfile profile) {
        head().setType(Material.PLAYER_HEAD);
        var skull = (Skull) head().getState();
        skull.setPlayerProfile(profile);
        skull.update(); // before the rotation: update() writes the state's (default) block data back
        rotate(head(), facing);
    }

    static void rotate(Block block, BlockFace facing) {
        var data = (Rotatable) block.getBlockData();
        data.setRotation(facing);
        block.setBlockData(data);
    }

    /** The Grabkiste: left half first, right half in direction {@link #side()}. */
    List<Block> chest() {
        Block left = base().getRelative(0, -3, 0);
        return List.of(left, left.getRelative(side()));
    }

    /** The hidden Lodestone under the Kreuz that the Grab-Kompass points to; null in the overworld. */
    Block lodestone() {
        return bukkitWorld().getEnvironment() == World.Environment.NORMAL ? null : base().getRelative(0, -1, 0);
    }

    /** True for the blocks that must never be destroyed: Kreuz, Player Head and Lodestone. */
    boolean isProtected(Block block) {
        return block.getWorld().getName().equals(world)
                && (block.equals(head()) || cross().contains(block) || block.equals(lodestone()));
    }

    Map<String, Object> toMap() {
        return Map.of("owner", owner.toString(), "name", ownerName, "world", world, "x", x, "y", y, "z", z,
                "facing", facing.name(), "day", deathDay, "nameTag", nameTag.toString());
    }

    static Grave fromMap(Map<?, ?> m) {
        return new Grave(UUID.fromString((String) m.get("owner")), (String) m.get("name"), (String) m.get("world"),
                (Integer) m.get("x"), (Integer) m.get("y"), (Integer) m.get("z"),
                BlockFace.valueOf((String) m.get("facing")), ((Number) m.get("day")).longValue(),
                UUID.fromString((String) m.get("nameTag")));
    }
}
