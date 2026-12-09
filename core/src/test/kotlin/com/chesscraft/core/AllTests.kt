package com.chesscraft.core

fun main() {
    PerftTest.run()
    RulesTest.run()
    AiTest.run()
    AnimationTest.run()
    ResignationTest.run()
    SoakTest.run()
    PawnCaptureTest.run()
    PipelineStressTest.run()
    System.exit(Test.summary())
}
