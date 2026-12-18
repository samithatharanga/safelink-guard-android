package com.example.ui.localization

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.example.domain.AppLanguage
import java.util.Locale

val LocalAppResources = staticCompositionLocalOf<Resources> {
    error("LocalAppResources not provided")
}

@Composable
fun ProvideLocalizedResources(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val localizedResources = remember(baseContext, language) {
        val locale = Locale.forLanguageTag(language.code)
        val config = Configuration(baseContext.resources.configuration).apply {
            setLocale(locale)
        }
        baseContext.createConfigurationContext(config).resources
    }
    CompositionLocalProvider(LocalAppResources provides localizedResources) {
        content()
    }
}

@Composable
@ReadOnlyComposable
fun appString(@StringRes id: Int): String =
    LocalAppResources.current.getString(id)

@Composable
@ReadOnlyComposable
fun appString(@StringRes id: Int, vararg formatArgs: Any): String =
    LocalAppResources.current.getString(id, *formatArgs)
