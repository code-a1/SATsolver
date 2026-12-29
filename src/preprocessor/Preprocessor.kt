package preprocessor

import parser.Formula
import solver.Clause
import solver.Literal
import solver.makePos
import solver.negate

data class Cnf(val clauses: List<Clause>, val variables: Map<Char, UInt>, val numVariables: UInt)

class Preprocessor {
    companion object {

        /**
         * Transforms a formula into its equivalent conjunctive normal form (CNF) using the Tseitin transformation.
         *
         * @param formula The formula to be transformed.
         * @return A Cnf object representing the CNF of the input formula.
         */
        fun tseitinTransform(formula: Formula): Cnf {
            val clauses = mutableListOf<Clause>()
            val variables = mutableMapOf<Char, UInt>()
            val cache = mutableMapOf<Formula, Literal>()
            var nextVar = 0u

            fun addClause(literals: List<Literal>) {
                clauses += Clause(literals.distinct().toMutableList())
            }

            fun encode(f: Formula): Literal = cache[f] ?: when (f) {
                is Formula.Var -> makePos(variables.getOrPut(f.name) { nextVar++ })
                is Formula.Not -> encode(f.f).negate()
                is Formula.And -> {
                    val a = encode(f.left)
                    val b = encode(f.right)
                    val x = makePos(nextVar++)
                    addClause(mutableListOf(x.negate(), a))
                    addClause(mutableListOf(x.negate(), b))
                    addClause(mutableListOf(x, a.negate(), b.negate()))
                    x
                }

                is Formula.Or -> {
                    val a = encode(f.left)
                    val b = encode(f.right)
                    val x = makePos(nextVar++)
                    addClause(mutableListOf(x, a.negate()))
                    addClause(mutableListOf(x, b.negate()))
                    addClause(mutableListOf(x.negate(), a, b))
                    x
                }

                is Formula.Implies -> {
                    val a = encode(f.left)
                    val b = encode(f.right)
                    val x = makePos(nextVar++)
                    addClause(mutableListOf(x.negate(), a.negate(), b))
                    addClause(mutableListOf(x, a))
                    addClause(mutableListOf(x, b.negate()))
                    x
                }
            }.also { cache[f] = it }

            val root = encode(formula)
            addClause(mutableListOf(root))
            return Cnf(clauses, variables, nextVar)
        }

        /**
         * Given a set of formulas gamma and a formula, returns the formula that represents the logical consequence.
         * The logical consequence is represented as a conjunction of all formulas in gamma and the negation of the formula.
         *
         * @param gamma The set of formulas representing the premises.
         * @param formula The formula representing the conclusion.
         * @return A formula representing the logical consequence of gamma and the formula.
         */
        fun getFormulaFromLogicalConsequence(gamma: Set<Formula>, formula: Formula): Formula {
            val premises = gamma.reduceOrNull { acc, f ->
                Formula.And(acc, f)
            } ?: return Formula.Not(formula)

            return Formula.And(
                premises,
                Formula.Not(formula)
            )
        }
    }
}