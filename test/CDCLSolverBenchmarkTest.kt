import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.function.Executable
import solver.CDCLSolver
import solver.Clause
import solver.Literal
import solver.Variable
import solver.makeNeg
import solver.makePos
import solver.toVariable
import java.io.File
import java.lang.management.ManagementFactory
import java.time.Duration
import kotlin.test.*

class CDCLSolverBenchmarkTest {

    private data class RunResult(
        val fileName: String,
        val variables: Int,
        val clauses: Int,
        val timeMs: Double,
        val allocatedMb: Double,
        val peakHeapMb: Double,
        val state: CDCLSolver.SatisfiabilityState,
    )

    /** Samples the used heap in the background and keeps the maximum seen. */
    private class PeakMemorySampler : Thread() {
        @Volatile
        var peakBytes = 0L
            private set

        init { isDaemon = true }

        override fun run() {
            val rt = Runtime.getRuntime()
            try {
                while (!isInterrupted) {
                    peakBytes = maxOf(peakBytes, rt.totalMemory() - rt.freeMemory())
                    sleep(2)
                }
            } catch (_: InterruptedException) {
                // stop sampling
            }
        }
    }

    companion object {
        // Override from IntelliJ "VM options": -Dcnf.dir=/path/to/cnf -Dcnf.count=50 -Dcnf.timeout=120
        private val CNF_DIR = File(System.getProperty("cnf.dir") ?: "cnfs")
        private val FILES_TO_TEST = System.getProperty("cnf.count")?.toInt() ?: 1000
        private val TIMEOUT_SECONDS = System.getProperty("cnf.timeout")?.toLong() ?: 60L
        private val FILE_REGEX = Regex("""CBS_k3_n100_m403_b10_(\d+)\.cnf""")

        private val results = mutableListOf<RunResult>()

        private fun usedHeapBytes(): Long {
            val rt = Runtime.getRuntime()
            return rt.totalMemory() - rt.freeMemory()
        }

        private fun toMb(bytes: Long) = bytes / (1024.0 * 1024.0)

        /** Parses a DIMACS CNF file. DIMACS variables are 1-based, the solver's are 0-based. */
        fun parseDimacs(file: File): List<Clause> {
            val clauses = mutableListOf<Clause>()
            var current = mutableListOf<Literal>()
            file.forEachLine { raw ->
                val line = raw.trim()
                // skip comments, the problem line and the '%' trailer used by SATLIB files
                if (line.isEmpty() || line[0] == 'c' || line[0] == 'p' || line[0] == '%') {
                    return@forEachLine
                }
                for (token in line.split(Regex("\\s+"))) {
                    val v = token.toInt()
                    if (v == 0) {
                        if (current.isNotEmpty()) clauses.add(Clause(current))
                        current = mutableListOf()
                    } else if (v > 0) {
                        current.add(makePos((v - 1).toUInt()))
                    } else {
                        current.add(makeNeg((-v - 1).toUInt()))
                    }
                }
            }
            return clauses
        }

        @JvmStatic
        @AfterAll
        fun printSummary() {
            if (results.isEmpty()) return
            val header = "%-34s %5s %7s %10s %10s %10s".format(
                "file", "vars", "clauses", "time[ms]", "alloc[MB]", "peak[MB]"
            )
            println()
            println(header)
            println("-".repeat(header.length))
            results.forEach {
                println(
                    "%-34s %5d %7d %10.2f %10.2f %10.2f".format(
                        it.fileName, it.variables, it.clauses, it.timeMs, it.allocatedMb, it.peakHeapMb
                    )
                )
            }
            val times = results.map { it.timeMs }.sorted()
            println("-".repeat(header.length))
            println(
                "instances=%d  mean=%.2f ms  median=%.2f ms  max=%.2f ms  total=%.2f ms".format(
                    times.size, times.average(), times[times.size / 2], times.last(), times.sum()
                )
            )
            println(
                "mean alloc=%.2f MB  max peak heap=%.2f MB".format(
                    results.map { it.allocatedMb }.average(), results.maxOf { it.peakHeapMb }
                )
            )

            // same data as CSV, handy for plots or for comparing solver versions
            File("cnf-benchmark-results_base.csv").printWriter().use { out ->
                out.println("file,variables,clauses,time_ms,allocated_mb,peak_heap_mb,result")
                results.forEach {
                    out.println(
                        "${it.fileName},${it.variables},${it.clauses},${it.timeMs}," +
                                "${it.allocatedMb},${it.peakHeapMb},${it.state}"
                    )
                }
            }
        }
    }

    @TestFactory
    fun `solver returns Satisfiable on CBS k3 n100 m403 instances`(): List<DynamicTest> {
        val files = (CNF_DIR.listFiles() ?: emptyArray())
            .mapNotNull { f -> FILE_REGEX.matchEntire(f.name)?.let { f to it.groupValues[1].toInt() } }
            .sortedBy { it.second }
            .take(FILES_TO_TEST)
            .map { it.first }

        assertTrue(files.isNotEmpty(), "No CBS_k3_n100_m403_b10_*.cnf files found in ${CNF_DIR.absolutePath}")

        return files.map { file -> DynamicTest.dynamicTest(file.name) { runInstance(file) } }
    }

    private fun runInstance(file: File) {
        val clauses = parseDimacs(file)
        val variables = clauses.maxOf { cl -> cl.list.maxOf { it.toVariable() } } + 1

        System.gc()
        val baselineHeap = usedHeapBytes()
        val sampler = PeakMemorySampler().also { it.start() }

        var state = CDCLSolver.SatisfiabilityState.Undefined
        var elapsedNs = 0L
        var allocatedBytes = 0L
        var solver: CDCLSolver? = null

        try {
            // the whole solve runs in a separate thread so the timeout can abandon it
            assertTimeoutPreemptively(Duration.ofSeconds(TIMEOUT_SECONDS), Executable {
                val threadBean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
                val threadId = Thread.currentThread().id

                val s = CDCLSolver(clauses.toMutableList())
                val allocatedBefore = threadBean.getThreadAllocatedBytes(threadId)
                val start = System.nanoTime()
                state = s.solve()
                elapsedNs = System.nanoTime() - start
                allocatedBytes = threadBean.getThreadAllocatedBytes(threadId) - allocatedBefore
                solver = s
            })
        } finally {
            sampler.interrupt()
        }

        val peakDelta = maxOf(0L, sampler.peakBytes - baselineHeap)
        results.add(
            RunResult(
                fileName = file.name,
                variables = variables,
                clauses = clauses.size,
                timeMs = elapsedNs / 1_000_000.0,
                allocatedMb = toMb(allocatedBytes),
                peakHeapMb = toMb(peakDelta),
                state = state,
            )
        )

        assertEquals(CDCLSolver.SatisfiabilityState.Satisfiable, state, "${file.name} should be SAT")

        // a SAT answer is only meaningful if the model really satisfies every clause
        val s = solver!!
        for (cl in clauses) {
            assertTrue(
                cl.list.any { s.getVariableValue(it) == Variable.Value.True },
                "${file.name}: clause $cl is not satisfied by the model"
            )
        }
    }
}