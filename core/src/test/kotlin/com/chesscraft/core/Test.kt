package com.chesscraft.core

import java.util.concurrent.atomic.AtomicInteger

/** Minimal dependency-free test framework (the offline build cannot fetch JUnit). */
object Test {
    private val passed = AtomicInteger()
    private val failed = AtomicInteger()
    private val failureMessages = ArrayList<String>()

    fun check(condition: Boolean, name: String) {
        if (condition) {
            passed.incrementAndGet()
        } else {
            failed.incrementAndGet()
            failureMessages.add(name)
            println("  FAIL: $name")
        }
    }

    fun <T> eq(expected: T, actual: T, name: String) {
        if (expected == actual) {
            passed.incrementAndGet()
        } else {
            failed.incrementAndGet()
            failureMessages.add("$name (expected=$expected, actual=$actual)")
            println("  FAIL: $name (expected=$expected, actual=$actual)")
        }
    }

    fun suite(name: String, block: () -> Unit) {
        val before = failed.get()
        println("== $name ==")
        try {
            block()
        } catch (e: Throwable) {
            failed.incrementAndGet()
            failureMessages.add("$name threw ${e::class.simpleName}: ${e.message}")
            println("  ERROR: $name threw ${e::class.simpleName}: ${e.message}")
            e.printStackTrace()
        }
        if (failed.get() == before) println("  OK")
    }

    fun summary(): Int {
        println()
        println("==============================================")
        println("Tests passed: ${passed.get()}   failed: ${failed.get()}")
        if (failureMessages.isNotEmpty()) {
            println("Failures:")
            for (f in failureMessages) println("  - $f")
        }
        println("==============================================")
        return if (failed.get() == 0) 0 else 1
    }
}
