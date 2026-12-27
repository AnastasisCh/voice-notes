package gr.voicenotes.domain

import gr.voicenotes.domain.CategoryMatcher.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.sqrt

class CategoryMatcherTest {
    private fun v(vararg x: Float): FloatArray { val n = sqrt(x.sumOf { (it * it).toDouble() }).toFloat(); return FloatArray(x.size) { x[it] / n } }

    @Test fun `picks the nearest category`() {
        val r = CategoryMatcher.rank(v(1f, 0.2f, 0f), listOf(Profile(1, listOf(v(1f, 0f, 0f)), emptyList()), Profile(2, listOf(v(0f, 1f, 0f)), emptyList())))
        assertEquals(1L, CategoryMatcher.pick(r))
    }

    @Test fun `does not guess between two that are equally near`() {
        val r = CategoryMatcher.rank(v(1f, 1f, 0f), listOf(Profile(1, listOf(v(1f, 0f, 0f)), emptyList()), Profile(2, listOf(v(0f, 1f, 0f)), emptyList())))
        assertNull(CategoryMatcher.pick(r))
    }

    @Test fun `does not guess when nothing is near`() {
        assertNull(CategoryMatcher.pick(CategoryMatcher.rank(v(0f, 0f, 1f), listOf(Profile(1, listOf(v(1f, 0f, 0f)), emptyList())))))
        assertNull(CategoryMatcher.pick(emptyList()))
    }

    @Test fun `saved notes teach a category whose name says nothing`() {
        val note = v(0f, 1f, 0.1f)
        val named = Profile(1, listOf(v(1f, 0.5f, 0f)), emptyList())
        assertEquals(1L, CategoryMatcher.pick(CategoryMatcher.rank(note, listOf(named, Profile(2, listOf(v(0f, 0f, 1f)), emptyList())))))
        val taught = Profile(2, listOf(v(0f, 0f, 1f)), List(3) { v(0f, 1f, 0f) })
        assertEquals(2L, CategoryMatcher.pick(CategoryMatcher.rank(note, listOf(named, taught))))
    }

    @Test fun `a description adds to what the name says`() {
        assertEquals(listOf("Ψώνια"), CategoryMatcher.anchorTexts(Category(1, "Ψώνια")))
        assertEquals(3, CategoryMatcher.anchorTexts(Category(1, "Πειραιώς", "Azure, Key Vault")).size)
    }
}
