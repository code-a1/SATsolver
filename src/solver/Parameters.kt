package solver

data class Parameters(
    val decay: Int = 50,
    val counterLimit: Double = 1e100,
    val baseCounterIncrement: Double = 1.0,
    val multiplier: Double = 1.1,
    val conflictsForRestart : Int = 50,
)
