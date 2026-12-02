package com.in3d.ultimate.addon.core

/**
 * Starter contract. Connect execute/undo to the existing IN3D scene model.
 * Do not keep a second scene graph in this add-on.
 */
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

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
