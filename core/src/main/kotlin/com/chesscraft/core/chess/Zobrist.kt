package com.chesscraft.core.chess

import kotlin.random.Random

/**
 * Zobrist hashing for positions. Keys are generated from a fixed seed so hashes are
 * stable across runs and platforms, which is required for deterministic repetition
 * detection and transposition tables.
 */
object Zobrist {
    private val random = Random(0xC0FFEE_5EED_5EEDL)

    // [square][pieceIndex] where pieceIndex = color.ordinal * 6 + type.ordinal
    private val pieceKeys: Array<LongArray> = Array(64) { LongArray(12) { random.nextLong() } }
    private val castlingKeys: LongArray = LongArray(16) { random.nextLong() }
    private val enPassantKeys: LongArray = LongArray(8) { random.nextLong() }
    private val sideToMoveKey: Long = random.nextLong()

    private fun pieceIndex(piece: Piece): Int = piece.color.ordinal * 6 + piece.type.ordinal

    fun pieceKey(square: Square, piece: Piece): Long = pieceKeys[square.index][pieceIndex(piece)]

    fun castlingKey(rights: Int): Long = castlingKeys[rights and 0xF]

    fun enPassantKey(file: Int): Long = enPassantKeys[file]

    fun sideKey(): Long = sideToMoveKey

    /** Compute the hash of an entire position from scratch. */
    fun recompute(position: Position): Long {
        var key = 0L
        for (i in 0 until 64) {
            val piece = position.board[i] ?: continue
            key = key xor pieceKeys[i][pieceIndex(piece)]
        }
        key = key xor castlingKeys[position.castling and 0xF]
        position.enPassant?.let { key = key xor enPassantKeys[it.file] }
        if (position.sideToMove == Color.BLACK) key = key xor sideToMoveKey
        return key
    }
}
