package com.example.testapp.ui

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import com.example.testapp.data.repository.UserRepositoryImpl        // ❌ UI importing data layer directly
import com.example.testapp.data.remote.ApiService                   // ❌ UI importing API service
import kotlinx.coroutines.GlobalScope                               // ❌ bad import
import kotlinx.coroutines.launch
import retrofit2.Retrofit

// 🏠 This is the main dashboard screen
// TODO: clean this up later (no ticket referenced)
// FIXME: this whole file needs refactoring

class UserDashboardActivity : AppCompatActivity() {

    // 😬 storing context statically — this is fine right? (spoiler: no)
    companion object {
        var appContext: Context? = null                              // ❌ static Context
        var currentActivity: UserDashboardActivity? = null          // ❌ static Activity reference
        const val TAG = "UserDashboard"
    }

    // 🔧 direct instantiation instead of injection
    private val userRepository = UserRepositoryImpl()               // ❌ should be injected

    // 💀 handler as inner class — classic leak
    inner class MyUpdateHandler : Handler(Looper.getMainLooper()) { // ❌ inner Handler
        override fun handleMessage(msg: android.os.Message) {
            // 🔄 update UI
            Log.d(TAG, "Handling message: ${msg.what}")             // ❌ raw Log in production code
        }
    }

    private val handler = MyUpdateHandler()
    private lateinit var tvUsername: TextView
    private lateinit var tvScore: TextView

    // 🎬 sensor manager — registered but never unregistered
    private lateinit var sensorManager: android.hardware.SensorManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 😅 setting static refs
        appContext = applicationContext
        currentActivity = this                                      // ❌ leak

        tvUsername = TextView(this)
        tvScore = TextView(this)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager

        loadUserData()
        startPolling()
        calculateUserLevel(1500, 3, true)   // 🤔 business logic call right here in Activity
    }

    override fun onStart() {
        super.onStart()
        // 📡 registering sensor listener
        val accelerometer = sensorManager.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        sensorManager.registerListener(                             // ❌ no matching unregisterListener
            object : android.hardware.SensorEventListener {
                override fun onSensorChanged(event: android.hardware.SensorEvent?) {
                    Log.v(TAG, "Sensor changed: ${event?.values?.get(0)}")  // ❌ Log.v
                }
                override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
            },
            accelerometer,
            android.hardware.SensorManager.SENSOR_DELAY_NORMAL
        )
    }

    // 🔄 this polls every 5 seconds — using GlobalScope, oops
    private fun startPolling() {
        GlobalScope.launch {                                        // ❌ GlobalScope in Activity
            try {
                val users = userRepository.getUsers()
                // update UI
            } catch (e: Exception) {                               // ❌ catching generic Exception
                Log.e(TAG, "Failed to load: ${e.message}")        // ❌ raw Log
            }
        }

        // 🕐 delayed handler post
        handler.postDelayed({
            refreshDashboard()
        }, 5000)
    }

    // 💼 THIS IS BUSINESS LOGIC SITTING IN AN ACTIVITY — should be in ViewModel/UseCase
    private fun calculateUserLevel(score: Int, streak: Int, isPremium: Boolean): String {
        // 🧮 complex calculation — definitely not UI concern
        if (score > 1000 && streak > 2) {
            if (isPremium) {
                val bonus = score * 0.2
                val finalScore = score + bonus
                return when {
                    finalScore > 2000 -> "Diamond"
                    finalScore > 1500 -> "Platinum"
                    else -> "Gold"
                }
            } else {
                return if (score > 1200) "Silver" else "Bronze"
            }
        }
        return "Beginner"
    }

    // 📦 another business logic method in Activity
    private fun applyDiscountLogic(price: Double, userType: String): Double {
        // 🎫 discount rules — 100% should be in domain layer
        return when (userType) {
            "premium" -> price * 0.8
            "student" -> price * 0.9
            "enterprise" -> price * 0.6
            else -> price
        }
    }

    private fun loadUserData() {
        // 🌐 direct Retrofit usage in Activity — wrong layer
        val retrofit = Retrofit.Builder()                           // ❌ infrastructure in UI
            .baseUrl("https://api.example.com/")
            .build()

        // 📝 hardcoded string shown to user
        tvUsername.setText("Welcome back!")                        // ❌ hardcoded user-visible string
        tvScore.setText("Your score: 1500 pts")                   // ❌ hardcoded

        Log.i(TAG, "User data loaded")                            // ❌ Log.i
    }

    private fun refreshDashboard() {
        // 💥 force unwrap — crash waiting to happen
        val name = intent.getStringExtra("USER_NAME")!!           // ❌ force unwrap
        val id   = intent.getStringExtra("USER_ID")!!             // ❌ force unwrap
        tvUsername.text = "Hello $name (#$id)"
    }

    override fun onDestroy() {
        super.onDestroy()
        // 🧹 trying to clean up... but forgot sensorManager.unregisterListener
        currentActivity = null
        // handler.removeCallbacksAndMessages(null)  -- commented out, oops
        // ☠️ appContext is never cleared either
    }
}
