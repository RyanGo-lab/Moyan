package studio.mojing.ink

import org.junit.Test
import org.junit.Assert.assertEquals

class DeskFormatTest {
    @Test fun keyboardLiftIsContinuousAndReversible(){
        for((preview,editor) in listOf(855 to 1150, 300 to 490, 140 to 185, 0 to 250)){
            val fields=if(preview>800)510 else 194
            var previous=0
            for(k in (0..990)+(990 downTo 0)){
                val shift=imprintLift(k,preview,editor,fields)
                org.junit.Assert.assertTrue(shift in 0..minOf(k,preview))
                org.junit.Assert.assertTrue(kotlin.math.abs(shift-previous)<=1)
                if(editor>=fields && k<=preview+editor-fields)
                    org.junit.Assert.assertTrue(editor+shift-k>=fields)
                previous=shift
            }
            assertEquals(0,previous)
        }
    }
    @Test fun windows(){
        for((w,h) in listOf(320 to 780,390 to 850,480 to 800,599 to 890))
            assertEquals(DeskFormat.PHONE,deskFormat(w,h))
        for((w,h) in listOf(600 to 850,690 to 829,748 to 748,900 to 1260))
            assertEquals(DeskFormat.OPEN_PORTRAIT,deskFormat(w,h))
        for((w,h) in listOf(800 to 390,829 to 690,960 to 672,1280 to 900))
            assertEquals(DeskFormat.LANDSCAPE,deskFormat(w,h))
    }
}
