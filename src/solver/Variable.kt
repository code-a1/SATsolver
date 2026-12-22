package solver

/**
 * Represents a variable.
 *
 * @property value The current value of the variable (True, False, or Undefined).
 * @property reason The clause that caused the variable to be assigned a value (if any).
 * @property decisionLevel The decision level at which the variable was assigned a value.
 */
data class Variable(var value: Value, var reason: Clause?, var decisionLevel: Int){
    enum class Value {
        True,
        False,
        Undefined;

        operator fun not() = when (this) {
            True -> False
            False -> True
            Undefined -> Undefined
        }
    }
}
