package online.fujinet.go.atari7800

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Session.init(this)
    }
}
