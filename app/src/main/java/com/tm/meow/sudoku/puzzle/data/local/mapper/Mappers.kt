package com.tm.meow.sudoku.puzzle.data.local.mapper

import com.tm.meow.sudoku.puzzle.data.local.codec.CellArrayCodec
import com.tm.meow.sudoku.puzzle.data.local.codec.ChargesCodec
import com.tm.meow.sudoku.puzzle.data.local.codec.CodecException
import com.tm.meow.sudoku.puzzle.data.local.codec.IndexSetCodec
import com.tm.meow.sudoku.puzzle.data.local.codec.MarksCodec
import com.tm.meow.sudoku.puzzle.data.local.codec.StableIds
import com.tm.meow.sudoku.puzzle.data.local.codec.UndoCodec
import com.tm.meow.sudoku.puzzle.data.local.entity.LevelProgressEntity
import com.tm.meow.sudoku.puzzle.data.local.entity.PuzzleCacheEntity
import com.tm.meow.sudoku.puzzle.data.local.entity.SavedGameEntity
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.domain.model.GameState
import com.tm.meow.sudoku.puzzle.domain.model.LevelProgress
import com.tm.meow.sudoku.puzzle.domain.model.Puzzle
import com.tm.meow.sudoku.puzzle.domain.model.SavedGame

fun LevelProgressEntity.toDomain(): LevelProgress =
    LevelProgress(levelIndex, bestScore, bestTimeMs, completedAt, mistakes, hintsUsed)

fun LevelProgress.toEntity(): LevelProgressEntity =
    LevelProgressEntity(levelIndex, bestScore, bestTimeMs, completedAt, mistakes, hintsUsed)

fun Puzzle.toEntity(): PuzzleCacheEntity = PuzzleCacheEntity(
    levelIndex = levelIndex,
    size = size,
    regions = CellArrayCodec.encode(regions),
    solution = CellArrayCodec.encode(solution),
    techniqueLevel = techniqueLevel,
    seed = seed,
    generatorVersion = generatorVersion,
)

/** @throws CodecException on a corrupt or inconsistent row. */
fun PuzzleCacheEntity.toDomain(): Puzzle {
    val regionIds = CellArrayCodec.decode(regions)
    val solutionCols = CellArrayCodec.decode(solution)
    try {
        return Puzzle(size, regionIds, solutionCols, seed, levelIndex, techniqueLevel, generatorVersion)
    } catch (e: IllegalArgumentException) {
        throw CodecException("puzzle_cache row inconsistent", e)
    }
}

fun SavedGame.toEntity(): SavedGameEntity = SavedGameEntity(
    levelIndex = levelIndex,
    marks = MarksCodec.encode(state.board),
    hearts = state.hearts,
    status = StableIds.statusCode(state.status),
    elapsedMs = elapsedMs,
    hintsUsed = state.hintsUsed,
    correctPlacements = state.correctPlacements,
    rewardedCells = IndexSetCodec.encode(state.rewardedCells),
    lockedCells = IndexSetCodec.encode(state.lockedCells),
    undo = UndoCodec.encode(state.undoStack),
    charges = ChargesCodec.encode(state.charges),
    updatedAt = savedAtMs,
    wrongX = if (wrongX.isEmpty()) ByteArray(0) else IndexSetCodec.encode(wrongX),
    comboBonus = state.comboBonus,
)

/** @throws CodecException on a corrupt row. */
fun SavedGameEntity.toDomain(): SavedGame = SavedGame(
    levelIndex = levelIndex,
    state = GameState(
        board = MarksCodec.decode(marks),
        hearts = hearts,
        status = StableIds.statusFromCode(status),
        undoStack = UndoCodec.decode(undo),
        rewardedCells = IndexSetCodec.decode(rewardedCells),
        lockedCells = IndexSetCodec.decode(lockedCells),
        correctPlacements = correctPlacements,
        hintsUsed = hintsUsed,
        charges = ChargesCodec.decode(charges),
        comboBonus = comboBonus.coerceAtLeast(0),
    ),
    elapsedMs = elapsedMs,
    savedAtMs = updatedAt,
    wrongX = decodeWrongX(wrongX),
)

/** Cosmetic marker: empty (old row) or corrupt blob yields an empty set; never fails the whole save. */
private fun decodeWrongX(bytes: ByteArray): Set<Int> {
    if (bytes.isEmpty()) return emptySet()
    return try {
        IndexSetCodec.decode(bytes)
    } catch (e: CodecException) {
        emptySet()
    }
}

fun Booster.storageKey(): String = StableIds.boosterKey(this)

fun boosterFromStorageKey(key: String): Booster? = StableIds.boosterFromKey(key)
