package com.yehor.finora.domain.dataio

import kotlinx.serialization.Serializable

enum class ImportFailure {
    UNREADABLE,
    TOO_LARGE,
    NOT_ENOUGH_SPACE, // reading the chosen file
    NOT_SQLITE,
    NOT_FINORA,
    NEWER_VERSION,
    UNKNOWN_SCHEMA,
    UNSAFE_OBJECTS,
    CORRUPT,
    FOREIGN_KEY_VIOLATIONS,
    MIGRATION_FAILED,
    UNEXPECTED_OBJECTS,
    CURRENCY_MISMATCH,
    BALANCE_OVERFLOW,
    INVARIANT_VIOLATIONS,
}

@Serializable
data class ImportProblem(
    val check: String,
    val subject: String,
)

@Serializable
data class DataSummary(
    val accounts: Int,
    val activeAccounts: Int,
    val categories: Int,
    val tags: Int,
    val transactions: Int, // INCOME + EXPENSE
    val transfers: Int,
    val schedules: Int,
    val firstOperationAt: Long?,
    val lastOperationAt: Long?, // epoch ms, opening balances excluded
    val databaseBytes: Long,
    val schemaVersion: Int,
)

sealed interface StagingResult {
    data class Ready(
        val summary: DataSummary,
        val upgradedFrom: Int?,
        val sizeBytes: Long,
        val sha256: String,
    ) : StagingResult

    data class Rejected(
        val failure: ImportFailure,
        val problems: List<ImportProblem>,
        val totalProblems: Int,
    ) : StagingResult
}

@Serializable
data class PendingImportMarker(
    val format: Int = 1,
    val stagingFile: String,
    val sizeBytes: Long,
    val sha256: String,
    val createdAt: Long,
    val summary: DataSummary? = null,
)

@Serializable
data class ImportOutcome(
    val format: Int = 1,
    val success: Boolean,
    val reason: String? = null,
    val summary: DataSummary? = null,
) {
    companion object {
        /** "Delete all data" ran: the app started from an empty database. */
        const val REASON_WIPED = "WIPED"

        /** The data came back with the app from the Google backup. */
        const val REASON_CLOUD = "CLOUD"
    }
}

object KnownSchemas {
    val identityHashes: Map<Int, String> = mapOf(
        1 to "47c8a7411cf5ec364d7f1653929306bc",
        2 to "bc27b988dc1b760155ba97c9020680b8",
        3 to "04921f168acbcd459670725d7c26a468",
        4 to "ac53589c37c83623dc57104706da2af7",
        5 to "8a8010485a5632ac1427ab0f9149c1ff",
        6 to "a2a8cda686a1493382e7c650aec00cfc",
        7 to "8d0b6fc37973460c02f4ea601713557f",
        8 to "7bd5ff6789dd55b8dc95ec903c9c84ac",
        9 to "20b77906ce5e5a7b68d2075b2248bb05",
        10 to "6f961465a4de8ed9745a632c87be9ae2",
        11 to "8b33f278bd07f794017e279afb09f141",
        12 to "e76700623f3157ffb1f3c44e65675b27",
        13 to "eda34f69790c842b5436ea82e22584e6",
    )
}
