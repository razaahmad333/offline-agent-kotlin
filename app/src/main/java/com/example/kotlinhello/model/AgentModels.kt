package com.example.kotlinhello.model

import org.json.JSONObject

data class AgentCommand(
    val commandId: String,
    val type: String,
    val to: String,
    val message: String,
    val payload: JSONObject? = null
)

data class CommandLogEntry(
    val timestamp: String,
    val commandId: String,
    val type: String,
    val to: String,
    val status: String,
    val error: String? = null
)
