package com.example.viewmodel

import com.example.addon.core.CommandHistory
import com.example.addon.core.EditorCommand
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D

data class SceneSnapshotPayload(
  val objects: List<SceneObject>,
  val selectedObjectId: String?,
  val selectedObjectIds: Set<String>,
  val timelineJson: String? = null,
  val motionPathsJson: String? = null,
  val behaviorsJson: String? = null,
  val compositorJson: String? = null,
  val videoEditorJson: String? = null
) {
  fun deepCopy(): SceneSnapshotPayload = SceneSnapshotPayload(
    objects = objects.map { obj ->
      obj.copy(
        transform = obj.transform.clone(),
        mesh = obj.mesh?.clone(),
        material = obj.material.clone(),
        light = obj.light?.copy(),
        modifiers = obj.modifiers.toMutableList(),
        shapeKeys = obj.shapeKeys.map { it.clone() }.toMutableList()
      )
    },
    selectedObjectId = selectedObjectId,
    selectedObjectIds = selectedObjectIds.toSet(),
    timelineJson = timelineJson,
    motionPathsJson = motionPathsJson,
    behaviorsJson = behaviorsJson,
    compositorJson = compositorJson,
    videoEditorJson = videoEditorJson
  )
}

class SceneSnapshotCommand(
  override val label: String,
  private val before: SceneSnapshotPayload,
  private var after: SceneSnapshotPayload?,
  private val captureCurrent: () -> SceneSnapshotPayload,
  private val applyPayload: (SceneSnapshotPayload) -> Unit
) : EditorCommand {

  fun finalizeAfter() {
    after = captureCurrent().deepCopy()
  }

  override fun execute() {
    val target = after ?: return
    applyPayload(target.deepCopy())
  }

  override fun undo() {
    if (after == null) {
      after = captureCurrent().deepCopy()
    }
    applyPayload(before.deepCopy())
  }
}

class TransformCommand(
  override val label: String,
  private val objectId: String,
  private val before: Transform3D,
  private val after: Transform3D,
  private val applyTransform: (String, Transform3D) -> Unit
) : EditorCommand {
  override fun execute() {
    applyTransform(objectId, after.clone())
  }

  override fun undo() {
    applyTransform(objectId, before.clone())
  }
}

class MaterialCommand(
  override val label: String,
  private val objectId: String,
  private val before: PbrMaterial,
  private val after: PbrMaterial,
  private val applyMaterial: (String, PbrMaterial) -> Unit
) : EditorCommand {
  override fun execute() {
    applyMaterial(objectId, after.clone())
  }

  override fun undo() {
    applyMaterial(objectId, before.clone())
  }
}

data class CheckpointEntry(
  val id: String,
  val name: String,
  val timestampMs: Long,
  val objectCount: Int,
  val snapshot: SceneSnapshotPayload
)

/**
 * Coordinates granular EditorCommand undo/redo stacks (wrapping CommandHistory),
 * labeled history inspection, and named scene checkpoints.
 */
class SceneHistoryManager(private val maxDepth: Int = 32) {
  val commandHistory = CommandHistory(limit = maxDepth)
  private val undoLabels = ArrayDeque<String>()
  private val redoLabels = ArrayDeque<String>()
  private val checkpointsList = mutableListOf<CheckpointEntry>()
  private var lastSnapshotCommand: SceneSnapshotCommand? = null

  val canUndo: Boolean get() = undoLabels.isNotEmpty()
  val canRedo: Boolean get() = redoLabels.isNotEmpty()
  val undoHistoryLabels: List<String> get() = undoLabels.toList().asReversed()
  val redoHistoryLabels: List<String> get() = redoLabels.toList().asReversed()
  val checkpoints: List<CheckpointEntry> get() = checkpointsList.toList().asReversed()

  private fun finalizePendingSnapshot() {
    lastSnapshotCommand?.finalizeAfter()
    lastSnapshotCommand = null
  }

  fun recordExecutedCommand(command: EditorCommand) {
    finalizePendingSnapshot()
    commandHistory.execute(command)
    undoLabels.addLast(command.label)
    while (undoLabels.size > maxDepth) undoLabels.removeFirst()
    redoLabels.clear()
  }

  fun pushAlreadyAppliedCommand(command: EditorCommand) {
    finalizePendingSnapshot()
    if (command is SceneSnapshotCommand) {
      lastSnapshotCommand = command
    }
    val noOpFirstExecute = object : EditorCommand {
      override val label: String = command.label
      private var firstRun = true
      override fun execute() {
        if (firstRun) {
          firstRun = false
        } else {
          command.execute()
        }
      }
      override fun undo() = command.undo()
    }
    commandHistory.execute(noOpFirstExecute)
    undoLabels.addLast(command.label)
    while (undoLabels.size > maxDepth) undoLabels.removeFirst()
    redoLabels.clear()
  }

  fun discardLastUndo(): Boolean {
    lastSnapshotCommand = null
    if (!commandHistory.discardLastUndo()) return false
    undoLabels.removeLastOrNull()
    return true
  }

  fun undo(): String? {
    finalizePendingSnapshot()
    if (!commandHistory.undo()) return null
    val lbl = undoLabels.removeLastOrNull() ?: "Edit"
    redoLabels.addLast(lbl)
    return lbl
  }

  fun redo(): String? {
    finalizePendingSnapshot()
    if (!commandHistory.redo()) return null
    val lbl = redoLabels.removeLastOrNull() ?: "Edit"
    undoLabels.addLast(lbl)
    return lbl
  }

  fun addCheckpoint(name: String, snapshot: SceneSnapshotPayload): CheckpointEntry {
    val entry = CheckpointEntry(
      id = "cp_${System.currentTimeMillis()}_${checkpointsList.size}",
      name = name.trim().ifBlank { "Checkpoint ${checkpointsList.size + 1}" },
      timestampMs = System.currentTimeMillis(),
      objectCount = snapshot.objects.size,
      snapshot = snapshot.deepCopy()
    )
    checkpointsList.add(entry)
    if (checkpointsList.size > 20) checkpointsList.removeAt(0)
    return entry
  }

  fun findCheckpoint(id: String): CheckpointEntry? = checkpointsList.firstOrNull { it.id == id }

  fun deleteCheckpoint(id: String): Boolean = checkpointsList.removeAll { it.id == id }

  fun trim(maxUndo: Int = 5, maxRedo: Int = 3) {
    commandHistory.trim(maxUndo, maxRedo)
    while (undoLabels.size > maxUndo.coerceAtLeast(0)) undoLabels.removeFirst()
    while (redoLabels.size > maxRedo.coerceAtLeast(0)) redoLabels.removeFirst()
  }

  fun clear() {
    lastSnapshotCommand = null
    commandHistory.clear()
    undoLabels.clear()
    redoLabels.clear()
  }
}
