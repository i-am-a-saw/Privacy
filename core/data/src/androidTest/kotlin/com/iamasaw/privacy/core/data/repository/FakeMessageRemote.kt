package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.network.dto.MessageCursorDto
import com.iamasaw.privacy.core.network.dto.MessageDto
import com.iamasaw.privacy.core.network.dto.MessageInsertDto
import com.iamasaw.privacy.core.network.message.MessageRemoteDataSource
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant

internal class FakeMessageRemote : MessageRemoteDataSource {
    var online = false
    var loseNextResponse = false
    var replayNextPage = false

    val insertCalls = mutableListOf<MessageInsertDto>()
    val fetchCursors = mutableListOf<MessageCursorDto?>()
    val stored = linkedMapOf<String, MessageDto>()

    fun accept(message: MessageInsertDto): MessageDto =
        stored.getOrPut(message.id) {
            MessageDto(
                id = message.id,
                conversationId = message.conversationId,
                senderId = message.senderId,
                payload = message.payload.copyOf(),
                cipherSuite = message.cipherSuite,
                createdAt =
                    Instant
                        .parse("2026-12-05T12:01:00Z")
                        .plusMillis(stored.size.toLong())
                        .toString(),
            )
        }

    override suspend fun insert(message: MessageInsertDto): MessageDto {
        insertCalls += message
        if (!online) throw IOException("Fake message service is offline")
        val response = accept(message)
        if (loseNextResponse) {
            loseNextResponse = false
            throw SocketTimeoutException("Committed, but the response was lost")
        }
        return response
    }

    override suspend fun fetchSince(
        cursor: MessageCursorDto?,
        pageSize: Int,
    ): List<MessageDto> {
        fetchCursors += cursor
        if (!online) throw IOException("Fake message service is offline")

        val ordered =
            stored.values.sortedWith(
                compareBy<MessageDto> { Instant.parse(it.createdAt) }.thenBy { it.id },
            )
        if (replayNextPage) {
            replayNextPage = false
            return ordered.take(pageSize)
        }
        return ordered
            .filter { row ->
                if (cursor == null) {
                    true
                } else {
                    val compared = Instant.parse(row.createdAt).compareTo(Instant.parse(cursor.createdAt))
                    compared > 0 || (compared == 0 && row.id > cursor.id)
                }
            }.take(pageSize)
    }
}
