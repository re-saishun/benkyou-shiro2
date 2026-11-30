package ua.syt0r.kanji.core.security

interface SecureStorage {
    suspend fun read(key: String): String?
    suspend fun write(key: String, value: String)
    suspend fun delete(key: String)
}

class InMemorySecureStorage : SecureStorage {
    private val map = mutableMapOf<String, String>()

    override suspend fun read(key: String): String? = map[key]

    override suspend fun write(key: String, value: String) {
        map[key] = value
    }

    override suspend fun delete(key: String) {
        map.remove(key)
    }
}
