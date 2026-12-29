package parser

sealed interface Formula {
    data class Var(val name: Char) : Formula
    data class Not(val f: Formula) : Formula
    data class And(val left: Formula, val right: Formula) : Formula
    data class Or(val left: Formula, val right: Formula) : Formula
    data class Implies(val left: Formula, val right: Formula) : Formula
}