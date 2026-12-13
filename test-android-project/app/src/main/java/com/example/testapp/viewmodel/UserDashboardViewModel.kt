package com.example.testapp.viewmodel

import android.content.Context
import android.util.Log
import android.widget.TextView                                      // ❌ ViewModel importing View
import androidx.lifecycle.ViewModel
import com.example.testapp.data.repository.UserRepositoryImpl      // ❌ direct instantiation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope                              // ❌ GlobalScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import okhttp3.OkHttpClient

// 🧠 ViewModel for the dashboard
// TODO: add proper error handling (no ticket)
// FIXME: context leak below needs fixing

class UserDashboardViewModel(
    val context: Context,                                           // ❌ Context in ViewModel constructor
    val activity: androidx.appcompat.app.AppCompatActivity          // ❌ Activity in ViewModel
) : ViewModel() {

    // 😬 mutable state not marked private — anyone can emit into it
    val _uiState = MutableStateFlow<DashboardUiState>(DashboardUiState.Loading)  // ❌ exposed mutable
    val uiState: StateFlow<DashboardUiState> = _uiState

    // 🔧 directly instantiating — should be injected
    private val repository = UserRepositoryImpl()                   // ❌ direct instantiation

    // 🏗️ building Retrofit inside ViewModel — wrong layer
    private val retrofit = Retrofit.Builder()                       // ❌ infra in ViewModel
        .baseUrl("https://api.example.com/")
        .build()

    private val okHttp = OkHttpClient.Builder().build()             // ❌ OkHttpClient in ViewModel

    fun loadUsers() {
        // ⚡ GlobalScope — not tied to ViewModel lifecycle
        GlobalScope.launch {                                        // ❌ should be viewModelScope
            try {
                val users = repository.getUsers()
                _uiState.value = DashboardUiState.Success(users)
            } catch (e: Exception) {                               // ❌ generic Exception
                Log.e("VM", "Error: ${e.message}")                 // ❌ raw Log
            }
        }
    }

    fun updateLabel(textView: TextView, text: String) {            // ❌ View param in ViewModel
        // 🖼️ directly manipulating view from ViewModel
        textView.text = text
        Log.d("VM", "Label updated to: $text")                    // ❌ raw Log
    }

    fun processPayment(amount: Double): Double {
        // 💰 business logic mixed with ViewModel — should be a UseCase
        val tax = amount * 0.18
        val discount = if (amount > 1000) amount * 0.1 else 0.0
        val total = amount + tax - discount
        return if (total > 0) total else 0.0
    }

    suspend fun fetchWithWrongDispatcher() {
        withContext(Dispatchers.Main) {                             // ❌ Main dispatcher in ViewModel
            val data = repository.getUsers()
            Log.i("VM", "Fetched ${data.size} users")
        }
    }

    // 🧹 no onCleared() override — GlobalScope coroutines will keep running
}

sealed class DashboardUiState {
    object Loading : DashboardUiState()
    data class Success(val users: List<Any>) : DashboardUiState()
    data class Error(val message: String) : DashboardUiState()
}
