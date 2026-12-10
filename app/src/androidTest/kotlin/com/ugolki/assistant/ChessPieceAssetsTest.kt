package com.ugolki.assistant

import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Проверка ресурсов набора SVG-фигур: 12 VectorDrawable (6 белых, 6 чёрных)
 * должны существовать и загружаться. Ресурсы доступны только на устройстве,
 * поэтому тест инструментированный.
 */
@RunWith(AndroidJUnit4::class)
class ChessPieceAssetsTest {

    @Test
    fun testAllTwelvePieceDrawablesExist() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val types = listOf("king", "queen", "rook", "bishop", "knight", "pawn")
        val sides = listOf("white", "black")
        for (type in types) {
            for (side in sides) {
                val name = "chess_piece_${type}_$side"
                val id = context.resources.getIdentifier(
                    name,
                    "drawable",
                    context.packageName,
                )
                assertTrue("нет ресурса $name", id != 0)
            }
        }
    }

    @Test
    fun testPieceDrawablesLoadAsVectors() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val types = listOf("king", "queen", "rook", "bishop", "knight", "pawn")
        val sides = listOf("white", "black")
        for (type in types) {
            for (side in sides) {
                val name = "chess_piece_${type}_$side"
                val id = context.resources.getIdentifier(name, "drawable", context.packageName)
                val drawable = ResourcesCompat.getDrawable(context.resources, id, null)
                assertNotNull("не загружается $name", drawable)
            }
        }
    }
}