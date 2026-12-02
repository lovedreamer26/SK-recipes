package com.sk.app

import android.app.Application
import android.content.Context
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.CookingRepository
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.data.repo.ShoppingRepository
import com.sk.app.data.settings.SettingsRepository
import com.sk.app.cooking.Notifications

/** Контейнер зависимостей — приложение однопроцессное, внедрение через него. */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val database: SkDatabase = SkDatabase.build(context)

    val photoStorage = com.sk.app.data.PhotoStorage(context)

    val settings = SettingsRepository(context)
    val recipes = RecipeRepository(database)
    val products = ProductRepository(database)
    val shopping = ShoppingRepository(database)
    val cooking = CookingRepository(database)
    val backup = com.sk.app.data.repo.BackupRepository(context, database, photoStorage)
}

class SkApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannel(this)
    }
}
