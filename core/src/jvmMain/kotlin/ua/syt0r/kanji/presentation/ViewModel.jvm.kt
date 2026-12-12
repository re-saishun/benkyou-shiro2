package ua.syt0r.kanji.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import org.koin.compose.koinInject
import org.koin.core.definition.Definition
import org.koin.core.module.Module
import org.koin.core.module.dsl.factory
import org.koin.core.parameter.parametersOf

actual inline fun <reified T> Module.platformMultiplatformViewModel(
    crossinline scope: Definition<T>
) {
    factory { scope(it) }
}

@Composable
actual inline fun <reified T> platformGetMultiplatformViewModel(
    args: Array<out Any>
): T {
    val coroutineScope = rememberCoroutineScope()
    return koinInject(parameters = { parametersOf(coroutineScope, *args) })
}
