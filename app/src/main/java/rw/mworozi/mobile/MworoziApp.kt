package rw.mworozi.mobile

import android.app.Application
import rw.mworozi.mobile.di.AppContainer

class MworoziApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
