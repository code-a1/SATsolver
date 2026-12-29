package parser

import com.copperleaf.kudzu.node.Node
import com.copperleaf.kudzu.node.NonTerminalNode
import com.copperleaf.kudzu.node.expression.InfixOperatorNode
import com.copperleaf.kudzu.parser.ParserContext
import com.copperleaf.kudzu.parser.chars.CharInParser
import com.copperleaf.kudzu.parser.expression.ExpressionParser
import com.copperleaf.kudzu.parser.expression.Operator
import com.copperleaf.kudzu.parser.mapped.MappedParser

class Parser {
    companion object {
        private val parser = ExpressionParser<Formula>(
            termParser = {
                MappedParser(CharInParser('a'..'z')) { node -> Formula.Var(node.text.single()) }
            },
            Operator.Infixr(op = ">", precedence = 1) { l, r -> Formula.Implies(l, r) },
            Operator.Infix(op = "|", precedence = 2) { l, r -> Formula.Or(l, r) },
            Operator.Infix(op = "&", precedence = 2) { l, r -> Formula.And(l, r) },
            Operator.Prefix(op = "~", precedence = 3) { f -> Formula.Not(f) },
        )

        /**
         * Checks if the given node has consistent parentheses usage for infix operators.
         *
         * @param node The node to check.
         * @throws IllegalArgumentException If the node contains mixed infix operators without parentheses.
         */
        private fun checkParentheses(node: Node) {
            if (node is InfixOperatorNode) {
                val operators = node.operationNodes.map { it.operator.text }.distinct()
                require(operators.size <= 1) { "To combine and and or brackets are needed" }
            }
            if (node is NonTerminalNode) node.children.forEach { checkParentheses(it) }
        }

        /**
         * Parses a string representation of a formula into a Formula object.
         *
         * @param input The string representation of the formula.
         * @return A Formula object representing the parsed formula.
         * @throws IllegalArgumentException If the input is empty or contains unrecognized text after the formula.
         */
        fun parse(input: String): Formula {
            require(input.isNotBlank()) { "Empty formula" }

            val context = ParserContext.fromString(input, skipWhitespace = true)
            val (node, remaining) = parser.parse(context)

            require(remaining.isEmpty()) { "Text not recognize after the formula: $input" }

            checkParentheses(node)

            return parser.evaluator.evaluate(node)
        }
    }
}