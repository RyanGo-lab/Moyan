package studio.mojing.ink

private const val prose="永和九年岁在癸丑暮春之初会于会稽山阴之兰亭修禊事也群贤毕至少长咸集此地有崇山峻岭茂林修竹又有清流激湍映带左右引以为流觞曲水列坐其次虽无丝竹管弦之盛一觞一咏亦足以畅叙幽情是日也天朗气清惠风和畅仰观宇宙之大俯察品类之盛所以游目骋怀足以极视听之娱信可乐也夫人之相与俯仰一世或取诸怀抱悟言一室之内或因寄所托放浪形骸之外虽趣舍万殊静躁不同当其欣于所遇暂得于己快然自足不知老之将至及其所之既倦情随事迁感慨系之矣向之所欣俯仰之间已为陈迹犹不能不以之兴怀况修短随化终期于尽"
fun firstPage(height:Int,compact:Boolean):Page {
    val cols=if(compact)8 else 14
    val width=1600
    val step=width*.966f/cols
    val rows=(height*.92f/step).toInt().coerceAtLeast(1)
    val hstep=height*.965f/rows
    val size=minOf(step,hstep)*.9f
    return Page("兰亭集序 · 节临",h=height,text=prose.take(cols*rows),
        size=size,leading=step/size,tracking=hstep/size,opacity=.32f,font="ZhiMangXing-Regular.ttf")
}
