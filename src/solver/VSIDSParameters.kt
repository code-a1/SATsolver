package solver

data class VSIDSParameters(
    val decay: Int = 50,
    val counterLimit: Double = 1e100,
    val baseCounterIncrement: Double = 1.0,
    val multiplier: Double = 1.1,
)
