package solver

/**
 * A literal is represented by an unsigned integer index, where:
 * - the least significant bit tells the sign
 * - positive literals indexes are doubled: `2*v`
 * - negative literals indexes are doubled and incremented by 1: `2*v + 1`
 */
typealias Literal = UInt

/**
 * A function to create a positive literal from a variable index.
 * @param v the variable index
 * @return the positive literal corresponding to the variable index
 */
fun makePos(v: UInt): Literal = v* 2u

/**
 * A function to create a negative literal from a variable index.
 * @param v the variable index
 * @return the negative literal corresponding to the variable index
 */
fun makeNeg(v: UInt): Literal = v* 2u + 1u

/**
 * A function to solver.negate the literal.
 * @return the negated literal
 */
fun Literal.negate(): Literal = this.xor(1u)

fun Literal.toVariable() = (this / 2u).toInt()