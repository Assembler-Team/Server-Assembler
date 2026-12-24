package com.macuguita.server_assembler.player_management

import com.macuguita.server_assembler.base.data.compound
import com.mojang.serialization.DynamicOps
import net.minecraft.core.RegistryAccess
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.NumericTag
import net.minecraft.nbt.Tag
import net.minecraft.world.item.ItemStack
//? if >=1.20.5
import net.minecraft.resources.RegistryOps

/** Where a slot is stored in the data of a player. */
internal sealed interface StoredSlot {
    /** An entry of the list [list], with the number [slot]. */
    data class Listed(val list: String, val slot: Int) : StoredSlot

    /** The entry [slot] of `equipment`, which newer versions use for armor and the off hand. */
    data class Equipped(val slot: String) : StoredSlot
}

internal object StoredItems {
    /** In the order of the slots of the inventory: hotbar, main part, boots to helmet, off hand. */
    val INVENTORY: List<StoredSlot> = List(36) { StoredSlot.Listed("Inventory", it) } +
        //? if >=1.21.5 {
        /*listOf("feet", "legs", "chest", "head", "offhand").map(StoredSlot::Equipped)
        *///?} else {
        listOf(100, 101, 102, 103, 150).map { StoredSlot.Listed("Inventory", it) }
        //?}

    val ENDER_CHEST: List<StoredSlot> = List(27) { StoredSlot.Listed("EnderItems", it) }

    /** Null if there is an item that cannot be read, such as one of a mod that was removed. */
    fun read(player: CompoundTag, slot: StoredSlot, registries: RegistryAccess): ItemStack? {
        val tag = when (slot) {
            is StoredSlot.Listed -> player.items(slot.list)?.firstOrNull { it.slot() == slot.slot }
            is StoredSlot.Equipped -> player.compound("equipment")?.compound(slot.slot)
        } ?: return ItemStack.EMPTY
        //? if >=1.20.5 {
        return ItemStack.OPTIONAL_CODEC.parse(ops(registries), tag).result().orElse(null)
        //?} else {
        /*return ItemStack.of(tag).takeUnless { it.isEmpty }
        *///?}
    }

    /** Replaces the item in the slot and leaves everything else as it is. */
    fun write(player: CompoundTag, slot: StoredSlot, stack: ItemStack, registries: RegistryAccess) {
        val item = if (stack.isEmpty) null else encode(stack, registries)
        when (slot) {
            is StoredSlot.Listed -> {
                val list = player.get(slot.list) as? ListTag ?: ListTag().also { player.put(slot.list, it) }
                list.removeIf { (it as? CompoundTag)?.slot() == slot.slot }
                if (item != null) list.add(item.also { it.putByte("Slot", slot.slot.toByte()) })
            }
            is StoredSlot.Equipped -> {
                val equipment = player.compound("equipment") ?: CompoundTag().also { player.put("equipment", it) }
                if (item == null) equipment.remove(slot.slot) else equipment.put(slot.slot, item)
            }
        }
    }

    private fun encode(stack: ItemStack, registries: RegistryAccess): CompoundTag =
        //? if >=1.20.5 {
        ItemStack.CODEC.encodeStart(ops(registries), stack).result()
            .orElseThrow { IllegalStateException("Could not store the item $stack") } as CompoundTag
        //?} else {
        /*stack.save(CompoundTag())
        *///?}

    //? if >=1.20.5
    private fun ops(registries: RegistryAccess): DynamicOps<Tag> = RegistryOps.create(NbtOps.INSTANCE, registries)

    private fun CompoundTag.items(list: String): List<CompoundTag>? = (get(list) as? ListTag)?.filterIsInstance<CompoundTag>()

    private fun CompoundTag.slot(): Int {
        val number = get("Slot") as? NumericTag ?: return 0
        //? if >=1.21.5 {
        /*return number.byteValue().toInt() and 255
        *///?} else {
        return number.asByte.toInt() and 255
        //?}
    }
}
