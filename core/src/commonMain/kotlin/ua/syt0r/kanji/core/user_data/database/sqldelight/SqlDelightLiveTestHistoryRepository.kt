package ua.syt0r.kanji.core.user_data.database.sqldelight

import kotlinx.datetime.Instant
import ua.syt0r.kanji.core.user_data.database.LiveTestHistoryRecord
import ua.syt0r.kanji.core.user_data.database.LiveTestHistoryRepository
import ua.syt0r.kanji.core.user_data.database.ObservableRepository
import ua.syt0r.kanji.core.user_data.database.ObservableUserDataRepository
import ua.syt0r.kanji.core.user_data.database.UserDataDatabaseContract
import ua.syt0r.kanji.core.userdata.db.Live_test_history

class SqlDelightLiveTestHistoryRepository(
    observableRepository: ObservableUserDataRepository
) : LiveTestHistoryRepository,
    ObservableRepository by observableRepository,
    UserDataDatabaseContract.TransactionScope by observableRepository {

    constructor(
        databaseManager: UserDataDatabaseContract.Manager
    ) : this(ObservableUserDataRepository(databaseManager))

    override suspend fun saveSession(record: LiveTestHistoryRecord) {
        writeTransaction {
            upsertLiveTestHistory(
                room_id = record.roomId,
                room_code = record.roomCode,
                room_name = record.roomName,
                category = record.category,
                sub_mode = record.subMode,
                points = record.points.toLong(),
                rank = record.rank.toLong(),
                total_participants = record.totalParticipants.toLong(),
                app_version = record.appVersion,
                recorded_at = record.recordedAt.toEpochMilliseconds()
            )
        }
    }

    override suspend fun getAll(): List<LiveTestHistoryRecord> = readTransaction {
        getAllLiveTestHistory().executeAsList().map { it.toEntity() }
    }

    override suspend fun getByRoomId(roomId: String): LiveTestHistoryRecord? = readTransaction {
        getLiveTestHistoryByRoomId(roomId).executeAsOneOrNull()?.toEntity()
    }

    override suspend fun deleteById(id: Long) {
        writeTransaction {
            deleteLiveTestHistoryById(id)
        }
    }

    private fun Live_test_history.toEntity() = LiveTestHistoryRecord(
        id = id,
        roomId = room_id,
        roomCode = room_code,
        roomName = room_name,
        category = category,
        subMode = sub_mode,
        points = points.toInt(),
        rank = rank.toInt(),
        totalParticipants = total_participants.toInt(),
        appVersion = app_version,
        recordedAt = Instant.fromEpochMilliseconds(recorded_at)
    )

}
