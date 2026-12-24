package com.macuguita.server_assembler.player_management

import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.Container
import net.minecraft.world.SimpleContainer
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
//? if >=1.20.5
import net.minecraft.core.component.DataComponents

/** What a [PlayerItemsMenu] shows. */
internal class ViewedItems(
    val items: Container,
    /** The first [size] slots are shown; the inventory has some that players cannot use. */
    val size: Int,
    val isUsable: (Int) -> Boolean = { true },
    /** The menu closes when this is false. */
    val isValid: () -> Boolean,
    val onOpen: () -> Unit = {},
    val onClose: () -> Unit = {},
)

/** A chest with the items of another player, which vanilla clients can show. */
internal class PlayerItemsMenu private constructor(id: Int, inventory: Inventory, private val viewed: ViewedItems, rows: Int) :
    ChestMenu(typeFor(rows), id, inventory, SimpleContainer(rows * 9), rows) {

    init {
        for (index in 0 until rows * 9) {
            val old = slots[index]
            val slot = if (index < viewed.size && viewed.isUsable(index)) Slot(viewed.items, index, old.x, old.y) else BlockedSlot(old)
            slot.index = old.index
            slots[index] = slot
        }
        viewed.onOpen()
    }

    override fun stillValid(player: Player): Boolean = viewed.isValid()

    override fun removed(player: Player) {
        super.removed(player)
        viewed.onClose()
    }

    /** Fills up the last row, and hides items that cannot be read. */
    private class BlockedSlot(old: Slot) : Slot(SimpleContainer(FILLER.copy()), 0, old.x, old.y) {
        override fun mayPlace(stack: ItemStack) = false

        override fun mayPickup(player: Player) = false
    }

    companion object {
        private val FILLER: ItemStack by lazy {
            ItemStack(Items.BARRIER).apply {
                //? if >=1.20.5 {
                set(DataComponents.CUSTOM_NAME, Component.literal(""))
                //?} else {
                /*setHoverName(Component.literal(""))
                *///?}
            }
        }

        fun open(viewer: ServerPlayer, title: Component, viewed: ViewedItems) {
            val rows = (viewed.size + 8) / 9
            viewer.openMenu(SimpleMenuProvider({ id, inventory, _ -> PlayerItemsMenu(id, inventory, viewed, rows) }, title))
        }

        private fun typeFor(rows: Int): MenuType<ChestMenu> = when (rows) {
            1 -> MenuType.GENERIC_9x1
            2 -> MenuType.GENERIC_9x2
            3 -> MenuType.GENERIC_9x3
            4 -> MenuType.GENERIC_9x4
            5 -> MenuType.GENERIC_9x5
            else -> MenuType.GENERIC_9x6
        }
    }
}
