package com.macuguita.server_assembler.player_management

import com.macuguita.server_assembler.base.data.OfflinePlayer
import com.macuguita.server_assembler.base.event.ServerEvents
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.MinecraftServer
import net.minecraft.world.SimpleContainer
import net.minecraft.world.item.ItemStack
import java.util.UUID
//? if >=1.20.2
import net.minecraft.server.network.ServerCommonPacketListenerImpl

/**
 * The data of an offline player while someone looks at it. Everyone who does shares the same session, so that they see
 * each other's changes and no item exists twice. Every change is stored at once.
 */
internal class OfflineSession private constructor(private val server: MinecraftServer, private val id: UUID, private val data: CompoundTag) {
    val inventory = Items(StoredItems.INVENTORY)
    val enderChest = Items(StoredItems.ENDER_CHEST)
    private var viewers = 0

    /** False once the player is about to join. Their data may have been loaded, so it must not be changed anymore. */
    val isValid: Boolean get() = sessions[id] === this && isOffline(server, id)

    fun open() {
        viewers++
    }

    fun close() {
        if (--viewers <= 0) sessions.remove(id, this)
    }

    fun edit(change: (CompoundTag) -> Unit) {
        change(data)
        OfflinePlayer.save(server, id, data)
    }

    inner class Items(private val slots: List<StoredSlot>) : SimpleContainer(slots.size) {
        private val unreadable = BooleanArray(slots.size)
        private val saved = Array(slots.size) { ItemStack.EMPTY }
        private var loading = true

        init {
            slots.forEachIndexed { index, slot ->
                val stack = StoredItems.read(data, slot, server.registryAccess())
                if (stack == null) unreadable[index] = true else setItem(index, stack)
                saved[index] = getItem(index).copy()
            }
            loading = false
        }

        fun isUsable(slot: Int): Boolean = !unreadable[slot]

        override fun setChanged() {
            super.setChanged()
            if (loading || !isValid) return
            val changed = slots.indices.filter { !unreadable[it] && !ItemStack.matches(saved[it], getItem(it)) }
            if (changed.isEmpty()) return
            edit { data ->
                for (index in changed) {
                    StoredItems.write(data, slots[index], getItem(index), server.registryAccess())
                    saved[index] = getItem(index).copy()
                }
            }
        }
    }

    companion object {
        private val sessions = HashMap<UUID, OfflineSession>()

        fun register() = ServerEvents.STOPPED.register { sessions.clear() }

        /** Null if the player was never on this server, or is online or about to be. */
        fun of(server: MinecraftServer, id: UUID): OfflineSession? {
            sessions[id]?.let { if (it.isValid) return it }
            if (!isOffline(server, id)) return null
            return OfflinePlayer.load(server, id)?.let { OfflineSession(server, id, it) }?.also { sessions[id] = it }
        }

        /** Changes the data once, also for those who are looking at it. */
        fun edit(server: MinecraftServer, id: UUID, change: (CompoundTag) -> Unit): Boolean {
            val session = of(server, id) ?: return false
            session.open()
            try {
                session.edit(change)
            } finally {
                session.close()
            }
            return true
        }

        private fun isOffline(server: MinecraftServer, id: UUID): Boolean {
            if (server.playerList.getPlayer(id) != null) return false
            // Newer versions load the data while the client is still being configured, before the player is in the list
            //? if >=1.20.2 {
            for (connection in server.connection.connections.toList()) {
                val owner = (connection.packetListener as? ServerCommonPacketListenerImpl)?.owner ?: continue
                //? if >=1.21.9 {
                /*if (owner.id() == id) return false
                *///?} else {
                if (owner.id == id) return false
                //?}
            }
            //?}
            return true
        }
    }
}
