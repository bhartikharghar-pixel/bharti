package com.google.firebase

import android.content.Context
import java.util.Date

// Offline app: Firebase ki library nahi hai. Ye usi naam ki chhoti classes hain, taaki app ka baaki code (src/main) dono app me ek hi rahe.

// FirebaseException: play-services-basement (Google login, Drive backup wali library) me pehle se hai
class FirebaseOptions
class FirebaseApp private constructor(val name: String, val options: FirebaseOptions) {
    companion object {
        private val list = linkedMapOf("[DEFAULT]" to FirebaseApp("[DEFAULT]", FirebaseOptions()))
        @Suppress("UNUSED_PARAMETER") fun getApps(ctx: Context): List<FirebaseApp> = list.values.toList()
        @Suppress("UNUSED_PARAMETER") fun initializeApp(ctx: Context, o: FirebaseOptions, name: String): FirebaseApp = list.getOrPut(name) { FirebaseApp(name, o) }
        fun getInstance(): FirebaseApp = list.getValue("[DEFAULT]")
    }
}

data class Timestamp(val seconds: Long, val nanoseconds: Int) {
    constructor(d: Date) : this(Math.floorDiv(d.time, 1000L), (Math.floorMod(d.time, 1000L) * 1_000_000L).toInt())
    fun toDate(): Date = Date(seconds * 1000 + nanoseconds / 1_000_000)
}
