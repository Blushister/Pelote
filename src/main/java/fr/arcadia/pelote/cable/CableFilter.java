package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;

/**
 * The item filter of a connection: nine ghost items, each with its own criterion. An empty blacklist, the default, lets
 * everything through.
 */
public final class CableFilter extends SimpleContainer {
    public static final int SLOTS = 9;

    public enum Match {
        ITEM, TAG, MOD
    }

    /** Where the items of one entry go: the pipe and the face of the receiving connection. */
    public record Destination(ResourceKey<Level> dimension, BlockPos pipe, Direction side) {
    }

    public static final class Rule {
        Match match = Match.ITEM;
        int tag;
        boolean ignoreDamage = true;
        boolean ignoreComponents = true;
        @Nullable
        Destination destination;

        public Match match() {
            return match;
        }

        public int tag() {
            return tag;
        }

        public boolean ignoresDamage() {
            return ignoreDamage;
        }

        public boolean ignoresComponents() {
            return ignoreComponents;
        }

        @Nullable
        public Destination destination() {
            return destination;
        }
    }

    private final Rule[] rules = new Rule[SLOTS];
    boolean whitelist;

    CableFilter() {
        super(SLOTS);
        for (int i = 0; i < SLOTS; i++) {
            rules[i] = new Rule();
        }
    }

    public boolean isWhitelist() {
        return whitelist;
    }

    public Rule rule(int slot) {
        return rules[slot];
    }

    /** A new item in a slot starts from the default rule. */
    @Override
    public void setItem(int slot, ItemStack stack) {
        if (!ItemStack.isSameItemSameComponents(stack, getItem(slot))) {
            rules[slot] = new Rule();
        }
        super.setItem(slot, stack);
    }

    /** The tags an entry can match by, in the order the window cycles through them. */
    public static List<TagKey<Item>> tagsOf(ItemStack stack) {
        return stack.getTags().sorted(Comparator.comparing(key -> key.location().toString())).toList();
    }

    private boolean matches(int slot, ItemStack stack) {
        ItemStack listed = getItem(slot);
        if (listed.isEmpty()) {
            return false;
        }
        Rule rule = rules[slot];
        if (rule.match == Match.MOD) {
            return BuiltInRegistries.ITEM.getKey(listed.getItem()).getNamespace().equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
        }
        if (rule.match == Match.TAG) {
            List<TagKey<Item>> tags = tagsOf(listed);
            if (!tags.isEmpty()) {
                return stack.is(tags.get(Math.floorMod(rule.tag, tags.size())));
            }
        }
        if (!ItemStack.isSameItem(listed, stack)) {
            return false;
        }
        if (rule.ignoreComponents) {
            return rule.ignoreDamage || listed.getDamageValue() == stack.getDamageValue();
        }
        if (!rule.ignoreDamage) {
            return ItemStack.isSameItemSameComponents(listed, stack);
        }
        ItemStack first = listed.copy();
        ItemStack second = stack.copy();
        first.remove(DataComponents.DAMAGE);
        second.remove(DataComponents.DAMAGE);
        return ItemStack.isSameItemSameComponents(first, second);
    }

    private int firstMatch(ItemStack stack) {
        for (int slot = 0; slot < SLOTS; slot++) {
            if (matches(slot, stack)) {
                return slot;
            }
        }
        return -1;
    }

    /** What a receiving connection accepts. */
    boolean accepts(ItemStack stack) {
        return (firstMatch(stack) >= 0) == whitelist;
    }

    /** The one connection this item must go to, or null when the filter names none. */
    @Nullable
    Destination routeOf(ItemStack stack) {
        int slot = firstMatch(stack);
        return slot < 0 ? null : rules[slot].destination;
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("whitelist", whitelist);
        ListTag entries = new ListTag();
        for (int slot = 0; slot < SLOTS; slot++) {
            if (getItem(slot).isEmpty()) {
                continue;
            }
            Rule rule = rules[slot];
            CompoundTag entry = new CompoundTag();
            entry.putByte("slot", (byte) slot);
            entry.put("item", getItem(slot).save(registries));
            entry.putString("match", rule.match.name());
            entry.putInt("tag", rule.tag);
            entry.putBoolean("damage", rule.ignoreDamage);
            entry.putBoolean("components", rule.ignoreComponents);
            if (rule.destination != null) {
                entry.putString("dimension", rule.destination.dimension().location().toString());
                entry.putLong("pipe", rule.destination.pipe().asLong());
                entry.putString("side", rule.destination.side().getName());
            }
            entries.add(entry);
        }
        tag.put("entries", entries);
        return tag;
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        clearContent();
        whitelist = tag.getBoolean("whitelist");
        for (Tag raw : tag.getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            int slot = entry.getByte("slot");
            if (slot < 0 || slot >= SLOTS) {
                continue;
            }
            // Empty when the mod of the item is gone: the entry is dropped with it
            setItem(slot, ItemStack.parseOptional(registries, entry.getCompound("item")));
            Rule rule = rules[slot];
            rule.match = CargoSettings.named(Match.class, entry.getString("match"), Match.ITEM);
            rule.tag = entry.getInt("tag");
            rule.ignoreDamage = entry.getBoolean("damage");
            rule.ignoreComponents = entry.getBoolean("components");
            Direction side = Direction.byName(entry.getString("side"));
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString("dimension"));
            if (side != null && dimension != null) {
                rule.destination = new Destination(ResourceKey.create(Registries.DIMENSION, dimension),
                    BlockPos.of(entry.getLong("pipe")), side);
            }
        }
    }
}
