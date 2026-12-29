import solver.CDCLSolver
import solver.Clause
import solver.Literal
import solver.Variable
import solver.makeNeg
import solver.makePos
import solver.toVariable
import kotlin.test.*

class CDCLSolverTest {

    private val a = 0u
    private val b = 1u
    private val c = 2u
    private val d = 3u

    private fun pos(v: UInt) = makePos(v)
    private fun neg(v: UInt) = makeNeg(v)

    private fun clause(vararg lits: Literal) = Clause(lits.toMutableList())

    private fun solverOf(vararg clauses: Clause) =
        CDCLSolver(clauses.toMutableList())

    // ---------- unitPropagation ----------

    @Test
    fun `unitPropagation returns NoConflict and leaves trail untouched when no clause is involved`() {
        val solver = solverOf(clause(pos(b), pos(c)))
        solver.trailEnqueue(pos(a))

        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertEquals(listOf(pos(a)), solver.trail)
    }

    @Test
    fun `unitPropagation propagates the remaining literal of a unit clause`() {
        // (¬a ∨ b): with a = True, b should become True
        val reason = clause(neg(a), pos(b))
        val solver = solverOf(reason)
        solver.trailEnqueue(pos(a))

        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertEquals(Variable.Value.True, solver.getVariableValue(pos(b)))
        assertEquals(listOf(pos(a), pos(b)), solver.trail)
        assertEquals(0, solver.vars[pos(b).toVariable()].decisionLevel)
        assertSame(reason, solver.vars[pos(b).toVariable()].reason)
    }

    @Test
    fun `unitPropagation propagates a negative literal`() {
        // (¬a ∨ ¬b): with a = True, b should become False
        val reason = clause(neg(a), neg(b))
        val solver = solverOf(reason)
        solver.trailEnqueue(pos(a))

        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertEquals(Variable.Value.False, solver.getVariableValue(pos(b)))
        assertEquals(Variable.Value.True, solver.getVariableValue(neg(b)))
        assertEquals(listOf(pos(a), neg(b)), solver.trail)
        assertEquals(0, solver.vars[pos(b).toVariable()].decisionLevel)
        assertSame(reason, solver.vars[pos(b).toVariable()].reason)
        assertNull(solver.vars[pos(a).toVariable()].reason)
    }

    @Test
    fun `unitPropagation handles chained propagation`() {
        // a -> b -> c -> d
        val abClause = clause(neg(a), pos(b))
        val bcClause = clause(neg(b), pos(c))
        val cdClause = clause(neg(c), pos(d))
        val solver = solverOf(abClause, bcClause, cdClause)
        solver.trailEnqueue(pos(a))

        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertEquals(listOf(pos(a), pos(b), pos(c), pos(d)), solver.trail)

        // a is the starting assignment: no reason
        assertNull(solver.vars[pos(a).toVariable()].reason)

        // each propagated variable points to the clause that forced it
        assertSame(abClause, solver.vars[pos(b).toVariable()].reason)
        assertSame(bcClause, solver.vars[pos(c).toVariable()].reason)
        assertSame(cdClause, solver.vars[pos(d).toVariable()].reason)

        // all propagations happen at the same decision level
        for (lit in listOf(pos(a), pos(b), pos(c), pos(d))) {
            assertEquals(0, solver.vars[lit.toVariable()].decisionLevel)
        }
    }

    @Test
    fun `unitPropagation does not propagate when two literals are unassigned`() {
        // (¬a ∨ b ∨ c): with a = True, both b and c are still undefined
        val solver = solverOf(clause(neg(a), pos(b), pos(c)))
        solver.trailEnqueue(pos(a))

        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertEquals(Variable.Value.Undefined, solver.getVariableValue(pos(b)))
        assertEquals(Variable.Value.Undefined, solver.getVariableValue(pos(c)))
        assertEquals(listOf(pos(a)), solver.trail)
        assertNull(solver.vars[pos(b).toVariable()].reason)
        assertNull(solver.vars[pos(c).toVariable()].reason)
    }

    @Test
    fun `unitPropagation does not propagate when the clause is already satisfied`() {
        // (¬a ∨ b ∨ c) with c = True: the clause is satisfied, so b must stay undefined
        val solver = solverOf(clause(neg(a), pos(b), pos(c)))
        solver.trailEnqueue(pos(c))
        solver.trailEnqueue(pos(a))

        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertEquals(Variable.Value.Undefined, solver.getVariableValue(pos(b)))
        assertEquals(listOf(pos(c), pos(a)), solver.trail)
        assertNull(solver.vars[pos(b).toVariable()].reason)
    }

    @Test
    fun `unitPropagation propagates the only undefined literal when the others are false`() {
        // (¬a ∨ b ∨ c) with b = False and a = True: c is the only undefined literal, so c = True
        val reason = clause(neg(a), pos(b), pos(c))
        val solver = solverOf(reason)
        solver.trailEnqueue(neg(b))
        solver.trailEnqueue(pos(a))

        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertEquals(Variable.Value.True, solver.getVariableValue(pos(c)))
        assertEquals(listOf(neg(b), pos(a), pos(c)), solver.trail)
        assertSame(reason, solver.vars[pos(c).toVariable()].reason)
        assertEquals(0, solver.vars[pos(c).toVariable()].decisionLevel)
        // b and a were assigned directly, so they have no reason
        assertNull(solver.vars[pos(a).toVariable()].reason)
        assertNull(solver.vars[pos(b).toVariable()].reason)
    }

    @Test
    fun `unitPropagation detects a conflict when all literals are false`() {
        // (¬a ∨ b) and (¬a ∨ ¬b): with a = True, the first clause forces b = True,
        // which makes every literal of the second clause false
        val c1 = clause(neg(a), pos(b))
        val c2 = clause(neg(a), neg(b))
        val solver = solverOf(c1, c2)
        solver.trailEnqueue(pos(a))

        val status = solver.unitPropagation()

        assertIs<CDCLSolver.ConflictStatus.Conflict>(status)
        // clauses are visited in insertion order: c1 propagates b, then c2 is falsified
        assertSame(c2, status.conflictClause)
        assertEquals(listOf(pos(a), pos(b)), solver.trail)
        assertSame(c1, solver.vars[pos(b).toVariable()].reason)
    }

    @Test
    fun `unit clauses are assigned at level zero on construction`() {
        val solver = solverOf(clause(neg(a)), clause(pos(b), pos(c)))

        assertEquals(listOf(neg(a)), solver.trail)
        assertEquals(Variable.Value.True, solver.getVariableValue(neg(a)))
    }

    @Test
    fun `unitPropagation detects a conflict derived from unit clauses`() {
        val binary = clause(pos(a), pos(b))
        val solver = solverOf(clause(neg(a)), clause(neg(b)), binary)

        val status = solver.unitPropagation()

        assertIs<CDCLSolver.ConflictStatus.Conflict>(status)
        assertSame(binary, status.conflictClause)
    }

    @Test
    fun `unitPropagation is idempotent when called again without new literals`() {
        val reason = clause(neg(a), pos(b))
        val solver = solverOf(reason)
        solver.trailEnqueue(pos(a))
        solver.unitPropagation()
        val trailBefore = solver.trail.toList()

        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertEquals(trailBefore, solver.trail)
        // the reason recorded by the first call is not overwritten
        assertSame(reason, solver.vars[pos(b).toVariable()].reason)
    }

    @Test
    fun `unitPropagation with an empty trail produces no conflict`() {
        val solver = solverOf(clause(pos(a), pos(b)))

        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertTrue(solver.trail.isEmpty())
        assertEquals(Variable.Value.Undefined, solver.getVariableValue(pos(a)))
        assertEquals(Variable.Value.Undefined, solver.getVariableValue(pos(b)))
    }


    // Variable indices for the CNF of the figure
    private val x1 = 0u
    private val x2 = 1u
    private val x3 = 2u
    private val x4 = 3u
    private val x5 = 4u
    private val x6 = 5u
    private val x21 = 6u
    private val x31 = 7u

    private fun CDCLSolver.decide(level: Int, literal: Literal) {
        _decisionLevel = level
        trailEnqueue(literal)
    }

    /**
     * Builds the solver of the figure in the state right after the conflict on (x5 ∨ x6):
     * x21 = 0@2, x31 = 0@3, x1 = 0@5 and everything implied at level 5.
     */
    private fun solverAfterFigureConflict(): CDCLSolver {
        val solver = solverOf(
            clause(pos(x1), pos(x31), neg(x2)),
            clause(pos(x1), neg(x3)),
            clause(pos(x2), pos(x3), pos(x4)),
            clause(neg(x4), neg(x5)),
            clause(pos(x21), neg(x4), neg(x6)),
            clause(pos(x5), pos(x6)),
        )
        solver.decide(2, neg(x21))
        solver.unitPropagation()
        solver.decide(3, neg(x31))
        solver.unitPropagation()
        solver.decide(5, neg(x1))
        assertIs<CDCLSolver.ConflictStatus.Conflict>(solver.unitPropagation())
        return solver
    }

    @Test
    fun `backjump with a unit lemma goes back to level 0 and keeps level 0 literals`() {
        val solver = solverOf(clause(pos(a), pos(b), pos(c), pos(d)))
        solver.decide(0, neg(d))
        solver.decide(1, pos(a))
        solver.decide(2, pos(b))

        // (¬b) is unit: the only level involved is 2, so we go back to level 0
        solver.backjump(clause(neg(b)))

        assertEquals(0, solver.currentDecisionLevel)
        assertEquals(listOf(neg(d)), solver.trail)
        assertEquals(Variable.Value.Undefined, solver.getVariableValue(pos(a)))
        assertEquals(Variable.Value.Undefined, solver.getVariableValue(pos(b)))
        assertEquals(Variable.Value.False, solver.getVariableValue(pos(d)))
    }

    @Test
    fun `backjump goes to the second highest decision level of the lemma`() {
        val solver = solverAfterFigureConflict()

        // lemma (x1 ∨ x31 ∨ x21) has levels 5, 3, 2: the backjump level is 3
        solver.backjump(clause(pos(x1), pos(x31), pos(x21)))

        assertEquals(3, solver.currentDecisionLevel)
        assertEquals(listOf(neg(x21), neg(x31)), solver.trail)
    }

    @Test
    fun `backjump is non-chronological and skips intermediate levels`() {
        val solver = solverAfterFigureConflict()

        // lemma (x1 ∨ x21) has levels 5 and 2: level 3 is undone as well
        solver.backjump(clause(pos(x1), pos(x21)))

        assertEquals(2, solver.currentDecisionLevel)
        assertEquals(listOf(neg(x21)), solver.trail)
        assertEquals(Variable.Value.Undefined, solver.getVariableValue(pos(x31)))
    }

    @Test
    fun `backjump resets undone variables and leaves the others untouched`() {
        val solver = solverAfterFigureConflict()

        solver.backjump(clause(pos(x1), pos(x31), pos(x21)))

        // undone: everything assigned at level 5
        for (v in listOf(x1, x2, x3, x4, x5, x6)) {
            val variable = solver.vars[v.toInt()]
            assertEquals(Variable.Value.Undefined, variable.value)
            assertNull(variable.reason)
            assertEquals(-1, variable.decisionLevel)
        }
        // kept: decisions at levels 2 and 3
        assertEquals(Variable.Value.False, solver.vars[x21.toInt()].value)
        assertEquals(2, solver.vars[x21.toInt()].decisionLevel)
        assertEquals(Variable.Value.False, solver.vars[x31.toInt()].value)
        assertEquals(3, solver.vars[x31.toInt()].decisionLevel)
    }

    @Test
    fun `backjump keeps the reasons of the literals that stay on the trail`() {
        // (¬a ∨ b) propagates b at level 1, then a decision at level 2 is undone
        val reason = clause(neg(a), pos(b))
        val solver = solverOf(reason, clause(pos(c), pos(d)))
        solver.decide(1, pos(a))
        solver.unitPropagation()
        solver.decide(2, pos(c))
        solver.unitPropagation()

        solver.backjump(clause(neg(c), neg(a)))

        assertEquals(1, solver.currentDecisionLevel)
        assertEquals(listOf(pos(a), pos(b)), solver.trail)
        assertSame(reason, solver.vars[b.toInt()].reason)
        assertEquals(1, solver.vars[b.toInt()].decisionLevel)
    }

    @Test
    fun `propagation works again after a backjump`() {
        // (¬b ∨ d) must propagate d once b is enqueued after the backjump
        val solver = solverOf(
            clause(neg(b), pos(d)),
            clause(pos(a), pos(c)),
        )
        solver.decide(1, pos(a))
        solver.unitPropagation()
        solver.decide(2, pos(c))
        solver.unitPropagation()

        solver.backjump(clause(neg(c), neg(a)))
        assertEquals(listOf(pos(a)), solver.trail)

        // b plays the role of the asserting literal of the lemma
        solver.trailEnqueue(pos(b))
        val status = solver.unitPropagation()

        assertEquals(CDCLSolver.ConflictStatus.NoConflict, status)
        assertEquals(Variable.Value.True, solver.getVariableValue(pos(d)))
        assertEquals(listOf(pos(a), pos(b), pos(d)), solver.trail)
    }

    // ---------- solve ----------

    /** Checks that the assignment found by the solver satisfies every clause. */
    private fun assertModelSatisfies(solver: CDCLSolver, clauses: List<Clause>) {
        for (cl in clauses) {
            assertTrue(
                cl.list.any { solver.getVariableValue(it) == Variable.Value.True },
                "clause $cl is not satisfied by the model"
            )
        }
    }

    /** Reference implementation: tries every assignment of the first n variables. */
    private fun bruteForceSat(clauses: List<Clause>, n: Int): Boolean =
        (0 until (1 shl n)).any { mask ->
            clauses.all { cl ->
                cl.list.any { lit ->
                    val value = (mask shr lit.toVariable()) and 1 == 1
                    if (lit and 1u == 1u) !value else value
                }
            }
        }

    @Test
    fun `solve returns Satisfiable for a single clause`() {
        val clauses = listOf(clause(pos(a), pos(b)))
        val solver = CDCLSolver(clauses.toMutableList())

        assertEquals(CDCLSolver.SatisfiabilityState.Satisfiable, solver.solve())
        assertModelSatisfies(solver, clauses)
    }

    @Test
    fun `solve propagates unit clauses of the input`() {
        // (a) ∧ (¬a ∨ b) forces a = True and b = True
        val clauses = listOf(clause(pos(a)), clause(neg(a), pos(b)))
        val solver = CDCLSolver(clauses.toMutableList())

        assertEquals(CDCLSolver.SatisfiabilityState.Satisfiable, solver.solve())
        assertEquals(Variable.Value.True, solver.getVariableValue(pos(a)))
        assertEquals(Variable.Value.True, solver.getVariableValue(pos(b)))
    }

    @Test
    fun `solve returns Unsatisfiable for contradictory unit clauses`() {
        val solver = solverOf(clause(pos(a)), clause(neg(a)))

        assertEquals(CDCLSolver.SatisfiabilityState.Unsatisfiable, solver.solve())
    }

    @Test
    fun `solve returns Unsatisfiable when all four clauses over two variables are present`() {
        // (a ∨ b) ∧ (a ∨ ¬b) ∧ (¬a ∨ b) ∧ (¬a ∨ ¬b)
        val solver = solverOf(
            clause(pos(a), pos(b)),
            clause(pos(a), neg(b)),
            clause(neg(a), pos(b)),
            clause(neg(a), neg(b)),
        )

        assertEquals(CDCLSolver.SatisfiabilityState.Unsatisfiable, solver.solve())
    }

    @Test
    fun `solve returns Satisfiable a formula`() {
        val x1 = 0u; val x2 = 1u; val x3 = 2u; val x4 = 3u
        val x5 = 4u; val x6 = 5u; val x21 = 6u; val x31 = 7u
        val clauses = listOf(
            clause(pos(x1), pos(x31), neg(x2)),
            clause(pos(x1), neg(x3)),
            clause(pos(x2), pos(x3), pos(x4)),
            clause(neg(x4), neg(x5)),
            clause(pos(x21), neg(x4), neg(x6)),
            clause(pos(x5), pos(x6)),
        )
        val solver = CDCLSolver(clauses.toMutableList())

        assertEquals(CDCLSolver.SatisfiabilityState.Satisfiable, solver.solve())
        assertModelSatisfies(solver, clauses)
    }

    @Test
    fun `solve returns Unsatisfiable for the pigeonhole problem with 3 pigeons and 2 holes`() {
        // variable p(i, j) = pigeon i sits in hole j, index i * 2 + j
        fun p(i: Int, j: Int) = (i * 2 + j).toUInt()
        val clauses = mutableListOf<Clause>()
        // every pigeon sits in some hole
        for (i in 0 until 3) clauses.add(clause(pos(p(i, 0)), pos(p(i, 1))))
        // no two pigeons share a hole
        for (j in 0 until 2)
            for (i in 0 until 3)
                for (k in i + 1 until 3)
                    clauses.add(clause(neg(p(i, j)), neg(p(k, j))))
        val solver = CDCLSolver(clauses)

        assertEquals(CDCLSolver.SatisfiabilityState.Unsatisfiable, solver.solve())
    }

    @Test
    fun `solve agrees with brute force on random 3-SAT formulas`() {
        val random = kotlin.random.Random(42)
        val n = 8
        repeat(300) { iteration ->
            // ratio around 4.3 clauses per variable is the hardest region: mixes SAT and UNSAT
            val clauseCount = 28 + random.nextInt(14)
            val clauses = List(clauseCount) {
                val vars = (0 until n).shuffled(random).take(3)
                clause(*vars.map { v ->
                    if (random.nextBoolean()) pos(v.toUInt()) else neg(v.toUInt())
                }.toUIntArray())
            }
            val solver = CDCLSolver(clauses.toMutableList())

            val result = solver.solve()
            val expected = bruteForceSat(clauses, n)

            if (expected) {
                assertEquals(CDCLSolver.SatisfiabilityState.Satisfiable, result, "iteration $iteration")
                assertModelSatisfies(solver, clauses)
            } else {
                assertEquals(CDCLSolver.SatisfiabilityState.Unsatisfiable, result, "iteration $iteration")
            }
        }
    }
}