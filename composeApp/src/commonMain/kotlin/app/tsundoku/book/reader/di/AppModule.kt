package app.tsundoku.book.reader.di

import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.dsl.KoinAppDeclaration

/**
 * Single entry point for dependency injection, called from BaseApp on Android
 * and from MainViewController on iOS.
 */
fun initKoin(appDeclaration: KoinAppDeclaration = {}): KoinApplication = startKoin {
    appDeclaration()
    modules(
        platformModule,
        networkModule,
        dataModule,
        viewModelModule
    )
}
