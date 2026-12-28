#version 300 es
precision highp float;
in vec2 uv;
uniform sampler2D ink,wet,pulp,leaf,guide;
uniform int kind,mode,reverseStack,fan;
uniform sampler2D upperInk,upperWet;
uniform vec2 opacity;
uniform vec2 doc,pan,viewSize;
uniform float zoom,angle,clockSec,grain,fadeOut;
out vec4 pixel;
uniform vec2 origin;
uniform float detail;
uniform sampler2D overviewInk,overviewUpper;
uniform int overviewReady;
vec2 onInk(vec2 p){return (p-origin)*(1.+detail);}
vec4 layersAt(vec2 p){
 vec4 base=texture(ink,onInk(p))*opacity.x;
 if(opacity.y==0.)return base;
 vec4 upper=texture(upperInk,onInk(p))*opacity.y;
 return reverseStack==1?base+upper*(1.-base.a):upper+base*(1.-upper.a);
}
float heightAt(vec2 p){return layersAt(p).a;}
uniform int oldKind;
uniform float turnPage,oldGrain;
vec3 paperTone(int kind,vec2 d,float fiber,float micro,float cloud,float grain){
 vec3 col=kind==0?vec3(.904,.824,.633):kind==1?vec3(.963,.958,.927):kind==2?vec3(.632,.045,.082):vec3(.943,.915,.85);
 if(kind==4)col=vec3(.988,.98,.956);
 if(kind==5)col=vec3(.902,.922,.922)+.028*texture(pulp,d/vec2(256.,997.)).rrr-.014;
 if(kind==6)col=vec3(.902,.827,.647)+.025*sin(d.x*2.5+cloud*2.);
 if(kind==7)col=vec3(.808,.878,.808);
 if(kind==8)col=vec3(.953,.843,.816);
 if(kind==9)col=vec3(.871,.859,.902)+.036*smoothstep(.53,.61,texture(leaf,d/241.).r);
 if(kind==12){
   // Warp and weft stay fixed to the sheet. Filter threads at distant zoom.
   vec2 freq=vec2(1.37,1.83);
   vec2 loom=sin(d*freq+vec2(cloud,micro)*1.4)*(1.-smoothstep(vec2(.8),vec2(3.),fwidth(d)*freq));
   col=vec3(.515,.609,.63)+.032*loom.x+.029*loom.y+.046*loom.x*loom.y;
   col+=vec3(.05,.07,.083)*sin(d.x*.006+d.y*.003+cloud)*.45;
 }
 if(kind==13){
   float mist=sin(dot(d,vec2(.003,.004))+cloud*.5+sin(d.x*.004)*.7);
   col=mix(vec3(.881,.924,.938),vec3(.976,.884,.86),.5+.48*mist);
   col+=.051+.036*smoothstep(.45,.78,texture(leaf,d/323.).r);
 }
 if(kind==14){
   float tide=sin(d.y*.005+sin(d.x*.004)+cloud);
   col=mix(vec3(.28,.33,.45),vec3(.32,.44,.51),.5+.5*tide);
   float stars=texture(leaf,d/514.).r;
   col+=vec3(.77,.54,.21)*smoothstep(.64,.86,stars);
 }
 if(kind==2 || kind==10 || kind==11 || kind==14){
   if(kind==10 || kind==11)col=kind==10?vec3(.949,.914,.835):vec3(.835,.718,.502);
   vec2 tile=d/54.;
   float fleck=texture(leaf,d/431.).r;
   float speck=fract(sin(dot(floor(tile),vec2(32.17,15.47)))*1987.);
   float gild=(1.-smoothstep(.014,.067,length(fract(tile)-vec2(.18+.62*speck,.42+cloud))))*step(.7,speck);
   col=mix(col,vec3(.84,.63,.28)+fleck*.18,gild);
 }
 col+=grain*(fiber*.21+micro*.114+cloud*.158);

 return col;
}
void main(){
 vec2 v=(uv-.5)*viewSize-pan;
 vec2 p=mat2(cos(angle),-sin(angle),sin(angle),cos(angle))*v/zoom/doc+.5;
 if(any(lessThan(p,vec2(0)))||any(greaterThan(p,vec2(1)))){pixel=mode==3?vec4(0):vec4(.102,.105,.119,1);return;}
 if(fan==1){
  vec2 vFan=vec2((p.x-.5)*doc.x/doc.y,p.y-1.32);
  float r=length(vFan);
  if(r>1.26 || r<.45 || abs(atan(vFan.x,-vFan.y))>.72){
   pixel=mode==3?vec4(0):vec4(.102,.105,.119,1);
   return;
  }
 }
 vec2 d=p*doc;
 float fiber=texture(pulp,d/749.).r-.5;
 float micro=texture(pulp,d/167.).r-.5;
 float cloud=texture(pulp,d/1791.).r-.5;
 vec3 col=paperTone(kind,d,fiber,micro,cloud,grain);
 if(turnPage>0. && turnPage<1.){
  float fold=turnPage*1.45-.24-p.x*.94-p.y*.05;
  float lip=exp(-abs(fold)*39.);
  col=mix(paperTone(oldKind,d,fiber,micro,cloud,oldGrain),col,smoothstep(-.067,.067,fold));
  col+=lip*(fold>0.? .044:-.055);
 }
 vec4 g=texture(guide,p)*(1.-fadeOut);
 if(mode!=2)col=col*(1.-g.a)+g.rgb;
 if(mode==1){pixel=vec4(col,1);return;}
 vec2 focused=onInk(p);
 if(overviewReady==1 && (any(lessThan(focused,vec2(0))) || any(greaterThan(focused,vec2(1))))){
   vec4 base=texture(overviewInk,p)*opacity.x;
   vec4 upper=texture(overviewUpper,p)*opacity.y;
   vec4 old=reverseStack==1?base+upper*(1.-base.a):upper+base*(1.-upper.a);
   pixel=mode==3?old:vec4(col*(1.-old.a)+old.rgb,1);
   return;
 }
 vec4 m=texture(wet,focused);
 if(opacity.y>0.){
   float top=texture(upperInk,onInk(p)).a*opacity.y;
   float bottom=texture(ink,onInk(p)).a*opacity.x;
   if(top>.01 && (reverseStack==0 || bottom<.1))m=texture(upperWet,onInk(p));
 }
 float age=max(0.,clockSec-(m.x*65280.+m.y*255.)/2.);
 float damp=m.w*max(0.,1.-age/max(.1,m.z*10.));
 vec2 texel=1./vec2(textureSize(ink,0))/(1.+detail);
 // A compact tent covers the central texel and its immediate neighbours.
 // Never sample disconnected, fixed-distance document offsets at high zoom.
 vec2 e=texel*(.71+.14*fiber);
 vec4 a=layersAt(p);
 vec4 b=(layersAt(p+e)+layersAt(p-e)+layersAt(p+vec2(e.x,-e.y))+layersAt(p+vec2(-e.x,e.y)))*.25;
 float bleed=kind==1?.49:kind==2?.105:kind==0?.19:kind==3?.23:kind==4?.06:kind==5?.085:kind==6?.29:kind==9?.08:kind==10?.25:.19;
 float edge=clamp(bleed*(.74+1.82*fiber+micro)*(1.-damp*.85),0.,.72);
 a+=b*(1.-a.a)*edge;
 if(mode==3){pixel=a;return;}
 col=col*(1.-a.a)+a.rgb;
 if(damp>.01){
  vec2 spread=texel*(1.18+.24*cloud);
  vec2 dx=vec2(spread.x,0.),dy=vec2(0.,spread.y);
  vec2 grad=vec2(heightAt(p+dx)-heightAt(p-dx),heightAt(p+dy)-heightAt(p-dy));
  float volume=smoothstep(.0,.84,a.a);
  vec2 tilt=-grad*(.69+.26*volume)+vec2(cloud,fiber)*.36;
  vec3 normal=normalize(vec3(tilt,1));
  vec3 refl=reflect(vec3(0,0,-1),normal);
  vec3 windowRay=normalize(vec3(-.24,-.965,.135));
  float light=pow(max(0.,dot(refl,windowRay)),7.5);
  float sky=pow(max(0.,dot(refl,normalize(vec3(.08,-.97,.31)))),6.);
  light+=sky*.42;
  light*=.75+.25*sin(dot(d,vec2(.019,.008))+sin(d.y*.049)+cloud);
  light+=.058*pow(max(0.,dot(refl,normalize(vec3(.11,-.43,1)))),18.);
  col+=vec3(.81,.91,1.)*light*sqrt(damp)*.76*a.a;
 }
 pixel=vec4(col,1);
}
