package com.example.data.gemini

import com.example.BuildConfig
import com.example.data.TaskRepository
import com.example.model.Priority
import com.example.model.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GeminiHelper(private val repository: TaskRepository) {
    
    private val conversationHistory = mutableListOf<Content>()
    private val json = Json { ignoreUnknownKeys = true }

    private val toolsList = listOf(
        buildJsonObject {
            putJsonArray("functionDeclarations") {
                add(buildJsonObject {
                    put("name", "createTask")
                    put("description", "Create a new task with optional due date, tags, and priority.")
                    putJsonObject("parameters") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("title") { put("type", "STRING") }
                            putJsonObject("description") { put("type", "STRING") }
                            putJsonObject("dueDateMillis") {
                                put("type", "NUMBER")
                                put("description", "Due date in milliseconds since epoch, or omit if no date.")
                            }
                            putJsonObject("tags") {
                                put("type", "STRING")
                                put("description", "Comma separated list of tags")
                            }
                            putJsonObject("priority") {
                                put("type", "STRING")
                                put("description", "LOW, MEDIUM, or HIGH")
                            }
                        }
                        putJsonArray("required") { add("title") }
                    }
                })
                add(buildJsonObject {
                    put("name", "deleteTask")
                    put("description", "Delete a task by its ID.")
                    putJsonObject("parameters") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("id") {
                                put("type", "NUMBER")
                            }
                        }
                        putJsonArray("required") { add("id") }
                    }
                })
                add(buildJsonObject {
                    put("name", "getTasks")
                    put("description", "Get a list of all current tasks and their IDs.")
                    putJsonObject("parameters") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("filter") {
                                put("type", "STRING")
                            }
                        }
                    }
                })
            }
        }
    )
    
    private val systemInstruction = Content(
        parts = listOf(Part(text = "You are an AI task manager. The current time is ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())}. You can help users manage tasks by creating them. ALWAYS use the 'createTask' function when the user asks to create a task, schedule an event, set a reminder, or notes something they need to do. If the user mentions a relative time (e.g., 'tomorrow at 10am'), convert it to milliseconds since epoch based on the current time and pass it as dueDateMillis. Calculate exact timestamps for dates. If they specify urgency, set the priority. Be concise in your responses."))
    )

    suspend fun sendMessage(message: String): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        
        conversationHistory.add(Content(parts = listOf(Part(text = message))))
        
        val request = GenerateContentRequest(
            contents = conversationHistory,
            tools = toolsList,
            systemInstruction = systemInstruction
        )
        
        try {
            val response = RetrofitClient.service.generateContent(apiKey, request)
            
            val candidate = response.candidates.firstOrNull()?.content
            if (candidate != null) {
                conversationHistory.add(candidate)
                
                val part = candidate.parts.firstOrNull()
                if (part?.functionCall != null) {
                    val functionName = part.functionCall["name"]?.jsonPrimitive?.content
                    val args = part.functionCall["args"]?.jsonObject
                    
                    if (functionName == "createTask") {
                        val title = args?.get("title")?.jsonPrimitive?.content ?: "New Task"
                        val description = args?.get("description")?.jsonPrimitive?.content ?: ""
                        val dueDateMillis = args?.get("dueDateMillis")?.jsonPrimitive?.content?.toLongOrNull()
                        val tags = args?.get("tags")?.jsonPrimitive?.content ?: ""
                        val priorityStr = args?.get("priority")?.jsonPrimitive?.content ?: "MEDIUM"
                        val priority = try { Priority.valueOf(priorityStr.uppercase()) } catch (e: Exception) { Priority.MEDIUM }
                        
                        repository.insertTask(Task(
                            title = title,
                            description = description,
                            dueDateMillis = dueDateMillis,
                            tags = tags,
                            priority = priority
                        ))
                        
                        val functionResponseContent = Content(
                            parts = listOf(Part(
                                functionResponse = buildJsonObject {
                                    put("name", "createTask")
                                    putJsonObject("response") {
                                        put("status", "success")
                                        put("message", "Task '$title' created successfully.")
                                    }
                                }
                            ))
                        )
                        conversationHistory.add(functionResponseContent)
                    } else if (functionName == "deleteTask") {
                        val id = args?.get("id")?.jsonPrimitive?.content?.toIntOrNull()
                        if (id != null) {
                            val task = repository.getTaskById(id)
                            if (task != null) {
                                repository.deleteTask(task)
                                conversationHistory.add(Content(parts = listOf(Part(functionResponse = buildJsonObject {
                                    put("name", "deleteTask")
                                    putJsonObject("response") { put("status", "success") }
                                }))))
                            } else {
                                conversationHistory.add(Content(parts = listOf(Part(functionResponse = buildJsonObject {
                                    put("name", "deleteTask")
                                    putJsonObject("response") { put("status", "error: not found") }
                                }))))
                            }
                        }
                    } else if (functionName == "getTasks") {
                        val tasks = repository.allTasks.first()
                        val tasksJson = tasks.joinToString(", ") { "ID:${it.id} Title:'${it.title}'" }
                        conversationHistory.add(Content(parts = listOf(Part(functionResponse = buildJsonObject {
                            put("name", "getTasks")
                            putJsonObject("response") { put("tasks", tasksJson) }
                        }))))
                    }
                    
                    if (functionName != null) {
                        val followUpRequest = GenerateContentRequest(
                            contents = conversationHistory,
                            tools = toolsList,
                            systemInstruction = systemInstruction
                        )
                        val followUpResponse = RetrofitClient.service.generateContent(apiKey, followUpRequest)
                        val finalCandidate = followUpResponse.candidates.firstOrNull()?.content
                        if (finalCandidate != null) {
                            conversationHistory.add(finalCandidate)
                            return@withContext finalCandidate.parts.firstOrNull()?.text ?: "Action completed."
                        } else {
                            return@withContext "Action completed."
                        }
                    } else {
                        return@withContext "Action failed."
                    }
                } else {
                    return@withContext part?.text ?: "No response."
                }
            } else {
                return@withContext "No response."
            }
        } catch (e: Exception) {
            e.printStackTrace()
            // Remove the last message from history so user can retry
            if (conversationHistory.isNotEmpty()) {
                conversationHistory.removeLast()
            }
            return@withContext "Error: ${e.message}"
        }
    }
}
