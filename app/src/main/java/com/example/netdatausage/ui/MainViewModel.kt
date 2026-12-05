package com.example.netdatausage.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.netdatausage.SessionStore
import kotlinx.coroutines.flow.StateFlow

class MainViewModel : ViewModel() {
    val state: StateFlow<com.example.netdatausage.engine.SessionSnapshot> = SessionStore.state
    val historyVersion = SessionStore.historyVersion
    val scope = viewModelScope
}
