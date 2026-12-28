package studio.mojing.ink

import kotlin.math.*

// Length in paper units. Integrate fractional depletion so splitting a move
// into additional Android samples cannot accelerate ink loss.
fun brushLoss(cfg:Settings,paper:Int,ink:Float,dist:Float,dt:Float,pressure:Float):Float{
    val nib=nibs[cfg.pen]
    val p=if(pressure<0f).55f else pressure.coerceIn(0f,1f)
    val load=(dist+min(dist*.18f,.07f*dt))*(.6f+.6f*p)*(.65f+.45f*stock[paper].absorb)*
        sqrt((cfg.size/nib.size).coerceIn(.45f,2.2f))/(nib.reserve*26f)
    return ink*(-expm1(-load))
}

// Engine zero is reserved for archived strokes. Width is always stored on paper.
class BristleSimulator(val stroke:Stroke,private val pixel:Float=0f) {
    private val cfg=stroke.cfg
    private val legacy=if(cfg.engine==0)LegacyBrush(stroke) else null
    private val soft=cfg.pen<4
    private val flex=cfg.engine==FLEX
    private val sprung=flex && cfg.flowRevision>=2
    private val liveTuft=sprung && cfg.flowRevision>=3 && cfg.gamma!=0f
    private val footprint=if(sprung)cfg.size*cfg.contactFloor() else 0f
    private var bend=0f
    private val charged=cfg.engine>=CHARGED && soft && !stroke.infinite
    private val gradual=cfg.engine in 4..6
    private val fine=cfg.engine==3 || cfg.engine==6 || cfg.engine==CHARGED_FITTED
    private val physical=cfg.engine==2 || cfg.engine==5 || cfg.engine==CHARGED || flex
    private val fixed=cfg.gamma==0f
    private val paper=stock[stroke.paper]
    private val nib=nibs[cfg.pen]
    var spread=0f
    var skew=0f
    var speed=0f
    var ink=stroke.ink
    var water=stroke.water
    var centerX=0f
    var centerY=0f
    var angle=0f
    var goal=0f
    var diameter=0f
    var travel=0f
    private var last:Sample?=null
    private var pressure=.5f
    private var alpha=0f
    private var grain=0f
    private val phase=(stroke.id%991)*.013f
    private fun target(p:Float):Float {
        if(fixed)return cfg.size
        if(flex){
            val contact=cfg.tipWidth(p)
            if(sprung){
                val pace=speed/(speed+3f)
                val moisture=(water*paper.absorb).coerceIn(0f,1f)
                val wing=1f+(.07f+.11f*(1f-cfg.stiffness))*abs(skew)+.055f*bend
                val transfer=1f+moisture*cfg.bleed*.13f*(1f-pace)
                val drag=if(liveTuft)1f+.12f*bend*min(1f,p/.7f)-.072f*pace else 1f-.105f*pace
                return max(footprint,cfg.size*contact*wing*transfer*drag)
            }
            val spread=1f+cfg.bleed*paper.absorb*water*.058f+.12f*abs(skew)
            return cfg.size*contact*spread*(1f-.15f*speed/(speed+3f))
        }
        val u=p.coerceIn(0f,1f).pow(cfg.gamma)
        val pace=speed/(speed+2.5f)
        val touch=when {
            fine->.76f+.24f*u
            cfg.pen==4->.63f+.34f*u
            cfg.pen==5->.89f+.09f*u
            cfg.pen==6->.32f+.52f*u+.12f*abs(skew)
            cfg.flowRevision>0 && cfg.pen==3->(.31f+.69f*sqrt(u))*(1f-.09f*pace)
            physical->(.079f+.89f*u)*(1f-.16f*pace)*(1+.059f*abs(skew))
            else->(.28f+.68f*u)*(1f-.068f*pace)
        }
        val edge=if(soft)cfg.bleed*paper.absorb*water*(if(fine).009f else .048f) else 0f
        return cfg.size*(touch*(1+edge)).coerceIn(.055f,1.045f)
    }
    // The projected width of an elliptical tip depends on the path normal.
    private fun projected(width:Float,direction:Float):Float{
        if(cfg.flatness<=0f || stroke.erase)return width
        val phase=direction-cfg.nibAngle*(PI.toFloat()/180f)
        val k=1f-cfg.flatness.coerceIn(0f,.93f)
        return width*sqrt(1f-(1f-k*k)*cos(phase).pow(2))
    }
    private fun color(){
        val pace=speed/(speed+2f)
        val dry=if(!soft || cfg.scratch==0f)0f else ((1-ink)*.74f+(1-water)*.22f+pace*cfg.scratch*.85f).coerceIn(0f,1f)
        grain=when{
            cfg.pen==6->.42f+.28f*(1-pressure)
            sprung->{
                val supply=if(charged)ink else 1f
                val thirsty=max(0f,.405f-supply)
                val lift=(1f-pressure)*pace
                val drag=pace*(.45f+paper.drag)*cfg.scratch*(.75f-.50f*water)
                (.024f+thirsty*1.15f+lift*.048f+drag*.54f)*paper.grain
            }
            charged->(.03f+max(0f,.42f-ink)*1.12f+pace*cfg.scratch*.14f)*paper.grain
            soft->dry*paper.grain*(if(physical).58f else .18f)
            else->0f
        }
        alpha=when{
            cfg.pen==6->.23f+.48f*pressure
            !soft->.98f
            charged->chargeOpacity(ink,cfg.wash,cfg.flowRevision)
            gradual->((1f-(.90f-ink).coerceAtLeast(0f)*.80f)*(1f-(water-.57f).coerceAtLeast(0f)*.85f)*min(1f,ink/.09f)).coerceIn(0f,1f)
            else->(.998f-(water-.57f).coerceAtLeast(0f)*.68f)*min(1f,ink*5f)
        }
    }
    private fun radius(d:Float):Float{
        val r=max(pixel*.58f,d*.5f)
        if(!liveTuft || fixed || d<footprint)return r
        val minScale=1f-hypot(xx-1f,xy)
        return max(r,footprint*.5f/minScale)
    }
    private fun coverage(d:Float)=min(1f,d/max(.000001f,pixel*1.16f))
    // Freeze the brush face at touchdown. The same affine map is used on
    // caps, straight edges and joins so a corner cannot open up a seam.
    private var xx=1f
    private var xy=0f
    private var yy=1f
    private fun orient(s:Sample){
        if(!liveTuft || fixed || cfg.flatness>0f)return
        val tilt=if(s.tilt.isFinite())abs(sin(s.tilt)) else 0f
        val yaw=if(s.azimuth.isFinite())sin(s.azimuth) else 0f
        val theta=.72f+.40f*tilt*yaw
        val amount=.118f+.108f*tilt
        val u=amount*cos(2f*theta)
        xx=1f+u;xy=amount*sin(2f*theta);yy=1f-u
    }
    private fun edge(m:Mesh,x:Float,y:Float,dx:Float,dy:Float,alpha:Float){
        if(liveTuft)m.vertex(x+(xx*dx+xy*dy),y+(xy*dx+yy*dy),1f,alpha,grain)
        else m.vertex(x+dx,y+dy,1f,alpha,grain)
    }
    private fun cap(m:Mesh,x:Float,y:Float,d:Float,a:Float,from:Float=0f,half:Boolean=false){
        if(a<=0)return
        val r=radius(d)
        val count=if(half)10 else 20
        val opacity=a*coverage(d)
        var dx=cos(from)*r;var dy=sin(from)*r
        repeat(count){
            val nx=dx*.9510565f-dy*.309017f
            val ny=dy*.9510565f+dx*.309017f
            m.vertex(x,y,0f,opacity,grain)
            edge(m,x,y,dx,dy,opacity)
            edge(m,x,y,nx,ny,opacity)
            dx=nx;dy=ny
        }
    }
    // Each edge uses its own unit normal. No miter intersection or stale bristle
    // endpoint can place a vertex outside the local radius. Fill only the outer arc.
    private fun ribbon(m:Mesh,x:Float,y:Float,oldD:Float,oldAlpha:Float,dir:Float,turn:Float){
        val ux=-sin(dir);val uy=cos(dir)
        val nx=if(liveTuft)xx*ux+xy*uy else ux
        val ny=if(liveTuft)xy*ux+yy*uy else uy
        val r0=radius(oldD);val r1=radius(diameter)
        val oa=oldAlpha*coverage(oldD);val na=alpha*coverage(diameter)
        if(abs(turn)>.002f){
            val arc=angle+if(turn>0)-1.5707964f else 1.5707964f
            val count=ceil(abs(turn)*4).toInt()
            for(i in 0 until count){
                val a=arc+turn*i/count;val b=arc+turn*(i+1)/count
                m.vertex(centerX,centerY,0f,oa,grain)
                edge(m,centerX,centerY,cos(a)*r0,sin(a)*r0,oa)
                edge(m,centerX,centerY,cos(b)*r0,sin(b)*r0,oa)
            }
        }
        val tracks=when{
            charged || flex->1
            physical && soft && cfg.scratch>0 && cfg.size>4f->nib.clusters.coerceAtMost(24)
            else->1
        }
        val dryness=if(tracks==1)0f else ((1-ink)*.87f+(1-water)*.19f+speed/(speed+2)*cfg.scratch).coerceIn(0f,1f)
        for(i in 0 until tracks){
            val q=2f*i/tracks-1
            val wave=sin(phase+travel/(23+i*.7f)+i*31.3f)
            val detached=((dryness*(if(gradual).77f else 1f)-.35f)*2.6f).coerceIn(0f,1f)
            val opacity=if(tracks==1)1f else 1f-detached*(.49f+.5f*wave+.16f*abs(q)).coerceIn(0f,1f)
            val trim=if(tracks==1)0f else (1-opacity)*.64f/tracks
            val u=q+trim;val v=q+2f/tracks-trim
            val ax=centerX+nx*r0*u;val ay=centerY+ny*r0*u
            val bx=centerX+nx*r0*v;val by=centerY+ny*r0*v
            val cx=x+nx*r1*u;val cy=y+ny*r1*u
            val dx=x+nx*r1*v;val dy=y+ny*r1*v
            m.vertex(ax,ay,u,oa*opacity,grain);m.vertex(bx,by,v,oa*opacity,grain);m.vertex(cx,cy,u,na*opacity,grain)
            m.vertex(cx,cy,u,na*opacity,grain);m.vertex(bx,by,v,oa*opacity,grain);m.vertex(dx,dy,v,na*opacity,grain)
        }
    }
    fun feed(s:Sample,m:Mesh){
        legacy?.let{
            it.feed(s,m);spread=it.spread;skew=it.skew;speed=it.speed;ink=it.ink;water=it.water
            centerX=it.centerX;centerY=it.centerY;diameter=cfg.size*spread;return
        }
        if(!s.x.isFinite() || !s.y.isFinite() || !s.pressure.isFinite())return
        val prev=last
        if(prev!=null && s.ms<prev.ms)return
        val p=if(s.pressure<0).55f else s.pressure.coerceIn(0f,1f)
        val inkBefore=ink
        val cost=if(charged)cfg.drawCost(stroke.paper,prev,s) else 0f
        fun drain(f:Float){
            if(!charged)return
            ink=(inkBefore-cost*f).coerceAtLeast(0f)
            water=stroke.water*ink/max(.00001f,stroke.ink)
        }
        if(prev==null){
            drain(1f)
            orient(s)
            centerX=s.x;centerY=s.y;last=s;pressure=p
            goal=target(p);diameter=goal*(1f-cfg.flatness*.76f)*when{
                flex->1f
                cfg.flowRevision>0 && cfg.pen==3 && !fine && !fixed->.74f
                soft && !fine && !fixed->.39f
                else->1f
            }
            if(sprung && !fixed)diameter=max(footprint,diameter)
            spread=diameter/cfg.size
            color();cap(m,s.x,s.y,diameter,alpha)
            return
        }
        val elapsed=(s.ms-prev.ms).coerceIn(1,48).toFloat()
        // The hairs trail the handle on turns, but relax toward the
        // actual contact on lift. No template coordinates enter this path.
        var dx=s.x-centerX;var dy=s.y-centerY
        if(flex && !fixed && !s.end){
            val responseTime=6f+9f*(1f-cfg.stiffness)+5f*cfg.smooth+if(sprung)5f*paper.drag*p else 0f
            val response=if(liveTuft)responseTime*.58f else responseTime
            val limit=if(liveTuft).032f+.066f*(1f-cfg.stiffness) else .055f+.16f*(1f-cfg.stiffness)
            val lag=min(hypot(dx,dy)*exp(-elapsed/response),cfg.size*p*limit)
            val scale=1-lag/max(.001f,hypot(dx,dy))
            dx*=scale.coerceIn(.08f,1f);dy*=scale.coerceIn(.08f,1f)
        }
        val len=hypot(dx,dy)
        if(len<min(.012f,cfg.size*.003f)){
            drain(1f)
            if(flex && !fixed && !s.end){
                speed*=exp(-elapsed/18f)
                pressure=p
                goal=target(p)*(1f+.095f*paper.absorb*water)
                val before=diameter
                diameter=mix(diameter,goal,1f-exp(-elapsed/6f))
                spread=diameter/cfg.size
                color()
                if(diameter>before+pixel*.07f)cap(m,centerX,centerY,diameter,alpha)
            }
            if(s.end && travel>0)cap(m,centerX,centerY,diameter,alpha,angle-1.5707964f,true)
            last=s
            return
        }
        val direction=atan2(dy,dx)
        val turn=if(travel==0f)0f else atan2(sin(direction-angle),cos(direction-angle))
        val oldP=pressure
        val steps=ceil(len/max(.65f,cfg.size*.18f)).toInt().coerceIn(1,160)
        val dt=elapsed/steps
        val ds=len/steps
        val vx=centerX;val vy=centerY
        for(i in 1..steps){
            val f=i.toFloat()/steps
            val x=vx+f*dx;val y=vy+f*dy
            pressure=mix(oldP,if(s.end)oldP else p,f)
            val oldD=diameter
            val oldAlpha=alpha
            speed=mix(speed,min(10f,len/elapsed),1-exp(-dt/18))
            val tilt=if(s.tilt.isFinite() && s.azimuth.isFinite())sin(s.tilt)*sin(s.azimuth-direction) else 0f
            skew=mix(skew,tilt,1-exp(-dt/24))
            if(sprung){
                // Residual lateral load relaxes as the hairs straighten.
                val twist=if(i==1)abs(turn).coerceAtMost(1.6f) else 0f
                bend=min(1f,bend*exp(-dt/(10f+18f*(1f-cfg.stiffness)))+twist*pressure)
            }
            travel+=ds
            goal=projected(target(pressure),direction)
            val lag=if(liveTuft)(if(goal<diameter)2.1f else 3.2f)+3.4f*(1-cfg.stiffness)+3f*cfg.smooth else if(flex) (if(goal<diameter)2.2f else 4.1f)+6f*(1-cfg.stiffness)+4f*cfg.smooth else if(physical)6f+8f*(1-cfg.stiffness) else 8f+cfg.smooth*12+2f*(1-cfg.stiffness)
            val change=cfg.size*(if(flex).15f else if(physical).024f else .016f)*dt
            diameter+=((goal-diameter)*(1-exp(-dt/lag))).coerceIn(-change,change)
            if(flex && !fixed){
                val turnPress=abs(turn).coerceAtMost(1.6f)*.025f*p
                diameter+=goal*turnPress/steps
                if(liveTuft && !s.end && travel>cfg.size*.13f){
                    // A press can extend a short dot even when the hand barely moves.
                    val room=ds*1.16f+cfg.size*abs(p-oldP)*1.32f/steps
                    diameter=diameter.coerceIn(oldD-room,oldD+room)
                }else if(!s.end && travel>cfg.size*.13f)diameter=diameter.coerceIn(oldD-1.24f*ds,oldD+1.28f*ds)
                if(sprung){
                    diameter=max(footprint,diameter)
                    if(s.end && len>.045f*cfg.size && travel>.17f*cfg.size && (speed>.36f || oldP<.32f)){
                        val lift=(.54f+.24f*(1f-oldP)+.13f*speed/(speed+3f)).coerceIn(.54f,.87f)
                        val release=if(liveTuft)lift*(1f-.74f*((oldP-.38f)/.49f).coerceIn(0f,1f)) else lift
                        diameter=max(footprint*.38f,min(diameter,oldD*(1f-release/(steps-i+1))))
                    }
                }else if(s.end && len>.035f*cfg.size && (speed>.27f || oldP<.32f)){
                    diameter=min(diameter,oldD*(1f-.94f/(steps-i+1)))
                }
            }else if(s.end && !fixed && soft && !fine && speed>.32f && len>.065f*cfg.size)
                diameter=min(diameter,oldD*(1-.8f/steps))
            spread=diameter/cfg.size
            if(charged)drain(f) else if(soft && !stroke.infinite){
                val loss=if(gradual)brushLoss(cfg,stroke.paper,ink,ds,dt,pressure) else (ds+.21f*dt)*(.2f+spread)*(.48f+paper.absorb*(.4f+water))*sqrt(cfg.size/nib.size)/nib.reserve
                ink=max(0f,ink-loss);water=max(0f,water-loss*(if(gradual).28f else .55f))
            }
            color()
            ribbon(m,x,y,oldD,oldAlpha,direction,if(i==1)turn else 0f)
            angle=direction;centerX=x;centerY=y
        }
        last=s
        if(s.end)cap(m,centerX,centerY,diameter,alpha,direction-1.5707964f,true)
    }
}
