package studio.mojing.ink

import android.graphics.*
import androidx.core.graphics.PathParser
import kotlin.math.*

val studies=listOf("梅花","兰花","墨竹","菊花","荷花","山水","花鸟","小猫","小狗","兔子","熊猫","小鱼","蝴蝶","水果","花朵","房屋","自然景物","几何体","植物线稿","简单静物","明暗练习","溪虾","林间幼鹿")
fun study(index:Int,side:Int=1536):Bitmap{
    if(index==2)return inkBamboo(side)
    val out=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
    val c=Canvas(out)
    c.scale(side/500f,side/500f)
    val inset=when(index){1,15,16,5->.82f;else->.93f}
    c.scale(inset,inset,250f,250f)
    val ink=0xff242521.toInt()
    val red=0xffa03538.toInt()
    val sage=0xff446757.toInt()
    val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeJoin=Paint.Join.ROUND;strokeCap=Paint.Cap.ROUND}
    fun path(s:String,w:Float=3f,color:Int=ink){
        p.color=color;p.strokeWidth=abs(w);p.style=if(w==0f)Paint.Style.FILL else Paint.Style.STROKE
        c.drawPath(PathParser.createPathFromPathData(s)!!,p)
    }
    fun point(x:Float,y:Float,r:Float,col:Int=ink){
        p.style=Paint.Style.FILL;p.color=col;c.drawCircle(x,y,r,p)
    }
    fun local(x:Float,y:Float,rot:Float,z:Float,block:()->Unit){
        c.save();c.translate(x,y);c.rotate(rot);c.scale(z,z);block();c.restore()
    }
    fun leaf(x:Float,y:Float,rot:Float,z:Float,col:Int=sage)=local(x,y,rot,z){
        path("M0 0 Q12 -50 89 -43 Q58 -3 0 0 Z",if(index==18)2f else 0f,col)
        path("M0 0 Q27 -21 70 -37",1.6f,if(index==18)ink else 0x90eeeecc.toInt())
        if(index==18)for(i in 1..4)path("M${i*12} ${-i*7} l2 -13 m-2 13 l12 1",1f,sage)
    }
    fun blossom(x:Float,y:Float,r:Float,n:Int,style:Int){
        for(i in 0 until n)local(x,y,i*360f/n+7f,r*(1+.06f*sin(i*6.2f))){
            val shape=when(style){
                0->"M0 0 C-30 -5 -24 -41 -3 -31 C17 -48 30 -8 0 0"
                1->"M0 0 Q-15 -56 11 -87 Q14 -56 0 0"
                else->"M0 -4 Q-36 -56 -2 -84 Q28 -40 0 -4"
            }
            if(index<7)path(shape,0f,if(style==1)0x68c28b36 else 0x5ecc4e60)
            path(shape,if(style==1)1.1f else 1.8f,if(index<7)red else ink)
            if(style!=1)path("M0 -5 l-3 -13 M2 -5 l4 -15",1.1f,red)
        }
        point(x,y,r*5)
        for(i in 0..10)point(x+cos(i*2.4f)*10*r,y+sin(i*2.4f)*10*r,1.8f*r,red)
    }
    fun tree(x:Float,y:Float,z:Float)=local(x,y,0f,z){
        path("M-4 0 L1 -152 L4 -5 Z M0 -67 L-43 -115 L1 -75 L42 -132 L5 -63 Z",0f)
        for(i in 1..6)local(0f,-56f-14*i,0f,1.3f-.13f*i){
            path("M-68 11 Q-59 -3 -34 -8 L-42 -14 Q-20 -10 0 -30 Q24 -13 39 -12 L31 -8 Q57 -3 64 12 L14 -1 L1 -8 L-9 -3 Z",0f,0xab38503e.toInt())
        }
    }
    fun apple(x:Float,y:Float,z:Float)=local(x,y,0f,z){
        path("M0 -50 C-84 -96 -100 -6 -61 49 Q-37 84 0 66 Q41 86 61 46 C100 -18 66 -91 0 -50 Z")
        path("M-19 -45 Q-1 -37 15 -49 M0 -44 Q2 -69 -13 -85 M-53 -9 Q-56 -28 -39 -39",2f)
        leaf(0f,-66f,15f,.63f)
    }
    when(index){
        0,6->{
            path("M30 463 Q109 371 116 329 L138 296 L146 249 L210 212 L246 149 L222 221 L168 257 L157 298 Q124 409 85 453 Z",0f)
            path("M99 401 Q162 318 248 290 L345 215 L461 191 M158 256 L121 162 L61 135 M153 228 L162 119 L203 46 M244 289 L323 288 L379 259 M345 215 L371 136",4f)
            for((x,y) in listOf(86 to 140,125 to 176,157 to 115,187 to 70,235 to 169,377 to 155,432 to 192,373 to 261,258 to 290))
                blossom(x.toFloat(),y.toFloat(),.52f+(x%8)*.052f,5,0)
            if(index==6)local(290f,222f,-16f,1f){
                path("M-36 29 Q-61 -1 -25 -44 Q5 -64 21 -27 Q40 12 71 46 L27 30 Q-4 63 -36 29",0f)
                path("M-36 -37 L-63 -29 L-32 -24 M15 17 L103 81 L49 60 Z",0f)
                point(-22f,-29f,5f,Color.WHITE);point(-22f,-29f,3f)
                path("M-17 -9 Q-17 32 39 24 Q5 -13 -17 -9",0f,0xffbf9164.toInt())
                path("M-13 39 l-5 16 M0 37 l9 19",2f)
            }
        }
        1->{
            for(i in 0..10)local(202f,448f,-24f+i*5.6f,.74f+.04f*(i%6)){
                path(if(i%2==0)"M0 0 Q-100 -315 143 -447 Q-63 -314 0 0" else "M0 0 Q10 -351 235 -334 Q14 -325 0 0",0f,if(i%3==0)ink else 0xa6436050.toInt())
            }
            path("M201 441 Q200 276 241 117 M204 373 Q229 257 343 192",2f)
            blossom(242f,121f,.54f,5,2);blossom(340f,192f,.47f,5,2)
        }
        2,18->{
            path("M183 446 Q218 301 255 76 M218 281 Q307 243 351 163 M207 347 Q179 242 94 184",3f)
            for(i in 0..4){leaf(204f+i*11,345f-i*61,if(i%2==0)-17f else -120f,1.4f)}
            leaf(324f,194f,-17f,1f);leaf(121f,214f,-99f,.87f)
        }
        3,14->{
            path("M196 460 Q215 290 206 139 M213 414 Q226 295 340 203",3f,sage)
            leaf(212f,332f,-111f,1.55f);leaf(224f,373f,12f,1.42f)
            blossom(204f,143f,1.13f,if(index==3)29 else 8,if(index==3)1 else 2)
            blossom(345f,206f,.83f,if(index==3)21 else 7,if(index==3)1 else 2)
            if(index==3)blossom(204f,143f,.67f,18,1)
        }
        4->{
            path("M230 462 Q282 330 247 196 M103 452 L130 337 M392 449 Q356 334 348 263",3f,sage)
            for(i in -4..4)local(246f,210f,i*19f,1.5f-.14f*abs(i)){
                path("M0 0 Q-45 -42 0 -105 Q43 -27 0 0 Z",0f,0x78c74960)
                path("M0 0 Q-45 -42 0 -105 Q43 -27 0 0 Z M0 -7 L0 -88",1.4f,red)
            }
            for(i in 0..1)local(126f+i*224,335f-i*60,i*21f-14f,.95f){
                path("M-95 5 C-120 -65 108 -86 112 -4 Q93 57 26 40 L1 0 L-8 41 Q-80 54 -95 5",0f,0xbf355744.toInt())
                for(j in 1..10)path("M0 0 L${cos(j*.62f)*83} ${sin(j*.62f)*32}",1f,0xacc1c7a9.toInt())
            }
        }
        16->{
            point(114f,104f,41f,0x99cc4a38.toInt())
            path("M45 262 Q145 190 245 255 Q334 205 458 212 M30 328 C123 370 343 295 474 350 M68 413 Q205 462 412 412")
            path("M220 70 Q254 42 285 70 Q308 52 351 93 Q377 77 412 112 Q355 132 219 116 Q161 115 220 70")
            path("M251 303 H396 L367 329 L273 332 Z M325 291 V146 M317 158 L261 282 H317 Z M338 183 L387 283 H338 Z")
            tree(109f,342f,1.12f);tree(47f,317f,.69f)
            path("M162 380 Q180 372 203 381 M316 361 Q357 354 402 358 M241 398 H290",2f)
        }
        5->{
            point(345f,103f,41f,0x99c24832.toInt())
            for(i in 0..2)local(12f,155f+i*62,0f,1f){
                path("M14 91 L90 23 L106 31 L170 -59 L209 -14 L239 -28 L310 37 L381 -12 L465 91 Z",0f,0x3737524a)
                path("M10 91 L90 23 L108 30 L170 -59 L206 -15 L238 -28 L308 37 L381 -12 L465 91 M170 -59 L142 16 L156 10 L114 62",1.7f,0xb3445445.toInt())
            }
            path("M26 367 Q126 334 287 376 M153 409 Q316 386 476 422 M76 449 L309 443 M283 344 Q308 351 346 343 Q328 365 283 344",2f)
            tree(95f,386f,1.03f);tree(162f,388f,.77f);tree(404f,407f,.67f)
        }
        in 7..10->{
            when(index){
                7->path("M99 240 Q79 169 105 68 L196 138 Q250 120 304 138 L398 68 Q424 169 401 240 M120 166 L126 110 L167 145 M334 145 L376 110 L381 165")
                8->path("M99 240 Q96 116 185 123 Q246 92 315 123 Q408 116 401 240 M162 127 Q89 96 53 249 Q48 342 99 289 M339 127 Q411 95 449 248 Q453 340 401 289")
                9->path("M99 240 Q104 189 165 165 C34 -56 201 -2 220 151 Q253 143 280 151 C299 -2 466 -56 335 165 Q392 189 401 240 M188 153 Q137 73 152 62 M312 153 Q363 73 348 62")
                10->{point(132f,159f,61f);point(368f,159f,61f);path("M99 240 C97 56 405 56 401 240",0f,0xfffaf7ed.toInt());path("M99 240 C97 56 405 56 401 240")}
            }
            path("M99 240 C27 452 472 452 401 240 M235 286 Q249 274 265 286 Q250 311 235 286 M250 297 Q233 331 214 303 M250 297 Q266 331 286 303")
            for(i in -1..1 step 2){
                val x=250f+75*i
                if(index==10)local(x,243f,-i*27f,1f){path("M-34 6 C-41 -69 45 -55 35 16 Q16 72 -26 33 Z",0f)}
                point(x,244f,if(index==10)18f else 13f,if(index==10)Color.WHITE else ink)
                point(x-3,240f,if(index==10)12f else 4.5f,if(index==10)ink else Color.WHITE)
                if(index==7)for(j in -1..1)path("M${250+89*i} ${298+j*10} l${110*i} ${18*j}",2f)
            }
            path("M153 365 Q211 407 346 366 L345 387 Q254 433 157 383 Z");point(251f,410f,15f,red)
        }
        11->{
            path("M53 247 Q155 72 337 230 Q401 157 461 152 Q407 257 457 348 Q408 355 337 271 Q155 426 53 247 Z M155 177 Q238 205 164 323 M156 177 Q203 98 276 129 L273 193 M210 304 Q274 382 303 302 M442 184 L363 242 L440 326")
            point(113f,232f,12f);point(110f,229f,4f,Color.WHITE)
            for(i in 0..3)path("M${207+i*24} ${203+i*8} q33 ${43-i*8} 0 ${93-i*16}",2f)
            for(i in 0..2)point(68f+i*19,183f-i*27,4f+3*i,sage)
        }
        12->{
            for(i in -1..1 step 2){
                c.save();c.translate(250f,232f);c.scale(i.toFloat(),1f)
                path("M7 0 C126 -206 237 -188 186 -29 Q165 13 112 34 C228 97 93 266 7 83 Z M12 43 Q129 -20 143 -93 Q54 -86 12 43 M13 62 Q95 33 136 94 Q71 141 13 62 M12 1 Q17 -67 53 -92")
                point(82f,93f,10f,red);point(53f,-92f,5f)
                c.restore()
            }
            path("M250 203 Q276 240 250 364 Q224 241 250 203",0f)
        }
        13->{apple(186f,268f,1.52f);apple(330f,332f,1.12f);path("M38 433 Q239 417 452 438",2f)}
        15->{
            path("M47 228 L201 87 L374 132 L460 255 L283 226 L201 117 L64 252 Z M77 239 V397 L282 422 L437 375 V252 M282 422 V226 M157 405 V290 L216 296 V414 M335 295 L402 285 V336 L335 350 Z M369 291 V344 M335 320 L402 309 M318 115 V64 H350 V123")
            point(199f,347f,4f);tree(57f,401f,.77f)
        }
        17->{
            path("M69 145 L183 85 L305 139 L179 197 Z M69 145 V295 L179 363 L305 286 V139 M179 197 V363 M255 349 A90 90 0 1 0 435 349 A90 90 0 1 0 255 349")
            for(i in 0..16)path("M${189+i*7} ${201-i*3} v137",1.3f)
        }
        19->{path("M121 72 Q168 56 215 72 L201 150 C198 204 308 289 230 395 Q167 409 105 395 C27 289 139 204 135 150 Z M121 72 Q166 86 215 72 M132 151 Q166 165 201 150 M33 422 H465");apple(334f,325f,1.1f)}
        21->{
            fun shrimp(x:Float,y:Float,r:Float,z:Float)=local(x,y,r,z){
                path("M-30 -9 Q-3 -5 42 -20 Q89 -33 123 -16 Q168 -1 183 60 Q159 13 110 11 Q55 22 10 9 Z",0f,0x43213034)
                path("M-39 -12 Q-8 -6 42 -20 Q61 -26 65 10 Q26 20 2 5 M5 -4 Q33 -5 56 -12",2f)
                path("M64 -18 Q87 -30 89 9 M88 -22 Q112 -16 108 10 M111 -20 Q135 -10 126 11 M134 -10 Q152 0 143 15 M149 0 Q168 10 157 23 M160 14 Q177 18 170 37 M175 37 Q211 52 211 80 Q194 76 176 47 Q197 87 176 95 Q165 70 175 42 Q165 76 148 71 Q150 53 171 40",2f)
                path("M-4 -5 Q-85 -18 -152 -98 M6 -9 C-126 -41 -164 28 -199 -35 M2 -2 Q-94 -10 -164 76 M19 7 L-19 35 L-89 19 L-108 0 M-89 19 L-112 19 M31 9 L-2 49 L-65 58 L-87 49 M-65 58 L-78 69",1.7f)
                for(i in 0..5)local(26f+i*13,11f,-4f*i,1f-i*.07f){path("M0 0 L-7 17 L11 33 M5 0 L2 18 L20 34",1.3f)}
                path("M8 -6 Q20 -3 45 -15 Q34 -2 8 -6",0f)
                point(2f,-8f,4f);point(0f,3f,3f)
            }
            shrimp(206f,157f,-18f,.84f);shrimp(287f,315f,24f,.91f)
            path("M24 415 Q116 404 207 411 M79 426 Q103 422 155 423 M361 96 Q408 88 453 92",1.5f,sage)
        }
        22->{
            path("M165 134 Q140 112 108 142 L78 165 Q69 174 82 184 Q96 196 131 188 L149 187 Q149 222 144 245 C132 301 171 333 190 324 L186 398 L167 419 L192 419 L204 392 L222 310 Q266 319 309 292 Q305 316 351 350 L350 399 L333 420 L360 420 L367 349 Q344 300 375 275 C401 240 369 195 327 208 C280 220 233 233 209 201 Q190 160 182 143 Q221 138 230 86 Q190 90 174 126 Q150 74 106 74 Q111 117 165 134 Z",3.6f)
            path("M145 122 Q129 107 122 91 Q149 98 165 126 M185 129 Q191 114 217 100 M149 187 Q166 180 172 167 M129 144 Q140 135 149 142 M84 183 Q101 184 113 174 M210 306 Q189 304 171 274 M309 292 Q314 269 341 251 M374 225 Q389 210 411 211 Q408 237 386 242")
            path("M170 316 L162 390 L146 408 H168 L187 349 M311 304 L291 350 L295 389 L278 409 H302 L307 395 L311 353 L334 337",2.8f)
            path("M81 164 Q98 168 85 179 Q72 174 81 164 M125 154 Q132 138 146 149 Q137 165 125 154 M185 401 L196 408 L192 419 H167 M350 401 L362 409 L359 420 H334",0f)
            point(135f,150f,2.5f,-1)
            for(i in 0..5)for(j in 0..1)point(223f+i*23+j*6,244f+20*j+8*sin(i*.89f),4f,0x9981573b.toInt())
            path("M57 438 Q131 430 232 436 M302 437 Q359 430 443 438 M90 431 Q96 383 64 354 M95 424 Q102 410 120 403 M412 429 Q398 393 427 359",2f,sage)
            leaf(86f,392f,-80f,.43f);leaf(406f,404f,7f,.52f)
        }
        else->{
            val lamp=RadialGradient(179f,159f,256f,intArrayOf(0xfffaf7ea.toInt(),0xff9e9c95.toInt(),0xff373834.toInt(),0xff706c60.toInt()),floatArrayOf(0f,.58f,.89f,1f),Shader.TileMode.CLAMP)
            p.style=Paint.Style.FILL;p.color=0x645c5957;c.drawOval(119f,352f,474f,434f,p)
            p.shader=lamp;p.alpha=255;c.drawCircle(222f,243f,159f,p);p.shader=null
            for(i in 0..14)path("M${251+i*8} ${391-i*5} l${50+i*2} 12",1.1f,0x83565048.toInt())
        }
    }
    return out
}
