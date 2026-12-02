package com.example.addon.core

interface EditorCommand {
    val label: String
    fun execute()
    fun undo()
}

class CommandHistory(private val limit: Int = 100) {
    private val undoStack = ArrayDeque<EditorCommand>()
    private val redoStack = ArrayDeque<EditorCommand>()

    fun execute(command: EditorCommand) {
        command.execute()
        undoStack.addLast(command)
        while (undoStack.size > limit) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo(): Boolean {
        val command = undoStack.removeLastOrNull() ?: return false
        command.undo()
        redoStack.addLast(command)
        return true
    }

    fun redo(): Boolean {
        val command = redoStack.removeLastOrNull() ?: return false
        command.execute()
        undoStack.addLast(command)
        return true
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()

    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun discardLastUndo(): Boolean = undoStack.removeLastOrNull() != null

    fun trim(maxUndo: Int, maxRedo: Int) {
        while (undoStack.size > maxUndo.coerceAtLeast(0)) undoStack.removeFirst()
        while (redoStack.size > maxRedo.coerceAtLeast(0)) redoStack.removeFirst()
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
