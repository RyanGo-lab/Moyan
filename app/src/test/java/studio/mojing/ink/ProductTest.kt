package studio.mojing.ink

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ProductTest {
    @Test fun arbitraryNamesAndPages(){
        val source=CopySource(File.createTempFile("custom","test").apply{delete()})
        try{
            for(text in listOf("林雨欣","张三","歐陽青山","王𠮷A7","任意文字，𠮷字不截断。".repeat(900))){
                if(source.file.exists())assertTrue(source.file.delete())
                source.write(text)
                for(horizontal in listOf(true,false)){
                    val cols=if(text.glyphCount()<=6)text.glyphCount() else 6
                    val initial=Session(-2,0,1,cols,false,horizontal,1,false,"serif.otf",3,-1,2)
                    val plan=source.page(initial).first
                    val result=buildString{
                        repeat(plan.count){
                            val page=source.page(plan.copy(index=it)).second
                            assertTrue(page.text.glyphCount()<=(page.w/(page.size*1.1f)).toInt()*(page.h/(page.size*1.1f)).toInt())
                            append(page.text)
                        }
                    }
                    assertEquals(text.repeat(3),result)
                }
            }
            assertEquals("李𠮷","李𠮷明".firstCells(2))
            assertEquals("李明","李𠮷明".dropCell(1))
        }finally{source.file.delete()}
    }
    @Test fun normalContactMatchesReference(){
        for(i in 0..4)for(axis in listOf(false,true))for(width in listOf(3f,24f,66f,140f)){
            val profile=Response.preset(i)
            val p=matchPen(width)
            val cfg=p.fittedStroke(profile,axis,false,1,.41f)
            val stroke=Stroke(cfg,0,1f,.41f,1)
            val sim=BristleSimulator(stroke)
            val mapped=PressureNormalizer().map(if(axis)profile.normal else -1f,0f,profile,ignore=!axis)
            sim.feed(Sample(20f,20f,5L,mapped),Mesh())
            assertEquals(width,sim.diameter,width*.04f)
            assertFalse(p.screen)
        }
    }
    @Test fun paperData(){
        assertEquals(listOf("毛边纸","生宣","洒金红宣","半熟宣","熟宣","蝉翼笺","竹料纸","豆青笺","桃花笺","云母笺","洒金素宣","仿古洒金"),papers.take(12))
        assertEquals(15,papers.distinct().size)
        assertEquals(6,everydayPapers.size)
        assertTrue(everydayPapers.all{it<12})
        assertTrue(studioPapers.containsAll(listOf(12,13,14)))
        assertEquals(15,stock.distinct().size)
        assertEquals(15,paperColors.distinct().size)
    }
}
