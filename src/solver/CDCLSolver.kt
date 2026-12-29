package solver

import kotlin.collections.getOrPut

class CDCLSolver (
    private val inputClauses: MutableList<Clause>,
    val params: Parameters = Parameters()
){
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
internal fun unitPropagation(): ConflictStatus {
    while (trailQueueHead < trail.size) {
        val literal = trail[trailQueueHead++]
        val falseLit = literal.negate()

        val old = watchedLiterals[falseLit] ?: continue
        val clausesToKeep = mutableListOf<Clause>()

        old.forEachIndexed { index, clause ->
            clausesToKeep.add(clause)
            clause.list.also {
                if (it.first() == falseLit) it.swap(0, it.lastIndex)
                if (getVariableValue(clause.list.first()) == Variable.Value.True) return@forEachIndexed
            }.dropLast(1).drop(1).indexOfFirst {
                getVariableValue(it) != Variable.Value.False
            }.takeIf { it >= 0 }?.let {
                watchedLiterals.getOrPut(clause.list[it + 1]) { mutableListOf() }.add(clause)
                clause.list.swap(it + 1, clause.list.lastIndex)
                clausesToKeep.removeLast()
            } ?: run {
                if (getVariableValue(clause.list.first()) == Variable.Value.False) {
                    for (r in index + 1..<old.size) clausesToKeep.add(old[r])
                    watchedLiterals[falseLit] = clausesToKeep
                    return@unitPropagation ConflictStatus.Conflict(clause)
                }
                trailEnqueue(clause.list.first(), reason = clause)
            }
        }
        watchedLiterals[falseLit] = clausesToKeep
    }
    return ConflictStatus.NoConflict
}

    /**
     * Resolves two clauses by eliminating a pivot literal and combining the remaining literals.
     * @param cl1 The first clause.
     * @param cl2 The second clause.
     * @param pivot The literal that is present in both clauses (one as positive and the other as negative).
     * @return A new clause that is the result of the resolution, or null if no resolution is possible.
     */
    private fun resolution(cl1: Clause, cl2: Clause, pivot: Literal): Clause {
        val negPivot = pivot.negate()
        val result = LinkedHashSet<Literal>(cl1.list.size + cl2.list.size)
        cl1.list.filterTo(result) { it != pivot }
        cl2.list.filterTo(result) { it != negPivot }
        return Clause(result.toMutableList())
    }

    /**
     * Analyzes the conflict and learns a new clause (lemma) to avoid the same conflict in the future.
     * @param conflictClause The clause that caused the conflict.
     * @return The new learned clause (lemma).
     */
    internal fun conflictAnalysis(conflictClause: Clause): Clause {
        fun finalizeLemma(lemma: Clause, uipIndex: Int): Clause {
            if (lemma.list.size > 1) {
                return Clause(lemma.list.toMutableList().also{
                    it.swap(0, uipIndex)
                    it.swap((1..< it.size).maxBy {
                            item -> vars[it[item].toVariable()].decisionLevel
                        },
                        lemma.list.lastIndex
                    )
                })
            } else return lemma
        }

        var lemma = conflictClause

        while (true){
            val reasons = lemma.list.indices.filter {
                vars[lemma.list[it].toVariable()].decisionLevel == currentDecisionLevel
            }.also {
                if (it.size == 1) return@conflictAnalysis finalizeLemma(lemma, it.first())
            }.mapNotNull { index ->
                val lit = lemma.list[index]
                vars[lit.toVariable()].reason?.let { reason -> lit to reason }
            }

            if (reasons.isEmpty()) throw Exception("ERROR") else reasons.maxBy { (lit, _) ->
                trail.indexOfLast { it.toVariable() == lit.toVariable() } }.let { pair ->
                lemma = resolution(
                    lemma,
                    pair.second,
                    pair.first
                )
            }
        }
    }

    /**
     * Backjumps (non-chronologically) to the decision level where the learned clause (lemma) is unit.
     * @param lemma The learned clause that caused the backjump.
     */
    internal fun backjump(lemma: Clause) {
        _decisionLevel = lemma.list
            .map { vars[it.toVariable()].decisionLevel }
            .sortedDescending()
            .getOrElse(1) { 0 }

        clearTrailTo(currentDecisionLevel)
    }

    internal fun clearTrailTo(level: Int){
        while (trail.isNotEmpty() && vars[trail.last().toVariable()].decisionLevel > level) {
            val lit = trail.removeLast()
            val v = lit.toVariable()
            setVariableValue(makePos(v.toUInt()), Variable.Value.Undefined)
            vars[v].reason = null
            vars[v].decisionLevel = -1
        }

        trailQueueHead = trail.size
    }

    /**
     * Picks a new branching literal to assign a value to and increments the decision level.
     * This is done when there are no more unit clauses to propagate and no conflicts have been found.
     */
    private fun pickNewBranchingLiteral() {
        _decisionLevel++
        val variableIndex = VSIDSVariableCounters.indices
            .filter { vars[it].value == Variable.Value.Undefined }
            .maxBy { VSIDSVariableCounters[it] }
        trailEnqueue(makeNeg(variableIndex.toUInt()))
    }

    internal val VSIDSVariableCounters: MutableList<Double> = mutableListOf()

    internal var VSIDSCounterIncrement: Double = 1.0

    internal var VSIDSConflictCount: Int = 0

    /**
     * The list of variables in the formula.
     * The index of the variable in the list corresponds to its identifier.
     */
    internal val vars: MutableList<Variable> = mutableListOf()

    /**
     * Sets the value of a variable based on the given literal.
     * @param literal The literal representing the variable to be set.
     * @param value The value to assign to the variable.
     */
    private fun setVariableValue(literal: Literal, value: Variable.Value) {
        if (literal.takeLowestOneBit() == 1u) {
            vars[literal.toVariable()].value = !value
        } else {
            vars[literal.toVariable()].value = value
        }
    }

    /**
     * Gets the value of a variable based on the given literal.
     * @param literal The literal representing the variable to be retrieved.
     * @return The value of the variable (True, False, or Undefined).
     */
    fun getVariableValue(literal: Literal): Variable.Value {
        if (vars[literal.toVariable()].value == Variable.Value.Undefined) {
            return Variable.Value.Undefined
        }
        return if (literal.takeLowestOneBit() == 1u) {
            !vars[literal.toVariable()].value
        } else {
            vars[literal.toVariable()].value
        }
    }

    /**
     * The trail is a list of clauses that have been assigned values during the solving process.
     * It is used to keep track of the assignment for backtracking.
     */
    internal val trail: MutableList<Literal> = mutableListOf()

    /**
     * Enqueues a literal to the trail with an optional reason clause.
     * It doesn't propagate or check for conflicts; it simply adds the literal to the trail and sets its value.
     * @param literal The literal to be enqueued.
     * @param reason The clause that caused the assignment (if any).
     */
    internal fun trailEnqueue(literal: Literal, reason: Clause? = null) {
        setVariableValue(literal, Variable.Value.True)
        val variable = vars[literal.toVariable()]
        variable.reason = reason
        variable.decisionLevel = currentDecisionLevel
        trail.add(literal)
    }

    /**
     * The head of the queue for unit propagation. It points to the next clause in the trail to be processed.
     */
    private var trailQueueHead: Int = 0

    internal var _decisionLevel: Int = 0

    /**
     * The current decision level. It starts at 0 and is incremented each time a new decision is made.
     * When backjumping, it is decremented to the level of the learned clause.
     */
    val currentDecisionLevel: Int
        get() = _decisionLevel

    /**
     * The number of variables in the CNF formula
     */
    var variablesNumber = 0
        private set

    /**
     * A map that associates each literal with the list of clauses that are watching that literal.
     * This is used for efficient unit propagation and conflict analysis.
     */
    private val watchedLiterals = mutableMapOf<Literal, MutableList<Clause>>()

    /**
     * Adds a learned clause (lemma) to the list of clauses and updates the clausesMap.
     * @param lemma The learned clause to be added.
     */
    private fun addLearnedClause(lemma: Clause) {
        if (lemma.list.size == 1) return
        watchedLiterals.getOrPut(lemma.list.first()) { mutableListOf() }.add(lemma)
        watchedLiterals.getOrPut(lemma.list.last()) { mutableListOf() }.add(lemma)
    }

    private val lubySequence = LubySequence()

    private var conflictCount = 0

    var conflictsForRestart = params.conflictsForRestart

    fun solve(): SatisfiabilityState {

        if (inputClauses.isEmpty()) return SatisfiabilityState.Satisfiable
        if (inputClauses.any{ clause -> clause.list.isEmpty() }) return SatisfiabilityState.Unsatisfiable
        if (inputClauses.any{ clause -> clause.list.all{ literal -> getVariableValue(literal) == Variable.Value.False } }) return SatisfiabilityState.Unsatisfiable

        while (true) {
            val conflictStatus = unitPropagation() // propagation of unit clauses
            if (conflictStatus is ConflictStatus.Conflict) {
                // Conflict
                if (currentDecisionLevel == 0) {
                    return SatisfiabilityState.Unsatisfiable
                }

                val lemma = conflictAnalysis(conflictStatus.conflictClause) // analyze conflict and learn a new clause
                backjump(lemma) // undo assignments until new clause is unit
                addLearnedClause(lemma)

                val undefinedLiteral = lemma.list.first { getVariableValue(it) == Variable.Value.Undefined }
                trailEnqueue(undefinedLiteral, reason = if (lemma.list.size == 1) null else lemma)

                lemma.list.forEach {
                    val v = it.toVariable()
                    VSIDSVariableCounters[v] = VSIDSVariableCounters.getOrElse(v) { 0.0 } + VSIDSCounterIncrement
                }

                VSIDSConflictCount++

                if (VSIDSConflictCount >= params.decay){
                    VSIDSCounterIncrement *= params.multiplier

                    VSIDSConflictCount = 0
                    if (VSIDSCounterIncrement > params.counterLimit) {
                        VSIDSVariableCounters.forEachIndexed { index, i -> VSIDSVariableCounters[index] = i / params.counterLimit }
                        VSIDSCounterIncrement = params.baseCounterIncrement
                    }
                }

                conflictCount++

                if (conflictCount >= conflictsForRestart){
                    conflictCount = 0
                    conflictsForRestart = params.conflictsForRestart * lubySequence.increment()
                    _decisionLevel = 0
                    clearTrailTo(0)
                }

            } else {
                require(trailQueueHead == trail.size)
                // No conflict
                if (vars.all { v -> v.value != Variable.Value.Undefined }) {
                    return SatisfiabilityState.Satisfiable
                }
                pickNewBranchingLiteral()
            }
        }
    }

    init {
        variablesNumber = inputClauses.maxOf { clause -> clause.list.maxOf {literal -> literal.toVariable() } }
        vars.addAll(List(variablesNumber+1) {
            Variable(Variable.Value.Undefined, null, -1)
        })
        VSIDSVariableCounters.addAll(List(variablesNumber+1) { 0.0 })

        inputClauses.forEach { clause ->
            if (clause.list.any { getVariableValue(it) == Variable.Value.True }) return@forEach
            clause.list.forEach {
                VSIDSVariableCounters[it.toVariable()] = VSIDSVariableCounters.getOrElse(it.toVariable()) { 0.0 } + VSIDSCounterIncrement
            }
            if (clause.list.size > 1) {
                watchedLiterals.getOrPut(clause.list.first()) { mutableListOf() }.add(clause)
                watchedLiterals.getOrPut(clause.list.last()) { mutableListOf() }.add(clause)
            } else if (clause.list.size == 1) {
                trailEnqueue(clause.list.first(), reason = null)
            }
        }
    }
}