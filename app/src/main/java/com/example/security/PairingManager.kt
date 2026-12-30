package com.example.security

import com.example.model.PairedClientInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed class PairingResult {
    data class Success(
        val clientId: String,
        val sessionToken: String,
        val mediaTicket: String,
        val sessionExpiresAtMs: Long?,
        val ticketExpiresAtMs: Long
    ) : PairingResult()

    data class InvalidCredentials(val remainingAttempts: Int) : PairingResult()
    data class RateLimited(val retryAfterSeconds: Long) : PairingResult()
}

data class ValidatedSession(
    val clientId: String,
    val remoteAddress: String,
    val deviceLabel: String
)

private data class StoredSession(
    val clientId: String,
    val deviceLabel: String,
    val remoteAddress: String,
    val pairedAtMs: Long,
    @Volatile var lastSeenAtMs: Long,
    val sessionTokenHash: ByteArray,
    @Volatile var mediaTicketHash: ByteArray,
    val sessionExpiresAtMs: Long?,
    @Volatile var ticketExpiresAtMs: Long
)

private data class FailureBucket(
    val failedCount: Int,
    val lockedUntilMs: Long
)

class PairingManager(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        private const val MAX_FAILED_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 60_000L
        const val MEDIA_TICKET_TTL_MS = 2 * 60 * 60 * 1000L // 2 hours
        private const val TOKEN_BYTES = 24
    }

    private val secureRandom = SecureRandom()
    private val sessionsByClientId = ConcurrentHashMap<String, StoredSession>()
    private val failureBuckets = ConcurrentHashMap<String, FailureBucket>()
    private val credentialsLock = Any()

    @Volatile
    private var currentPinHash: ByteArray = ByteArray(0)

    @Volatile
    private var currentPinValue: String = ""

    @Volatile
    private var currentQrTokenHash: ByteArray = ByteArray(0)

    @Volatile
    private var currentQrTokenValue: String = ""

    private val _clientsFlow = MutableStateFlow<List<PairedClientInfo>>(emptyList())
    val clientsFlow: StateFlow<List<PairedClientInfo>> = _clientsFlow.asStateFlow()

    val pairingPin: String
        get() = synchronized(credentialsLock) {
            if (currentPinValue.isEmpty()) regenerateCredentialsInternal()
            currentPinValue
        }

    val pairingToken: String
        get() = synchronized(credentialsLock) {
            if (currentQrTokenValue.isEmpty()) regenerateCredentialsInternal()
            currentQrTokenValue
        }

    init {
        regenerateCredentials()
    }

    fun regenerateCredentials(): Pair<String, String> = synchronized(credentialsLock) {
        regenerateCredentialsInternal()
    }

    private fun regenerateCredentialsInternal(): Pair<String, String> {
        val pinNumber = secureRandom.nextInt(900_000) + 100_000
        val pin = pinNumber.toString()
        val token = generateRandomToken()
        currentPinValue = pin
        currentPinHash = sha256(pin)
        currentQrTokenValue = token
        currentQrTokenHash = sha256(token)
        return token to pin
    }

    fun pairClient(
        tokenInput: String?,
        pinInput: String?,
        remoteAddress: String,
        deviceLabel: String,
        tokenExpiryHours: Int
    ): PairingResult {
        val now = clockMs()
        val bucketKey = remoteAddress.ifBlank { "unknown" }
        val existingBucket = failureBuckets[bucketKey]
        if (existingBucket != null && existingBucket.lockedUntilMs > now) {
            val retryAfterSec = ((existingBucket.lockedUntilMs - now) + 999) / 1000
            return PairingResult.RateLimited(retryAfterSec.coerceAtLeast(1))
        }

        val normalizedToken = tokenInput?.trim().orEmpty()
        val normalizedPin = pinInput?.replace("\\s".toRegex(), "").orEmpty()

        val matched = synchronized(credentialsLock) {
            val tokenOk = normalizedToken.isNotEmpty() &&
                constantTimeEquals(sha256(normalizedToken), currentQrTokenHash)
            val pinOk = normalizedPin.length == 6 &&
                normalizedPin.all { it.isDigit() } &&
                constantTimeEquals(sha256(normalizedPin), currentPinHash)
            tokenOk || pinOk
        }

        if (!matched) {
            val previousCount = if (existingBucket != null && existingBucket.lockedUntilMs <= now) {
                if (existingBucket.failedCount >= MAX_FAILED_ATTEMPTS) 0 else existingBucket.failedCount
            } else {
                existingBucket?.failedCount ?: 0
            }
            val newCount = previousCount + 1
            return if (newCount >= MAX_FAILED_ATTEMPTS) {
                failureBuckets[bucketKey] = FailureBucket(newCount, now + LOCKOUT_DURATION_MS)
                PairingResult.RateLimited(LOCKOUT_DURATION_MS / 1000)
            } else {
                failureBuckets[bucketKey] = FailureBucket(newCount, 0L)
                PairingResult.InvalidCredentials(MAX_FAILED_ATTEMPTS - newCount)
            }
        }

        failureBuckets.remove(bucketKey)

        val clientId = UUID.randomUUID().toString().take(12)
        val sessionToken = generateRandomToken()
        val mediaTicket = generateRandomToken()
        val sessionExpiry = if (tokenExpiryHours > 0) {
            now + tokenExpiryHours.toLong() * 3_600_000L
        } else {
            null
        }
        val ticketExpiry = now + MEDIA_TICKET_TTL_MS

        val safeLabel = deviceLabel
            .replace(Regex("[\\r\\n\\t]"), " ")
            .trim()
            .ifBlank { "Web Browser" }
            .take(64)

        sessionsByClientId[clientId] = StoredSession(
            clientId = clientId,
            deviceLabel = safeLabel,
            remoteAddress = bucketKey,
            pairedAtMs = now,
            lastSeenAtMs = now,
            sessionTokenHash = sha256(sessionToken),
            mediaTicketHash = sha256(mediaTicket),
            sessionExpiresAtMs = sessionExpiry,
            ticketExpiresAtMs = ticketExpiry
        )
        publishClients()

        return PairingResult.Success(
            clientId = clientId,
            sessionToken = sessionToken,
            mediaTicket = mediaTicket,
            sessionExpiresAtMs = sessionExpiry,
            ticketExpiresAtMs = ticketExpiry
        )
    }

    fun validateSessionToken(rawToken: String?): ValidatedSession? {
        if (rawToken.isNullOrBlank()) return null
        val incomingHash = sha256(rawToken.trim())
        val now = clockMs()
        pruneExpired(now)

        for (session in sessionsByClientId.values) {
            if (constantTimeEquals(incomingHash, session.sessionTokenHash)) {
                session.lastSeenAtMs = now
                return ValidatedSession(
                    clientId = session.clientId,
                    remoteAddress = session.remoteAddress,
                    deviceLabel = session.deviceLabel
                )
            }
        }
        return null
    }

    fun validateMediaTicket(rawTicket: String?): ValidatedSession? {
        if (rawTicket.isNullOrBlank()) return null
        val incomingHash = sha256(rawTicket.trim())
        val now = clockMs()
        pruneExpired(now)

        for (session in sessionsByClientId.values) {
            if (session.ticketExpiresAtMs > now &&
                constantTimeEquals(incomingHash, session.mediaTicketHash)
            ) {
                session.lastSeenAtMs = now
                return ValidatedSession(
                    clientId = session.clientId,
                    remoteAddress = session.remoteAddress,
                    deviceLabel = session.deviceLabel
                )
            }
        }
        return null
    }

    fun refreshMediaTicket(rawSessionToken: String?): Pair<String, Long>? {
        val validated = validateSessionToken(rawSessionToken) ?: return null
        val session = sessionsByClientId[validated.clientId] ?: return null
        val newTicket = generateRandomToken()
        val newExpiry = clockMs() + MEDIA_TICKET_TTL_MS
        session.mediaTicketHash = sha256(newTicket)
        session.ticketExpiresAtMs = newExpiry
        return newTicket to newExpiry
    }

    fun revokeClient(clientId: String): Boolean {
        val removed = sessionsByClientId.remove(clientId) != null
        if (removed) publishClients()
        return removed
    }

    fun revokeBySessionToken(rawToken: String?): Boolean {
        val validated = validateSessionToken(rawToken) ?: return false
        return revokeClient(validated.clientId)
    }

    fun revokeAllClients(): Int {
        val count = sessionsByClientId.size
        sessionsByClientId.clear()
        publishClients()
        return count
    }

    fun getActiveClients(): List<PairedClientInfo> {
        pruneExpired(clockMs())
        return sessionsByClientId.values
            .sortedByDescending { it.lastSeenAtMs }
            .map {
                PairedClientInfo(
                    clientId = it.clientId,
                    deviceLabel = it.deviceLabel,
                    remoteAddress = it.remoteAddress,
                    pairedAtMs = it.pairedAtMs,
                    lastSeenAtMs = it.lastSeenAtMs,
                    expiresAtMs = it.sessionExpiresAtMs
                )
            }
    }

    private fun pruneExpired(now: Long) {
        var changed = false
        val iterator = sessionsByClientId.entries.iterator()
        while (iterator.hasNext()) {
            val session = iterator.next().value
            if (session.sessionExpiresAtMs != null && session.sessionExpiresAtMs <= now) {
                iterator.remove()
                changed = true
            }
        }
        if (changed) publishClients()
    }

    private fun publishClients() {
        _clientsFlow.value = sessionsByClientId.values
            .sortedByDescending { it.lastSeenAtMs }
            .map {
                PairedClientInfo(
                    clientId = it.clientId,
                    deviceLabel = it.deviceLabel,
                    remoteAddress = it.remoteAddress,
                    pairedAtMs = it.pairedAtMs,
                    lastSeenAtMs = it.lastSeenAtMs,
                    expiresAtMs = it.sessionExpiresAtMs
                )
            }
    }

    private fun generateRandomToken(): String {
        val bytes = ByteArray(TOKEN_BYTES)
        secureRandom.nextBytes(bytes)
        return encodeBase64UrlNoPadding(bytes)
    }

    private fun encodeBase64UrlNoPadding(input: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val sb = StringBuilder((input.size * 4 + 2) / 3)
        var i = 0
        while (i < input.size) {
            val b0 = input[i++].toInt() and 0xFF
            val hasB1 = i < input.size
            val b1 = if (hasB1) input[i++].toInt() and 0xFF else 0
            val hasB2 = i < input.size
            val b2 = if (hasB2) input[i++].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(alphabet[(triple ushr 18) and 0x3F])
            sb.append(alphabet[(triple ushr 12) and 0x3F])
            if (hasB1) sb.append(alphabet[(triple ushr 6) and 0x3F])
            if (hasB2) sb.append(alphabet[triple and 0x3F])
        }
        return sb.toString()
    }

    private fun sha256(value: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(value.toByteArray(Charsets.UTF_8))
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return MessageDigest.isEqual(a, b)
    }
}
