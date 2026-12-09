package com.chesscraft.core.anim

import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.Piece
import com.chesscraft.core.chess.PieceType

/** Canonical atlas-region names for every sprite the animation engine references. */
object PieceSprites {

    fun piece(piece: Piece): String =
        "piece_${piece.color.name.lowercase()}_${piece.type.name.lowercase()}"

    /**
     * Atlas region name for one half of a split piece sprite ("_left" / "_right").
     * Accepts "left", "right" or the legacy "_left"/"_right" forms and normalizes to a
     * single underscore — a double separator produces a name that is missing from the
     * atlas and took the GL thread down on the first frame (the critical pawn-capture
     * crash). Keep this exact and covered by qa/check_assets.py + PawnCaptureTest.
     */
    fun pieceHalf(piece: Piece, half: String): String =
        "${piece(piece)}_${half.trimStart('_')}" // piece_<color>_<type>_left / _right

    fun pieceByType(type: PieceType, color: Color): String =
        "piece_${color.name.lowercase()}_${type.name.lowercase()}"

    fun arrow(color: Color): String = "projectile_arrow_${color.name.lowercase()}"

    fun elytra(color: Color): String = "item_elytra_${color.name.lowercase()}"

    fun punchArm(color: Color): String = "weapon_punch_arm_${color.name.lowercase()}"

    const val SPEAR = "weapon_netherite_spear"
    const val SWORD = "weapon_netherite_sword"
    const val MACE = "weapon_mace"
    const val BOW = "weapon_bow_drawn"
    const val ENDER_PEARL = "item_ender_pearl"
    const val WIND_CHARGE = "item_wind_charge"
    const val FIREWORK_ROCKET = "item_firework_rocket"
    const val PIECE_SHADOW = "piece_shadow"
}
