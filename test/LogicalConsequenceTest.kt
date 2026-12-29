import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import parser.Parser
import preprocessor.Preprocessor.Companion.getFormulaFromLogicalConsequence
import preprocessor.Preprocessor.Companion.tseitinTransform
import solver.CDCLSolver
import solver.CDCLSolver.SatisfiabilityState
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals

class LogicalConsequenceTest {

    private fun isLogCons(f1: String, f2: String): Boolean {
        val theory = setOf(Parser.parse(f1))
        val formula = Parser.parse(f2)

        val equivalentFormula = getFormulaFromLogicalConsequence(theory, formula)

        val tseitinTransformedFormula = tseitinTransform(equivalentFormula).clauses.toMutableList()

        return CDCLSolver(tseitinTransformedFormula).solve() == SatisfiabilityState.Unsatisfiable
    }

    @Test
    fun simpleCases() {
        assertEquals(true, isLogCons("(p&q)", "p"))
        assertEquals(false, isLogCons("(p|q)", "p"))
        assertEquals(true, isLogCons("(p&(p>q))", "q"))
        assertEquals(true, isLogCons("((p&q)|(p&r))", "(p&(q|r))"))
        assertEquals(false, isLogCons("(p>q)", "(q>p)"))
    }

    @TestFactory
    fun dataset(): List<DynamicTest> {
        val path = "test-00000-of-00001-3ac976a353d06d8a.parquet"

        return DriverManager.getConnection("jdbc:duckdb:").use { conn ->
            conn.createStatement().use { st ->
                st.executeQuery("SELECT A, B, E FROM read_parquet('$path')").use { rs ->
                    buildList {
                        var row = 0
                        while (rs.next()) {
                            val a = rs.getString("A")
                            val b = rs.getString("B")
                            val expected = rs.getInt("E") == 1
                            add(DynamicTest.dynamicTest("riga ${row++}: $a |= $b") {
                                assertEquals(expected, isLogCons(a, b))
                            })
                        }
                    }
                }
            }
        }
    }


}