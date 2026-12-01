class CDCLSolver {

    sealed interface ConflictStatus {
        data object NoConflict : ConflictStatus

        data class Conflict(val conflictClause: Clause): ConflictStatus
    }

    enum class SatisfiabilityState {
        Satisfiable,
        Unsatisfiable,
        Undefined
    }

    /**
     * Performs unit propagation on the current formula.
     * It adds literals to the trail and checks for conflicts.
     * @return A ConflictStatus indicating whether a conflict was found or not.
     */
    private fun unitPropagation(): ConflictStatus {
        return TODO("Provide the return value")
    }

    /**
     * Analyzes the conflict and learns a new clause (lemma) to avoid the same conflict in the future.
     * @param conflictClause The clause that caused the conflict.
     * @return The new learned clause (lemma).
     */
    private fun conflictAnalysis(conflictClause: Clause): Clause {
        return TODO("Provide the return value")
    }

    /**
     * Backjumps (non-chronologically) to the decision level where the learned clause (lemma) is unit.
     * @param lemma The learned clause that caused the backjump.
     */
    private fun backjump(lemma: Clause) {
        _decisionLevel = TODO("Provide the value for the new decision level")
    }

    /**
     * Picks a new branching literal to assign a value to and increments the decision level.
     * This is done when there are no more unit clauses to propagate and no conflicts have been found.
     */
    private fun pickNewBranchingLiteral() {
        _decisionLevel++
        TODO("Not yet implemented")
    }

    /**
     * The list of variables in the formula.
     * The index of the variable in the list corresponds to its identifier.
     */
    private val vars: MutableList<Variable> = mutableListOf()

    /**
     * The trail is a list of clauses that have been assigned values during the solving process.
     * It is used to keep track of the assignment for backtracking.
     */
    private val trail: MutableList<Clause> = mutableListOf()

    private var _decisionLevel: Int = 0

    /**
     * The current decision level. It starts at 0 and is incremented each time a new decision is made.
     * When backjumping, it is decremented to the level of the learned clause.
     */
    val currentDecisionLevel: Int
        get() = _decisionLevel

    fun solve(): SatisfiabilityState {
        while (true) {
            val p = unitPropagation() // propagation of unit clauses
            if (p is ConflictStatus.Conflict) {
                // Conflict
                if (currentDecisionLevel == 0) {
                    return SatisfiabilityState.Unsatisfiable
                }
                val lemma = conflictAnalysis(p.conflictClause) // analyze conflict and learn a new clause
                backjump(lemma) // undo assignments until new clause is unit
            } else {
                // No conflict
                if (vars.all { v -> v.value != Variable.Value.Undefined }) {
                    return SatisfiabilityState.Satisfiable
                }
                pickNewBranchingLiteral()
            }
        }
    }
}