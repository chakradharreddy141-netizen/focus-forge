package com.focusforge.domain.engine

import com.focusforge.domain.model.ChallengeDifficulty
import com.focusforge.domain.model.MathOperation
import kotlin.random.Random

data class MathProblem(
    val prompt: String,
    val answer: Int
)

/**
 * Generates customized arithmetic friction challenges.
 * Every operation guarantees a clean, non-negative integer answer.
 */
object ChallengeProblemGenerator {

    fun generate(
        operation: MathOperation,
        difficulty: ChallengeDifficulty,
        rng: Random = Random.Default
    ): MathProblem {
        val actualOp = if (operation == MathOperation.MIXED) {
            listOf(MathOperation.ADDITION, MathOperation.SUBTRACTION, MathOperation.MULTIPLICATION)
                .random(rng)
        } else {
            operation
        }

        return when (actualOp) {
            MathOperation.ADDITION -> when (difficulty) {
                ChallengeDifficulty.EASY -> {
                    val a = rng.nextInt(11, 35)
                    val b = rng.nextInt(9, 29)
                    MathProblem("$a + $b = ?", a + b)
                }
                ChallengeDifficulty.MEDIUM -> {
                    val a = rng.nextInt(14, 49)
                    val b = rng.nextInt(12, 39)
                    val c = rng.nextInt(5, 22)
                    MathProblem("$a + $b + $c = ?", a + b + c)
                }
                ChallengeDifficulty.HARD -> {
                    val a = rng.nextInt(45, 130)
                    val b = rng.nextInt(32, 95)
                    val c = rng.nextInt(18, 65)
                    MathProblem("$a + $b + $c = ?", a + b + c)
                }
            }

            MathOperation.SUBTRACTION -> when (difficulty) {
                ChallengeDifficulty.EASY -> {
                    val b = rng.nextInt(6, 24)
                    val ans = rng.nextInt(8, 35)
                    val a = b + ans
                    MathProblem("$a - $b = ?", ans)
                }
                ChallengeDifficulty.MEDIUM -> {
                    val b = rng.nextInt(18, 55)
                    val ans = rng.nextInt(15, 75)
                    val a = b + ans
                    MathProblem("$a - $b = ?", ans)
                }
                ChallengeDifficulty.HARD -> {
                    val a = rng.nextInt(120, 260)
                    val b = rng.nextInt(35, 85)
                    val c = rng.nextInt(12, 34)
                    val ans = a - b - c
                    MathProblem("$a - $b - $c = ?", ans)
                }
            }

            MathOperation.MULTIPLICATION -> when (difficulty) {
                ChallengeDifficulty.EASY -> {
                    val a = rng.nextInt(4, 10)
                    val b = rng.nextInt(5, 12)
                    MathProblem("$a x $b = ?", a * b)
                }
                ChallengeDifficulty.MEDIUM -> {
                    val a = rng.nextInt(11, 21)
                    val b = rng.nextInt(6, 13)
                    MathProblem("$a x $b = ?", a * b)
                }
                ChallengeDifficulty.HARD -> {
                    val a = rng.nextInt(14, 29)
                    val b = rng.nextInt(12, 24)
                    MathProblem("$a x $b = ?", a * b)
                }
            }

            MathOperation.MIXED -> {
                // Handled by actualOp selection above, unless difficulty is HARD where we combine * and +
                generate(MathOperation.MULTIPLICATION, difficulty, rng)
            }
        }.let { problem ->
            // For MIXED + HARD, optionally create a 2-step expression like "(a x b) + c"
            if (operation == MathOperation.MIXED && difficulty == ChallengeDifficulty.HARD && rng.nextBoolean()) {
                val a = rng.nextInt(7, 15)
                val b = rng.nextInt(6, 13)
                val c = rng.nextInt(11, 39)
                MathProblem("($a x $b) + $c = ?", (a * b) + c)
            } else {
                problem
            }
        }
    }

    fun previewExample(operation: MathOperation, difficulty: ChallengeDifficulty): String {
        return generate(operation, difficulty, Random(42)).prompt
    }
}
