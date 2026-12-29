# SAT Solver – Conflict-Driven Clause Learning

A SAT solver implemented in **Kotlin** using the **Conflict-Driven Clause Learning (CDCL)** algorithm, developed as part of the *Mathematical Logic* course for the Master's Degree in Computer Science.

The project aims to solve propositional satisfiability problems (SAT), with support for logical consequence checking and several optimizations inspired by state-of-the-art SAT solvers.

## Overview

The Boolean Satisfiability Problem (SAT) consists of determining whether there exists a truth assignment that makes a given propositional logic formula true.

This implementation is based on the CDCL algorithm, an extension of the classic Davis–Putnam–Logemann–Loveland (DPLL) procedure. It incrementally explores possible assignments, detects conflicts through unit propagation, learns new clauses, and uses non-chronological backtracking to avoid revisiting irrelevant portions of the search space.

The solver also supports the transformation of propositional formulas into Conjunctive Normal Form (CNF) using **Tseitin encoding**.

## Features

The implementation progressively introduces several optimizations and heuristics:

- **Base CDCL algorithm** – Conflict-driven clause learning with conflict analysis and non-chronological backtracking.
- **First UIP (Unique Implication Point)** – Conflict analysis strategy to generate more effective learned clauses.
- **Two Watched Literals** – Lazy data structure that reduces the number of clauses inspected during unit propagation.
- **VSIDS heuristic** – Variable State Independent Decaying Sum for selecting branching variables based on their activity.
- **Luby restarts** – Restart strategy based on the Luby sequence to improve search performance.
- **Tseitin encoding** – Transformation of propositional formulas into an equisatisfiable CNF representation.
- **Logical consequence checking** – Reduction of logical consequence problems to SAT solving.

## Algorithm

The resulting solver follows the following workflow:

1. **Unit propagation:** Propagate assignments implied by unit clauses.
2. **Conflict detection:** Detect clauses that become unsatisfied.
3. **Conflict analysis:** Analyze the implication graph and derive a new learned clause using resolution.
4. **Backjumping:** Undo assignments up to the appropriate decision level.
5. **Branching:** Select a new variable and continue the search.
6. **Restart:** Periodically restart the search according to the Luby sequence.

The process terminates when either a satisfying assignment is found or a conflict is detected at the top decision level, proving that the formula is unsatisfiable.

## Testing and Benchmarking

The solver was evaluated using two different datasets:

- **[SATLIB Controlled Backbone Size](https://www.cs.ubc.ca/~hoos/SATLIB/Benchmarks/SAT/CBS/descr_CBS.html):** 1,000 SAT instances used to compare the performance of the different implementations and optimizations.
- **[Logical Consequence Dataset](./src/test/):** 5,000 logical consequence problems used to evaluate the parser, CNF transformation, and solver correctness.

## Project Structure

The repository is organized into the following structure:

```text
src/
├── parser/
│   ├── Formula.kt          # Propositional formula representation used by the parser
│   └── Parser.kt           # Formula parsing
│
├── preprocessor/
│   └── Preprocessor.kt     # Logical consequence preprocessing and Tseitin encoding
│
└── solver/
    ├── CDCLSolver.kt       # Main CDCL algorithm implementation
    ├── Clause.kt           # CNF clause representation
    ├── Literal.kt          # Propositional literal representation
    ├── LubySequence.kt     # Luby restart sequence
    ├── utils.kt            # Solver utility functions
    ├── Variable.kt         # Variable representation and assignment management
    └── Parameters.kt       # Parameters for the solver
```

## Note on Generative AI

Some of the test cases included in this repository were generated using generative AI tools and were used just to verify the correctness of the code.