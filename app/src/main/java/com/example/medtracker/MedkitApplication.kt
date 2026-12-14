package com.example.medtracker

import android.app.Application
import com.example.medtracker.data.MedkitServices

class MedkitApplication : Application() {
    internal val services by lazy { MedkitServices(this) }
}
