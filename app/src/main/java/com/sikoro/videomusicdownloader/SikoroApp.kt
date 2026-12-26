package com.sikoro.videomusicdownloader

import android.app.Application
import com.sikoro.videomusicdownloader.data.DownloadManager
import com.sikoro.videomusicdownloader.data.SearchRepository
import com.sikoro.videomusicdownloader.data.Storage

class AppContainer(application: Application) {
    val storage: Storage by lazy { Storage(application) }
    val searchRepository: SearchRepository by lazy { SearchRepository() }
    val downloadManager: DownloadManager by lazy { DownloadManager(application, storage) }
}

class SikoroApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
