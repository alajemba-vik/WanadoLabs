package com.wanadolabs.fields.electronics.sim

import kotlin.math.abs

/** Solves [matrix]·x = [rhs] by Gaussian elimination with partial pivoting, in place. */
internal fun gauss(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray {
    val size = rhs.size
    for (col in 0 until size) {
        var pivot = col
        for (row in col + 1 until size) if (abs(matrix[row][col]) > abs(matrix[pivot][col]))
            pivot = row
        if (pivot != col) {
            val swapRow = matrix[pivot]
            matrix[pivot] = matrix[col]
            matrix[col] = swapRow
            val swapValue = rhs[pivot]
            rhs[pivot] = rhs[col]
            rhs[col] = swapValue
        }
        val diagonal = matrix[col][col]
        if (abs(diagonal) < 1e-300) continue
        for (row in col + 1 until size) {
            val factor = matrix[row][col] / diagonal
            if (factor == 0.0) continue
            for (c in col until size) matrix[row][c] -= factor * matrix[col][c]
            rhs[row] -= factor * rhs[col]
        }
    }
    val solution = DoubleArray(size)
    for (row in size - 1 downTo 0) {
        var sum = rhs[row]
        for (c in row + 1 until size) sum -= matrix[row][c] * solution[c]
        solution[row] = if (abs(matrix[row][row]) < 1e-300) 0.0 else sum / matrix[row][row]
    }
    return solution
}
