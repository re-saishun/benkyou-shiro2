package ua.syt0r.kanji.core

interface AppSecretsConfig {

    val supabaseUrl: String
    val supabaseAnonKey: String
    val googleWebClientId: String

    val isSupabaseConfigured: Boolean
        get() = supabaseUrl.isNotBlank() && supabaseAnonKey.isNotBlank()

    val resolvedAppGithubUrl: String
        get() = "https://github.com/re-saishun/benkyou-shiro2"

}
