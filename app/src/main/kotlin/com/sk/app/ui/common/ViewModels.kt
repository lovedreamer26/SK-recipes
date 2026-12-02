package com.sk.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.ui.platform.LocalContext
import com.sk.app.AppContainer
import com.sk.app.SkApplication

/** Доступ к контейнеру зависимостей из Compose. */
@Composable
fun appContainer(): AppContainer {
    val context = LocalContext.current
    return remember(context) { (context.applicationContext as SkApplication).container }
}

/** Создание ViewModel с доступом к контейнеру. */
@Composable
inline fun <reified VM : ViewModel> skViewModel(
    key: String? = null,
    crossinline factory: (AppContainer) -> VM
): VM {
    val container = appContainer()
    val provider = remember(container) {
        viewModelFactory { initializer { factory(container) } }
    }
    return if (key != null) viewModel(key = key, factory = provider) else viewModel(factory = provider)
}
