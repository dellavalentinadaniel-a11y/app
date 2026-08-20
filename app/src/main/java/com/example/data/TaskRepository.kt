package com.example.data

import com.example.data.calendar.CalendarHelper
import com.example.data.db.TaskDao
import com.example.data.reminder.ReminderManager
import com.example.model.Task
import kotlinx.coroutines.flow.Flow

class TaskRepository(
    private val taskDao: TaskDao,
    private val calendarHelper: CalendarHelper,
    private val reminderManager: ReminderManager
) {
    val allTasks: Flow<List<Task>> = taskDao.getAllTasks()

    suspend fun getTaskById(id: Int): Task? {
        return taskDao.getTaskById(id)
    }

    suspend fun insertTask(task: Task) {
        var eventId: Long? = null
        if (task.dueDateMillis != null) {
            eventId = calendarHelper.addEvent(task.title, task.description, task.dueDateMillis)
        }
        val taskWithEvent = task.copy(calendarEventId = eventId)
        val id = taskDao.insertTask(taskWithEvent).toInt()
        val savedTask = taskWithEvent.copy(id = id)
        
        if (savedTask.dueDateMillis != null && !savedTask.isCompleted) {
            reminderManager.scheduleReminder(savedTask)
        }
    }

    suspend fun updateTask(task: Task) {
        val existingTask = taskDao.getTaskById(task.id)
        
        var eventId = task.calendarEventId
        if (task.dueDateMillis != null) {
            if (eventId != null) {
                calendarHelper.updateEvent(eventId, task.title, task.description, task.dueDateMillis)
            } else {
                eventId = calendarHelper.addEvent(task.title, task.description, task.dueDateMillis)
            }
        } else if (eventId != null) {
            calendarHelper.deleteEvent(eventId)
            eventId = null
        }
        
        val updatedTask = task.copy(calendarEventId = eventId)
        taskDao.updateTask(updatedTask)
        
        if (updatedTask.dueDateMillis != null && !updatedTask.isCompleted) {
            reminderManager.scheduleReminder(updatedTask)
        } else {
            reminderManager.cancelReminder(updatedTask.id)
        }
    }

    suspend fun deleteTask(task: Task) {
        if (task.calendarEventId != null) {
            calendarHelper.deleteEvent(task.calendarEventId)
        }
        reminderManager.cancelReminder(task.id)
        taskDao.deleteTask(task)
    }
}
