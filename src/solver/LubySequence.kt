package solver

class LubySequence {
    private var u = 1
    private var v = 1

    fun increment(): Int {
        val result = v

        if ((u and -u) == v) {
            u++
            v = 1
        } else {
            v = v shl 1
        }

        return result
    }
}