package com.example.kotlinhello.data

import com.example.kotlinhello.model.CommandLogEntry

class CommandLogStore {
    private val logs = ArrayDeque<CommandLogEntry>()

    fun add(entry: CommandLogEntry) {
        logs.addFirst(entry)
        while (logs.size > 50) {
            logs.removeLast()
        }
    }

    fun all(): List<CommandLogEntry> = logs.toList()
}
