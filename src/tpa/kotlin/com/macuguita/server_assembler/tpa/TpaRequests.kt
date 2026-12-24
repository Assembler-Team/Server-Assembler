package com.macuguita.server_assembler.tpa

import java.util.UUID

/** [here] asks the target to come to the requester, instead of the other way around. */
internal class TpaRequest(val requester: UUID, val here: Boolean, val expires: Long)

internal enum class SendResult { SENT, ALREADY_SENT, TOO_MANY }

/** The requests that wait for an answer, by the player who has to give it. Only used on the server thread. */
internal class TpaRequests(private val now: () -> Long = System::currentTimeMillis) {
    private val pending = HashMap<UUID, MutableList<TpaRequest>>()

    fun send(requester: UUID, target: UUID, here: Boolean, expiry: Int, max: Int): SendResult {
        val requests = valid(target)
        if (requests.any { it.requester == requester }) return SendResult.ALREADY_SENT
        if (requests.size >= max) return SendResult.TOO_MANY
        pending.getOrPut(target) { mutableListOf() } += TpaRequest(requester, here, now() + expiry)
        return SendResult.SENT
    }

    /** Removes and returns the latest request, only looking at those from [requester] if it is given. */
    fun take(target: UUID, requester: UUID? = null): TpaRequest? {
        val request = valid(target).lastOrNull { requester == null || it.requester == requester } ?: return null
        pending[target]?.remove(request)
        return request
    }

    /** Forgets the requests to and from a player who left. */
    fun forget(player: UUID) {
        pending.remove(player)
        pending.values.forEach { requests -> requests.removeIf { it.requester == player } }
    }

    fun clear() = pending.clear()

    private fun valid(target: UUID): List<TpaRequest> {
        val requests = pending[target] ?: return emptyList()
        requests.removeIf { it.expires <= now() }
        if (requests.isEmpty()) pending.remove(target)
        return requests
    }
}
