package com.chesscraft.core.ai

import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.MoveGenerator
import com.chesscraft.core.chess.PieceType
import com.chesscraft.core.chess.Position
import com.chesscraft.core.chess.Square

data class SearchResult(
    val move: Move?,
    /** Score from the searching side's perspective, in centipawns (mate scores are huge). */
    val scoreCp: Int,
    val depth: Int,
    val nodes: Long,
) {
    val isMate: Boolean get() = kotlin.math.abs(scoreCp) > Searcher.MATE - Searcher.MAX_PLY
}

/**
 * Negamax with alpha-beta pruning, iterative deepening, quiescence search,
 * transposition tables, MVV-LVA + killer + history move ordering.
 * Fully local and offline; deterministic when constructed with a fixed seed.
 */
class Searcher(seed: Long = 0xA15EED) {

    companion object {
        const val MATE = 100_000
        const val MAX_PLY = 64
        private const val INF = MATE + 1
    }

    private val tt = TranspositionTable(18)
    private val killer1 = IntArray(MAX_PLY) { -1 }
    private val killer2 = IntArray(MAX_PLY) { -1 }
    private val historyHeuristic = IntArray(64 * 64)
    private val random = java.util.Random(seed)

    var nodes: Long = 0
        private set

    private var aborted = false
    private var deadlineNanos = 0L

    /** Iterative-deepening root search. Returns the best move found within limits. */
    fun search(position: Position, maxDepth: Int, timeLimitMs: Long): SearchResult {
        nodes = 0
        aborted = false
        deadlineNanos = System.nanoTime() + timeLimitMs * 1_000_000L
        killer1.fill(-1)
        killer2.fill(-1)
        historyHeuristic.fill(0)

        var bestMove: Move? = null
        var bestValue = 0
        var completedDepth = 0

        for (depth in 1..maxDepth) {
            var alpha = -INF
            val beta = INF
            val moves = legalMovesOrdered(position, ttBestMove(position), 0)
            var iterationBest: Move? = null
            var iterationValue = -INF
            for (move in moves) {
                val undo = position.make(move)
                val value = -negamax(position, depth - 1, 1, -beta, -alpha)
                position.unmake(undo)
                if (aborted) break
                if (value > iterationValue) iterationValue = value
                if (value > alpha) {
                    alpha = value
                    iterationBest = move
                }
            }
            if (aborted) break
            if (iterationBest != null) {
                bestMove = iterationBest
                bestValue = iterationValue
                completedDepth = depth
                // Store the root best move in the table for later probes.
                tt.store(position.zobrist, depth, scoreToTable(bestValue, 0), TT_EXACT, TranspositionTable.encodeMove(bestMove))
            }
            if (kotlin.math.abs(bestValue) > MATE - MAX_PLY) break // forced mate found
        }

        if (bestMove == null) {
            // Fallback: any legal move (should not happen, but never crash the game).
            bestMove = MoveGenerator.legalMoves(position).firstOrNull()
        }
        return SearchResult(bestMove, bestValue, completedDepth, nodes)
    }

    // ------------------------------------------------------------------ core

    private fun negamax(position: Position, depth: Int, ply: Int, alphaIn: Int, betaIn: Int): Int {
        if (aborted) return 0
        nodes++
        if ((nodes and 1023L) == 0L && System.nanoTime() > deadlineNanos) {
            aborted = true
            return 0
        }
        var alpha = alphaIn
        val beta = betaIn

        val sideToMove = position.sideToMove
        val inCheck = position.isInCheck(sideToMove)

        // Transposition table probe
        var ttMoveEncoded = -1
        val entry = tt.probe(position.zobrist)
        if (entry != null) {
            ttMoveEncoded = entry.bestMove
            if (entry.depth >= depth) {
                var v = entry.value
                if (v > MATE - MAX_PLY) v -= ply
                else if (v < -(MATE - MAX_PLY)) v += ply
                when (entry.flag) {
                    TT_EXACT -> return v
                    TT_ALPHA -> if (v <= alpha) return v
                    TT_BETA -> if (v >= beta) return v
                }
            }
        }

        if (depth <= 0) {
            return quiescence(position, ply, alpha, beta)
        }
        if (ply >= MAX_PLY) {
            return evaluateForSide(position)
        }

        val moves = legalMovesOrdered(position, ttMoveEncoded, ply)
        if (moves.isEmpty()) {
            return if (inCheck) -MATE + ply else 0 // checkmate or stalemate
        }

        var bestValue = -INF
        var bestMoveEncoded = -1
        var flag = TT_ALPHA
        for (move in moves) {
            val undo = position.make(move)
            val value = -negamax(position, depth - 1, ply + 1, -beta, -alpha)
            position.unmake(undo)
            if (aborted) return 0
            if (value > bestValue) {
                bestValue = value
                bestMoveEncoded = TranspositionTable.encodeMove(move)
            }
            if (value > alpha) {
                alpha = value
                flag = TT_EXACT
            }
            if (alpha >= beta) {
                // Beta cutoff: update killers and history for quiet moves.
                val info = position.describeMove(move)
                if (info?.isCapture == false) {
                    val encoded = TranspositionTable.encodeMove(move)
                    if (killer1[ply % MAX_PLY] != encoded) {
                        killer2[ply % MAX_PLY] = killer1[ply % MAX_PLY]
                        killer1[ply % MAX_PLY] = encoded
                    }
                    val idx = move.from.index * 64 + move.to.index
                    historyHeuristic[idx] = (historyHeuristic[idx] + depth * depth).coerceAtMost(60_000)
                }
                flag = TT_BETA
                break
            }
        }

        val ver = scoreToTable(bestValue, ply)
        tt.store(position.zobrist, depth, ver, flag, bestMoveEncoded)
        return bestValue
    }

    private fun quiescence(position: Position, ply: Int, alphaIn: Int, betaIn: Int): Int {
        if (aborted) return 0
        nodes++
        if ((nodes and 1023L) == 0L && System.nanoTime() > deadlineNanos) {
            aborted = true
            return 0
        }
        var alpha = alphaIn
        val beta = betaIn

        val standPat = evaluateForSide(position)
        if (standPat >= beta) return beta
        if (standPat > alpha) alpha = standPat
        if (ply >= MAX_PLY - 1) return alpha

        val captures = legalCapturesOrdered(position)
        for (move in captures) {
            val info = position.describeMove(move)!!
            // Delta pruning: even winning this capture cannot raise alpha.
            val gain = (info.captured?.materialValue() ?: 0) +
                (if (move.promotion != null) 900 else 0)
            if (standPat + 200 + gain < alpha) continue

            val undo = position.make(move)
            val value = -quiescence(position, ply + 1, -beta, -alpha)
            position.unmake(undo)
            if (aborted) return 0
            if (value >= beta) return beta
            if (value > alpha) alpha = value
        }
        return alpha
    }

    // ------------------------------------------------------------------ helpers

    private fun evaluateForSide(position: Position): Int {
        val v = Evaluator.evaluate(position)
        return if (position.sideToMove == Color.WHITE) v else -v
    }

    private fun scoreToTable(value: Int, ply: Int): Int =
        if (value > MATE - MAX_PLY) value + ply
        else if (value < -(MATE - MAX_PLY)) value - ply
        else value

    private fun ttBestMove(position: Position): Int = tt.probe(position.zobrist)?.bestMove ?: -1

    private fun MVV_LVA(victim: Int, attacker: Int): Int = victim * 10 - attacker

    private fun legalMovesOrdered(position: Position, ttMoveEncoded: Int, ply: Int): List<Move> {
        val moves = MoveGenerator.legalMoves(position)
        val scored = moves.map { move ->
            var score = 0
            if (ttMoveEncoded != -1 && TranspositionTable.encodeMove(move) == ttMoveEncoded) {
                score = 10_000_000
            } else {
                val info = position.describeMove(move)
                val victim = info?.captured?.materialValue() ?: 0
                if (victim > 0) {
                    score = 100_000 + MVV_LVA(victim, info!!.moved.materialValue())
                }
                if (move.promotion != null) {
                    score += 90_000 + (when (move.promotion) {
                        PieceType.QUEEN -> 900
                        PieceType.ROOK -> 500
                        PieceType.BISHOP -> 330
                        PieceType.KNIGHT -> 320
                        else -> 0
                    })
                }
                val encoded = TranspositionTable.encodeMove(move)
                if (encoded == killer1[ply % MAX_PLY]) score += 80_000
                else if (encoded == killer2[ply % MAX_PLY]) score += 70_000
                score += historyHeuristic[move.from.index * 64 + move.to.index]
            }
            move to score
        }
        return scored.sortedByDescending { it.second }.map { it.first }
    }

    private fun legalCapturesOrdered(position: Position): List<Move> {
        val side = position.sideToMove
        val captures = ArrayList<Move>(32)
        for (move in MoveGenerator.pseudoLegalMoves(position)) {
            val info = position.describeMove(move)!!
            val isCapture = info.isCapture || move.promotion != null
            if (!isCapture) continue
            val undo = position.make(move)
            val safe = !position.isInCheck(side)
            position.unmake(undo)
            if (safe) captures.add(move)
        }
        val scored = captures.map { move ->
            val info = position.describeMove(move)!!
            val victim = info.captured?.materialValue() ?: 0
            move to (victim * 10 - info.moved.materialValue() + (if (move.promotion != null) 9000 else 0))
        }
        return scored.sortedByDescending { it.second }.map { it.first }
    }
}
