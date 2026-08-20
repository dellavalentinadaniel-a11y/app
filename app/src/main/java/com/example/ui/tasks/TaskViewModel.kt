package com.example.ui.tasks

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TaskRepository
import com.example.data.calendar.CalendarHelper
import com.example.data.db.AppDatabase
import com.example.data.gemini.GeminiHelper
import com.example.data.reminder.ReminderManager
import com.example.model.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TaskViewModel(application: Application) : AndroidViewModel(application) {
    
    private val taskDao = AppDatabase.getDatabase(application).taskDao()
    private val calendarHelper = CalendarHelper(application)
    private val reminderManager = ReminderManager(application)
    private val repository = TaskRepository(taskDao, calendarHelper, reminderManager)
    
    val geminiHelper = GeminiHelper(repository)
    
    val tasks: StateFlow<List<Task>> = repository.allTasks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
        
    private val _chatMessages = MutableStateFlow<List<Pair<String, Boolean>>>(emptyList())
    val chatMessages: StateFlow<List<Pair<String, Boolean>>> = _chatMessages.asStateFlow()

    private val _isChatLoading = MutableStateFlow(false)
    val isChatLoading: StateFlow<Boolean> = _isChatLoading.asStateFlow()

    fun insertTask(task: Task) {
        viewModelScope.launch {
            repository.insertTask(task)
        }
    }

    fun updateTask(task: Task) {
        viewModelScope.launch {
            repository.updateTask(task)
        }
    }

    fun deleteTask(task: Task) {
        viewModelScope.launch {
            repository.deleteTask(task)
        }
    }
    
    fun toggleTaskCompletion(task: Task) {
        updateTask(task.copy(isCompleted = !task.isCompleted))
    }

    fun sendChatMessage(message: String) {
        viewModelScope.launch {
            val currentList = _chatMessages.value.toMutableList()
            currentList.add(Pair(message, true)) // true for user message
            _chatMessages.value = currentList
            
            _isChatLoading.value = true
            
            val response = geminiHelper.sendMessage(message)
            
            val updatedList = _chatMessages.value.toMutableList()
            updatedList.add(Pair(response, false)) // false for AI message
            _chatMessages.value = updatedList
            _isChatLoading.value = false
        }
    }
}
