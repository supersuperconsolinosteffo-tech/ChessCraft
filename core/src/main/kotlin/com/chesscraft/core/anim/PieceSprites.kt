package com.chesscraft.core.anim

import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.Piece
import com.chesscraft.core.chess.PieceType

/** Canonical atlas-region names for every sprite the animation engine references. */
object PieceSprites {

    fun piece(piece: Piece): String =
        "piece_${piece.color.name.lowercase()}_${piece.type.name.lowercase()}"

    fun pieceHalf(piece: Piece, half: String): String =
        "${piece(piece)}_$half" // "_left" / "_right"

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
