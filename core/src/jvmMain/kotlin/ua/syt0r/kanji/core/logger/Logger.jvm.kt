package ua.syt0r.kanji.core.logger

actual fun platformLogMessage(message: String) {
    println("[KanjiDojo] $message")
}

actual fun platformLogMethod() {
    println("[KanjiDojo] ${Thread.currentThread().stackTrace.getOrNull(4)}")
}

actual fun platformLogError(message: String) {
    System.err.println("[KanjiDojo] $message")
}
